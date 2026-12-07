package dev.jason.gboardpatches.extension.webclipboard;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Method;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
public final class ImageEchoLoopRegressionTest {
    private static final String LOOPBACK_TOKEN =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Before
    public void setUp() {
        WebClipboardImageEchoGuard.getInstance().resetForTesting();
    }

    @After
    public void tearDown() {
        WebClipboardImageEchoGuard.getInstance().resetForTesting();
    }

    @Test
    public void pixelFingerprintMatchesAcrossPngAndJpegReencode() throws Exception {
        byte[] png = makePng(128, 96, 0xFF143C8C, 0xFFDC5A1E);
        byte[] jpg = reencodeAsJpeg(png);
        byte[] otherPng = makePng(128, 96, 0xFFD22828, 0xFF1EC896);

        WebClipboardImageEchoGuard.ImageFingerprint fpPng =
                WebClipboardImageEchoGuard.computeFingerprint(png);
        WebClipboardImageEchoGuard.ImageFingerprint fpJpg =
                WebClipboardImageEchoGuard.computeFingerprint(jpg);
        WebClipboardImageEchoGuard.ImageFingerprint fpOther =
                WebClipboardImageEchoGuard.computeFingerprint(otherPng);

        Assert.assertTrue(fpPng.isValid());
        Assert.assertTrue(fpJpg.isValid());
        Assert.assertTrue(fpPng.matches(fpJpg));
        Assert.assertFalse(fpPng.matches(fpOther));
    }

    @Test
    public void desktopImagePostSuppressesPhoneRebroadcastAndReencodedEcho() throws Exception {
        byte[] desktopPng = makePng(120, 90, 0xFF0F4B87, 0xFFF0781E);
        byte[] reencodedJpg = reencodeAsJpeg(desktopPng);
        byte[] newPhonePng = makePng(120, 90, 0xFF14B43C, 0xFF3214D2);

        String mediaStoreUri = "content://media/external/images/media/999";
        String settingsClipUri = "content://com.google.android.inputmethod.latin.gboardpatches.settings/clipboard_image";

        ClipboardSyncWebPortal portal = new ClipboardSyncWebPortal(
                0,
                0,
                new ClipboardSyncWebPortal.ClipboardBridge() {
                    @Override
                    public void applyDesktopClipboard(String text) {
                    }

                    @Override
                    public void applyDesktopImage(byte[] imageBytes, String mimeType) {
                        WebClipboardImageEchoGuard.getInstance().recordRemoteApplied(imageBytes);
                        WebClipboardImageEchoGuard.getInstance().recordSelfWrittenUri(mediaStoreUri);
                        WebClipboardImageEchoGuard.getInstance().recordSelfWrittenUri(settingsClipUri);
                    }
                },
                ClipboardSyncWebPortal.WebAssets.empty(),
                new ClipboardSyncWebPortal.SecurityConfig(false, "0000", LOOPBACK_TOKEN));
        portal.setImageEchoGuard(WebClipboardImageEchoGuard.getInstance());
        portal.start();

        List<String> sseEvents = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean sseStop = new AtomicBoolean(false);
        Socket sseSocket = new Socket("127.0.0.1", portal.getPort());
        try {
            Thread sseReader = startSseCollector(sseSocket, sseEvents, sseStop);
            Thread.sleep(100);

            String base64Png = Base64.getEncoder().encodeToString(desktopPng);
            String desktopJson = "{\"type\":\"image\",\"mimeType\":\"image/png\",\"data\":\"data:image/png;base64,"
                    + base64Png + "\",\"clientId\":\"pc-1\",\"clipId\":\"pc-clip-1\"}";
            HttpResponse postResp = request(portal.getPort(), postRequest("/clipboard", desktopJson, "application/json"));
            Assert.assertEquals(200, postResp.statusCode);

            portal.publishPhoneImageClipboard(desktopPng, "image/png");
            portal.publishPhoneImageClipboard(reencodedJpg, "image/jpeg");

            HttpResponse loopbackSame = request(portal.getPort(),
                    postBinaryRequest("/phone-clipboard-image", desktopPng, "image/png", LOOPBACK_TOKEN));
            Assert.assertEquals(200, loopbackSame.statusCode);

            HttpResponse loopbackJpg = request(portal.getPort(),
                    postBinaryRequest("/phone-clipboard-image", reencodedJpg, "image/jpeg", LOOPBACK_TOKEN));
            Assert.assertEquals(200, loopbackJpg.statusCode);

            ContentProvider provider = createAttachedProvider(RuntimeEnvironment.getApplication());
            ContentValues mediaValues = new ContentValues();
            mediaValues.put("uri", mediaStoreUri);
            mediaValues.put("text", "");
            mediaValues.put("timestamp", System.currentTimeMillis());
            GboardWebClipboardCaptureBootstrap.afterClipboardProviderInsert(provider, mediaValues);

            ContentValues settingsValues = new ContentValues();
            settingsValues.put("uri", settingsClipUri);
            settingsValues.put("text", "");
            settingsValues.put("timestamp", System.currentTimeMillis());
            GboardWebClipboardCaptureBootstrap.afterClipboardProviderInsert(provider, settingsValues);

            Thread.sleep(250);
            Assert.assertEquals(0, countPhoneSseEvents(sseEvents));

            HttpResponse genuineNew = request(portal.getPort(),
                    postBinaryRequest("/phone-clipboard-image", newPhonePng, "image/png", LOOPBACK_TOKEN));
            Assert.assertEquals(200, genuineNew.statusCode);

            long deadline = System.currentTimeMillis() + 2_000L;
            while (countPhoneSseEvents(sseEvents) < 1 && System.currentTimeMillis() < deadline) {
                Thread.sleep(30);
            }
            Assert.assertEquals(1, countPhoneSseEvents(sseEvents));
        } finally {
            sseStop.set(true);
            sseSocket.close();
            portal.stop();
        }
    }

    @Test
    public void loopBreakerStopsRepeatedImageBroadcastsAfterThreeAttempts() throws Exception {
        byte[] img = makePng(96, 96, 0xFF2864B4, 0xFFE65028);
        byte[] imgJpg = reencodeAsJpeg(img);

        WebClipboardImageEchoGuard guard = new WebClipboardImageEchoGuard();
        WebClipboardImageEchoGuard.ImageFingerprint fpPng =
                WebClipboardImageEchoGuard.computeFingerprint(img);
        WebClipboardImageEchoGuard.ImageFingerprint fpJpg =
                WebClipboardImageEchoGuard.computeFingerprint(imgJpg);

        long now = 100_000L;
        Assert.assertTrue(guard.tryBeginOutgoingPublish(fpPng, now));
        guard.clearLastPublishedPhone();
        Assert.assertTrue(guard.tryBeginOutgoingPublish(fpJpg, now + 100L));
        guard.clearLastPublishedPhone();
        Assert.assertTrue(guard.tryBeginOutgoingPublish(fpPng, now + 200L));
        guard.clearLastPublishedPhone();
        Assert.assertFalse(guard.tryBeginOutgoingPublish(fpJpg, now + 300L));
        Assert.assertTrue(guard.tryBeginOutgoingPublish(fpPng, now + 65_000L));
    }

    @Test
    public void textEchoSuppressionRemainsUnaffected() throws Exception {
        ClipboardSyncWebPortal portal = new ClipboardSyncWebPortal(
                0,
                0,
                new ClipboardSyncWebPortal.ClipboardBridge() {
                    @Override
                    public void applyDesktopClipboard(String text) {
                    }
                },
                ClipboardSyncWebPortal.WebAssets.empty(),
                new ClipboardSyncWebPortal.SecurityConfig(false, "0000", LOOPBACK_TOKEN));
        portal.start();

        List<String> sseEvents = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean sseStop = new AtomicBoolean(false);
        Socket sseSocket = new Socket("127.0.0.1", portal.getPort());
        try {
            startSseCollector(sseSocket, sseEvents, sseStop);
            Thread.sleep(100);

            HttpResponse desktopText = request(portal.getPort(),
                    postRequest("/clipboard", "{\"text\":\"from desktop\",\"clientId\":\"pc-1\"}", "application/json"));
            Assert.assertEquals(200, desktopText.statusCode);

            HttpResponse phoneEcho = request(portal.getPort(),
                    postLoopbackJson("/phone-clipboard", "{\"text\":\"from desktop\"}", LOOPBACK_TOKEN));
            Assert.assertEquals(200, phoneEcho.statusCode);
            Thread.sleep(200);
            Assert.assertEquals(0, countPhoneSseEvents(sseEvents));

            HttpResponse phoneNew = request(portal.getPort(),
                    postLoopbackJson("/phone-clipboard", "{\"text\":\"fresh phone text\"}", LOOPBACK_TOKEN));
            Assert.assertEquals(200, phoneNew.statusCode);

            long deadline = System.currentTimeMillis() + 2_000L;
            while (countPhoneSseEvents(sseEvents) < 1 && System.currentTimeMillis() < deadline) {
                Thread.sleep(30);
            }
            Assert.assertEquals(1, countPhoneSseEvents(sseEvents));
        } finally {
            sseStop.set(true);
            sseSocket.close();
            portal.stop();
        }
    }

    private static int countPhoneSseEvents(List<String> events) {
        int count = 0;
        synchronized (events) {
            for (String ev : events) {
                if (ev.contains("\"source\":\"phone\"")) {
                    count++;
                }
            }
        }
        return count;
    }

    private static Thread startSseCollector(Socket sseSocket, List<String> out, AtomicBoolean stop)
            throws Exception {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                sseSocket.getOutputStream(), StandardCharsets.UTF_8));
        writer.write("GET /events?clientId=pc-1 HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: keep-alive\r\n\r\n");
        writer.flush();

        Thread t = new Thread(() -> {
            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        sseSocket.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while (!stop.get() && (line = reader.readLine()) != null) {
                    if (line.startsWith("data:")) {
                        out.add(line);
                    }
                }
            } catch (Exception ignored) {
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static ContentProvider createAttachedProvider(Context context) {
        ContentProvider provider = new ContentProvider() {
            @Override
            public boolean onCreate() {
                return true;
            }

            @Override
            public Cursor query(Uri uri, String[] projection, String selection,
                    String[] selectionArgs, String sortOrder) {
                return null;
            }

            @Override
            public String getType(Uri uri) {
                return null;
            }

            @Override
            public Uri insert(Uri uri, ContentValues values) {
                return null;
            }

            @Override
            public int delete(Uri uri, String selection, String[] selectionArgs) {
                return 0;
            }

            @Override
            public int update(Uri uri, ContentValues values, String selection,
                    String[] selectionArgs) {
                return 0;
            }
        };
        provider.attachInfo(context, null);
        return provider;
    }

    private static byte[] makePng(int width, int height, int bgArgb, int accentArgb) throws Exception {
        Class<?> biClass = Class.forName("java.awt.image.BufferedImage");
        int typeIntRgb = biClass.getField("TYPE_INT_RGB").getInt(null);
        Object img = biClass.getConstructor(int.class, int.class, int.class)
                .newInstance(width, height, typeIntRgb);
        Method setRgb = biClass.getMethod("setRGB", int.class, int.class, int.class);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int color = bgArgb;
                if (x >= width / 8 && x < (width * 5) / 8 && y >= height / 8 && y < (height * 11) / 24) {
                    color = accentArgb;
                } else if (x >= width / 2 && x < (width * 5) / 6 && y >= height / 2 && y < (height * 5) / 6) {
                    color = 0xFFF0C828;
                }
                setRgb.invoke(img, x, y, color);
            }
        }
        return writeImageIo(img, "png");
    }

    private static byte[] reencodeAsJpeg(byte[] pngBytes) throws Exception {
        Class<?> imageIoClass = Class.forName("javax.imageio.ImageIO");
        Method readMethod = imageIoClass.getMethod("read", InputStream.class);
        Object img = readMethod.invoke(null, new ByteArrayInputStream(pngBytes));
        return writeImageIo(img, "jpg");
    }

    private static byte[] writeImageIo(Object bufferedImage, String format) throws Exception {
        Class<?> imageIoClass = Class.forName("javax.imageio.ImageIO");
        Class<?> renderedImageClass = Class.forName("java.awt.image.RenderedImage");
        Method writeMethod = imageIoClass.getMethod("write", renderedImageClass, String.class, OutputStream.class);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean ok = (Boolean) writeMethod.invoke(null, bufferedImage, format, out);
        Assert.assertTrue("ImageIO.write failed for " + format, ok);
        return out.toByteArray();
    }

    private static String postRequest(String path, String body, String contentType) {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        return "POST " + path + " HTTP/1.1\r\n"
                + "Host: 127.0.0.1\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Connection: close\r\n"
                + "\r\n"
                + body;
    }

    private static String postLoopbackJson(String path, String body, String token) {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        return "POST " + path + " HTTP/1.1\r\n"
                + "Host: 127.0.0.1\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "X-Loopback-Ingress-Token: " + token + "\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Connection: close\r\n"
                + "\r\n"
                + body;
    }

    private static byte[] postBinaryRequest(String path, byte[] bodyBytes, String contentType, String token)
            throws Exception {
        String headers = "POST " + path + " HTTP/1.1\r\n"
                + "Host: 127.0.0.1\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "X-Loopback-Ingress-Token: " + token + "\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Connection: close\r\n"
                + "\r\n";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(bodyBytes);
        return out.toByteArray();
    }

    private static HttpResponse request(int port, String rawRequest) throws Exception {
        return request(port, rawRequest.getBytes(StandardCharsets.UTF_8));
    }

    private static HttpResponse request(int port, byte[] rawBytes) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.getOutputStream().write(rawBytes);
            socket.getOutputStream().flush();

            InputStream input = socket.getInputStream();
            String statusLine = readLine(input);
            int statusCode = parseStatusCode(statusLine);

            String headerLine;
            int contentLength = -1;
            while (!(headerLine = readLine(input)).isEmpty()) {
                if (headerLine.toLowerCase().startsWith("content-length:")) {
                    contentLength = Integer.parseInt(headerLine.substring("content-length:".length()).trim());
                }
            }

            byte[] bodyBytes;
            if (contentLength >= 0) {
                bodyBytes = input.readNBytes(contentLength);
            } else {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[1024];
                int r;
                while ((r = input.read(buffer)) != -1) {
                    out.write(buffer, 0, r);
                }
                bodyBytes = out.toByteArray();
            }
            return new HttpResponse(statusCode, bodyBytes);
        }
    }

    private static String readLine(InputStream input) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        while ((b = input.read()) != -1) {
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                buffer.write(b);
            }
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static int parseStatusCode(String statusLine) {
        if (statusLine == null) {
            return 0;
        }
        String[] parts = statusLine.split(" ");
        return parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
    }

    private static final class HttpResponse {
        final int statusCode;
        final String body;

        HttpResponse(int statusCode, byte[] rawBody) {
            this.statusCode = statusCode;
            this.body = new String(rawBody, StandardCharsets.UTF_8);
        }
    }
}
