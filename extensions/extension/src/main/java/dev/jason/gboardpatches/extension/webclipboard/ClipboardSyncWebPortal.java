package dev.jason.gboardpatches.extension.webclipboard;

import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.UnsupportedEncodingException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

import dev.jason.gboardpatches.extension.filetransfer.FileOffer;
import dev.jason.gboardpatches.extension.filetransfer.FileOfferRegistry;
import dev.jason.gboardpatches.extension.filetransfer.FileStreamHandler;
import dev.jason.gboardpatches.extension.filetransfer.FileTransferNotificationManager;
import dev.jason.gboardpatches.extension.filetransfer.FileUploadHandler;
import dev.jason.gboardpatches.extension.filetransfer.IncomingOfferRegistry;

public final class ClipboardSyncWebPortal {
    public static final int DEFAULT_PORT = 8080;
    private static final String TAG = "GboardWebClipboard";
    private static final String LOG_PREFIX = "[gboard-clipboard-sync]";
    private static final long DUPLICATE_SUPPRESSION_WINDOW_MS = 5_000L;
    private static final long WEB_ECHO_SUPPRESSION_WINDOW_MS = 2 * 60_000L;
    private static final long CLIENT_HEARTBEAT_INTERVAL_MS = 1_000L;
    private static final int MAX_REQUEST_BODY_BYTES = 15 * 1024 * 1024;
    private static final int MAX_IMAGE_REQUEST_BODY_BYTES = WebClipboardMediaStore.MAX_IMAGE_BYTES;
    private static final int IMAGE_READ_TIMEOUT_MS = 30_000;
    private static final int MAX_HEADER_COUNT = 64;
    private static final int MAX_TOTAL_HEADER_BYTES = 16 * 1024;
    private static final int MAX_SSE_CLIENTS = 16;
    private static final AtomicLong NEXT_PORTAL_INSTANCE_SEQUENCE = new AtomicLong(1L);

    private final int requestedPort;
    private final int requestedHttpsPort;
    private final ClipboardBridge bridge;
    private final WebAssets webAssets;
    private final SecurityConfig securityConfig;
    private final String portalInstanceId =
            "portal-" + System.currentTimeMillis()
                    + "-" + NEXT_PORTAL_INSTANCE_SEQUENCE.getAndIncrement();
    private final WebClipboardMediaStore mediaStore;
    private final Object clientsLock = new Object();
    private final List<EventClient> eventClients = new ArrayList<>();
    private final Set<String> revokedClientIds = new LinkedHashSet<>();
    private final WebClipboardEchoSuppressor webEchoSuppressor =
            new WebClipboardEchoSuppressor(WEB_ECHO_SUPPRESSION_WINDOW_MS);
    private final WebClipboardEchoSuppressor webImageEchoSuppressor =
            new WebClipboardEchoSuppressor(WEB_ECHO_SUPPRESSION_WINDOW_MS);
    private volatile WebClipboardImageEchoGuard imageEchoGuard =
            new WebClipboardImageEchoGuard();
    private final FileStreamHandler fileStreamHandler = new FileStreamHandler();
    private final PairingRateLimiter pairingRateLimiter = new PairingRateLimiter();
    private FileUploadHandler fileUploadHandler = new FileUploadHandler(null, null);
    private FileOfferRegistry fileOfferRegistry = FileOfferRegistry.getInstance();
    private final IncomingOfferRegistry incomingOfferRegistry = IncomingOfferRegistry.getInstance();
    private ExecutorService fileOfferBroadcastExecutor = createBroadcastExecutor();
    private ExecutorService requestExecutor = createRequestExecutor();
    private volatile Context context;
    private volatile BooleanSupplier askReceiveFilesSupplier = () -> true;
    private volatile LongSupplier maxFileSizeBytesSupplier = () -> 10L * 1024L * 1024L * 1024L;
    private final ThreadLocal<Boolean> currentKeepAlive = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private volatile BooleanSupplier notificationsEnabledSupplier;

    private ServerSocket serverSocket;
    private ServerSocket httpsServerSocket;
    private Thread acceptThread;
    private Thread httpsAcceptThread;
    private Thread clientHeartbeatThread;
    private volatile boolean stopped = true;
    private volatile String latestPhoneKind = "";
    private volatile String latestPhoneClipboardText = "";
    private volatile byte[] latestPhoneClipboardImage = null;
    private volatile String latestPhoneClipboardImageMime = "";
    private volatile String latestPhoneClipboardType = "text";
    private volatile long latestPhoneClipboardAtMs;
    private volatile WebClipboardMediaStore.MediaEntry latestPhoneImage;
    private volatile long latestPhoneImageAtMs;
    private volatile String latestPhoneImageSha256 = "";
    private volatile String latestWebClipboardText = "";
    private volatile byte[] latestWebClipboardImage = null;
    private volatile String latestWebClipboardImageMime = "";
    private volatile String latestWebClipboardType = "text";
    private volatile long latestWebClipboardAtMs;
    private long nextEventClientId = 1L;

    public ClipboardSyncWebPortal(int port, ClipboardBridge bridge) {
        this(port, bridge, WebAssets.empty());
    }

    public ClipboardSyncWebPortal(int port, ClipboardBridge bridge, WebAssets webAssets) {
        this(port, ClipboardSyncHttpsSocketFactory.defaultHttpsPortFor(port), bridge, webAssets);
    }

    ClipboardSyncWebPortal(int port, ClipboardBridge bridge, WebAssets webAssets,
            SecurityConfig securityConfig) {
        this(port, ClipboardSyncHttpsSocketFactory.defaultHttpsPortFor(port), bridge, webAssets,
                securityConfig);
    }

    ClipboardSyncWebPortal(int port, ClipboardBridge bridge, WebAssets webAssets,
            File mediaCacheRoot, SecurityConfig securityConfig) {
        this(port, ClipboardSyncHttpsSocketFactory.defaultHttpsPortFor(port), bridge, webAssets,
                securityConfig, mediaCacheRoot);
    }

    ClipboardSyncWebPortal(int port, int httpsPort, ClipboardBridge bridge, WebAssets webAssets) {
        this(port, httpsPort, bridge, webAssets, SecurityConfig.disabled());
    }

    ClipboardSyncWebPortal(int port, int httpsPort, ClipboardBridge bridge, WebAssets webAssets,
            SecurityConfig securityConfig) {
        this(port, httpsPort, bridge, webAssets, securityConfig, null);
    }

    ClipboardSyncWebPortal(int port, int httpsPort, ClipboardBridge bridge, WebAssets webAssets,
            SecurityConfig securityConfig, File mediaCacheRoot) {
        requestedPort = port;
        requestedHttpsPort = httpsPort;
        this.bridge = bridge;
        this.webAssets = webAssets == null ? WebAssets.empty() : webAssets;
        this.securityConfig = securityConfig == null ? SecurityConfig.disabled() : securityConfig;
        File instanceMediaDir = mediaCacheRoot == null ? null : new File(mediaCacheRoot, portalInstanceId);
        this.mediaStore = new WebClipboardMediaStore(instanceMediaDir);
        this.fileUploadHandler.setIncomingOfferRegistry(incomingOfferRegistry);
        this.fileUploadHandler.setAskReceiveFilesSupplier(() -> askReceiveFilesSupplier.getAsBoolean());
    }

    public interface ClipboardBridge {
        void applyDesktopClipboard(String text);
        default void applyDesktopImage(byte[] imageBytes, String mimeType) {
        }

        default void applyDesktopClipboardImage(byte[] imageBytes, String mimeType, String fileName) {
            throw new UnsupportedOperationException("Image clipboard apply is not supported");
        }
    }

    public interface WebAssets {
        byte[] read(String path) throws IOException;

        static WebAssets from(Context context) {
            Context appContext = context == null || context.getApplicationContext() == null
                    ? context
                    : context.getApplicationContext();
            if (appContext == null) {
                return empty();
            }
            AssetManager assetManager = appContext.getAssets();
            return path -> {
                if (path == null || path.isBlank()) {
                    return null;
                }
                String assetPath = "web-clipboard/" + path;
                try (InputStream input = assetManager.open(assetPath)) {
                    return readAllBytes(input);
                }
            };
        }

        public static WebAssets empty() {
            return path -> null;
        }
    }

    public static final class SecurityConfig {
        private final boolean pairingRequired;
        private final String pairingCode;
        private final String loopbackIngressToken;

        public SecurityConfig(boolean pairingRequired, String pairingCode) {
            this(pairingRequired, pairingCode,
                    WebClipboardPreferences.DEFAULT_LOOPBACK_INGRESS_TOKEN);
        }

        public SecurityConfig(boolean pairingRequired, String pairingCode,
                String loopbackIngressToken) {
            this.pairingRequired = pairingRequired;
            this.pairingCode = WebClipboardPreferences.sanitizePairingCode(pairingCode);
            this.loopbackIngressToken = loopbackIngressToken == null
                    ? WebClipboardPreferences.DEFAULT_LOOPBACK_INGRESS_TOKEN
                    : loopbackIngressToken;
        }

        static SecurityConfig disabled() {
            return new SecurityConfig(false, WebClipboardPreferences.DEFAULT_PAIRING_CODE,
                    WebClipboardPreferences.DEFAULT_LOOPBACK_INGRESS_TOKEN);
        }
    }

    public static final class ConnectedClientSnapshot {
        public final String id;
        public final String address;
        public final String label;
        public final String browser;
        public final String agent;
        public final long connectedAtMs;

        ConnectedClientSnapshot(String id, String address, String label, String browser,
                String agent, long connectedAtMs) {
            this.id = id;
            this.address = address;
            this.label = label;
            this.browser = browser;
            this.agent = agent;
            this.connectedAtMs = connectedAtMs;
        }
    }

    public void start() throws Exception {
        if (serverSocket != null && !serverSocket.isClosed()) {
            return;
        }
        synchronized (clientsLock) {
            revokedClientIds.clear();
        }
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        try {
            serverSocket.setReceiveBufferSize(512 * 1024);
        } catch (Throwable ignored) {
        }
        serverSocket.bind(new InetSocketAddress(requestedPort));
        stopped = false;
        if (fileOfferBroadcastExecutor == null || fileOfferBroadcastExecutor.isShutdown()) {
            fileOfferBroadcastExecutor = createBroadcastExecutor();
        }
        if (requestExecutor == null || requestExecutor.isShutdown()) {
            requestExecutor = createRequestExecutor();
        }
        acceptThread = startAcceptThread(serverSocket, "ClipboardSyncWebPortalHttp");
        try {
            httpsServerSocket = ClipboardSyncHttpsSocketFactory.createServerSocket(
                    requestedHttpsPort);
            httpsAcceptThread = startAcceptThread(
                    httpsServerSocket,
                    "ClipboardSyncWebPortalHttps");
        } catch (Throwable throwable) {
            logInfo(LOG_PREFIX + " portal HTTPS unavailable: "
                    + throwable.getClass().getSimpleName());
            closeQuietly(httpsServerSocket);
            httpsServerSocket = null;
            httpsAcceptThread = null;
        }
        logInfo(LOG_PREFIX + " portal sockets ready"
                + " instance=" + portalInstanceId
                + ", httpPort=" + getPort()
                + ", httpsPort=" + getHttpsPort());
    }

    public void stop() {
        logInfo(LOG_PREFIX + " portal stopping"
                + " instance=" + portalInstanceId
                + ", clients=" + eventClientCount());
        stopped = true;
        if (fileOfferBroadcastExecutor != null) {
            fileOfferBroadcastExecutor.shutdownNow();
        }
        if (requestExecutor != null) {
            requestExecutor.shutdownNow();
        }
        fileStreamHandler.abortAll();
        fileUploadHandler.shutdown();
        pairingRateLimiter.clear();
        closeQuietly(serverSocket);
        closeQuietly(httpsServerSocket);
        Thread thread = acceptThread;
        if (thread != null) {
            thread.interrupt();
        }
        Thread heartbeatThread = clientHeartbeatThread;
        clientHeartbeatThread = null;
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
        }
        Thread httpsThread = httpsAcceptThread;
        if (httpsThread != null) {
            httpsThread.interrupt();
        }
        List<EventClient> clientsToClose;
        synchronized (clientsLock) {
            clientsToClose = new ArrayList<>(eventClients);
            eventClients.clear();
        }
        for (EventClient client : clientsToClose) {
            client.close();
        }
        mediaStore.close();
    }

    public int getPort() {
        ServerSocket socket = serverSocket;
        return socket == null ? 0 : socket.getLocalPort();
    }

    int getHttpsPort() {
        ServerSocket socket = httpsServerSocket;
        return socket == null ? 0 : socket.getLocalPort();
    }

    PairingRateLimiter getPairingRateLimiter() {
        return pairingRateLimiter;
    }

    void setFileUploadHandler(FileUploadHandler handler) {
        if (handler != null) {
            this.fileUploadHandler = handler;
            this.fileUploadHandler.setIncomingOfferRegistry(incomingOfferRegistry);
            this.fileUploadHandler.setAskReceiveFilesSupplier(() -> askReceiveFilesSupplier.getAsBoolean());
            this.fileUploadHandler.setMaxFileSizeBytesSupplier(() -> maxFileSizeBytesSupplier.getAsLong());
            if (context != null) {
                this.fileUploadHandler.setContext(context);
            }
        }
    }

    public IncomingOfferRegistry getIncomingOfferRegistry() {
        return incomingOfferRegistry;
    }

    public void setContext(Context context) {
        this.context = context;
        if (fileUploadHandler != null) {
            fileUploadHandler.setContext(context);
        }
    }

    public void setAskReceiveFilesSupplier(BooleanSupplier supplier) {
        this.askReceiveFilesSupplier = supplier != null ? supplier : () -> true;
        if (this.fileUploadHandler != null) {
            this.fileUploadHandler.setAskReceiveFilesSupplier(() -> this.askReceiveFilesSupplier.getAsBoolean());
        }
    }

    public void setMaxFileSizeBytesSupplier(LongSupplier supplier) {
        this.maxFileSizeBytesSupplier = supplier != null
                ? supplier
                : () -> 10L * 1024L * 1024L * 1024L;
        if (this.fileUploadHandler != null) {
            this.fileUploadHandler.setMaxFileSizeBytesSupplier(() -> this.maxFileSizeBytesSupplier.getAsLong());
        }
    }

    public void setNotificationsEnabledSupplier(BooleanSupplier supplier) {
        this.notificationsEnabledSupplier = supplier;
    }

    void setImageEchoGuard(WebClipboardImageEchoGuard guard) {
        if (guard != null) {
            this.imageEchoGuard = guard;
        }
    }

    public boolean areNotificationsEnabled() {
        if (notificationsEnabledSupplier != null) {
            return notificationsEnabledSupplier.getAsBoolean();
        }
        Context ctx = context;
        if (ctx == null) {
            return true;
        }
        NotificationManager manager = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null || !manager.areNotificationsEnabled()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    FileUploadHandler getFileUploadHandler() {
        return fileUploadHandler;
    }

    public List<ConnectedClientSnapshot> getConnectedClients() {
        synchronized (clientsLock) {
            return Collections.unmodifiableList(buildClientSnapshotsLocked());
        }
    }

    String getPortalInstanceId() {
        return portalInstanceId;
    }

    public boolean kickClient(String id) {
        String clientId = sanitizeClientId(id);
        if (clientId.isBlank()) {
            return false;
        }
        List<EventClient> kickedClients = new ArrayList<>();
        synchronized (clientsLock) {
            Iterator<EventClient> iterator = eventClients.iterator();
            while (iterator.hasNext()) {
                EventClient client = iterator.next();
                if (!clientId.equals(client.id)) {
                    continue;
                }
                iterator.remove();
                kickedClients.add(client);
            }
            if (!kickedClients.isEmpty()) {
                revokedClientIds.add(clientId);
            }
        }
        if (!kickedClients.isEmpty()) {
            stopClientHeartbeatThreadIfIdle();
        }
        if (fileUploadHandler != null) {
            fileUploadHandler.getActiveUploadRegistry().abortClientUploads(clientId);
        }
        fileStreamHandler.abortClientStreams(clientId);
        for (EventClient client : kickedClients) {
            writeClientFrame(client,
                    buildSseFrame("kicked", "{\"ok\":true,\"reason\":\"manual\"}"),
                    "kicked");
            client.close();
        }
        if (!kickedClients.isEmpty()) {
            broadcastClientsEvent();
        }
        return !kickedClients.isEmpty();
    }

    void clearPhoneClipboardState() {
        latestPhoneKind = "";
        latestPhoneClipboardText = "";
        latestPhoneClipboardAtMs = 0L;
        latestPhoneImage = null;
        latestPhoneImageAtMs = 0L;
        latestPhoneImageSha256 = "";
        mediaStore.clear();
    }

    void publishPhoneClipboard(String text) {
        if (!hasClipboardText(text)) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (webEchoSuppressor.shouldSuppressClipboardEvent(text, nowMs)) {
            logInfo(LOG_PREFIX + " portal publish suppressed web echo"
                    + " len=" + text.length());
            return;
        }
        if ("text".equals(latestPhoneKind)
                && text.equals(latestPhoneClipboardText)
                && nowMs - latestPhoneClipboardAtMs <= DUPLICATE_SUPPRESSION_WINDOW_MS) {
            logInfo(LOG_PREFIX + " portal publish suppressed duplicate"
                    + " len=" + text.length());
            return;
        }
        latestPhoneKind = "text";
        latestPhoneClipboardText = text;
        latestPhoneClipboardImage = null;
        latestPhoneClipboardImageMime = "";
        latestPhoneClipboardType = "text";
        latestPhoneClipboardAtMs = nowMs;
        latestPhoneKind = "text";
        latestPhoneImage = null;
        latestPhoneImageAtMs = 0L;
        latestPhoneImageSha256 = "";
        imageEchoGuard.clearLastPublishedPhone();
        String clipId = "phone-" + nowMs + "-" + Long.toHexString(System.nanoTime());
        broadcastClipboardEvent(text, latestPhoneClipboardAtMs, "phone", "Phone", null, clipId);
    }

    public void publishPhoneImageClipboard(byte[] imageBytes, String mimeType) {
        if (imageBytes == null || imageBytes.length == 0) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        String hash = "img:" + sha256Hex(imageBytes);
        WebClipboardImageEchoGuard.ImageFingerprint fp =
                WebClipboardImageEchoGuard.computeFingerprint(imageBytes);
        if (webEchoSuppressor.shouldSuppressClipboardEvent(hash, nowMs)
                || imageEchoGuard.isRemoteEcho(fp)) {
            logInfo(LOG_PREFIX + " portal publish suppressed web image echo bytes=" + imageBytes.length);
            return;
        }
        if (imageEchoGuard.isDuplicatePhonePublish(fp)
                || (latestPhoneClipboardImage != null
                        && hash.equals("img:" + sha256Hex(latestPhoneClipboardImage))
                        && nowMs - latestPhoneClipboardAtMs <= DUPLICATE_SUPPRESSION_WINDOW_MS)) {
            logInfo(LOG_PREFIX + " portal publish suppressed duplicate image bytes=" + imageBytes.length);
            return;
        }
        if (!imageEchoGuard.tryBeginOutgoingPublish(fp, nowMs)) {
            logInfo(LOG_PREFIX + " portal publish blocked by image loop breaker bytes=" + imageBytes.length);
            return;
        }
        String effectiveMime = (mimeType != null && !mimeType.isEmpty()) ? mimeType : "image/png";
        WebClipboardMediaStore.MediaEntry entry = null;
        try {
            String detected = WebClipboardMediaStore.detectMimeType(imageBytes, effectiveMime);
            if (detected != null) {
                entry = mediaStore.put(imageBytes, detected, null);
                latestPhoneKind = "image";
                latestPhoneImage = entry;
                latestPhoneImageAtMs = nowMs;
                latestPhoneImageSha256 = WebClipboardMediaStore.sha256Hex(imageBytes);
            }
        } catch (Throwable ignored) {
        }
        latestPhoneClipboardImage = imageBytes;
        latestPhoneClipboardImageMime = effectiveMime;
        latestPhoneClipboardType = "image";
        latestPhoneClipboardText = "";
        latestPhoneClipboardAtMs = nowMs;
        String clipId = "phone-img-" + nowMs + "-" + Long.toHexString(System.nanoTime());
        broadcastImageClipboardEvent(imageBytes, latestPhoneClipboardImageMime, null, latestPhoneClipboardAtMs, "phone", "Phone", null, clipId);
    }

    boolean publishPhoneClipboardImage(byte[] imageBytes, String mimeType, String fileName) {
        if (imageBytes == null || imageBytes.length == 0
                || imageBytes.length > MAX_IMAGE_REQUEST_BODY_BYTES) {
            return false;
        }
        String detectedMime = WebClipboardMediaStore.detectMimeType(imageBytes, mimeType);
        if (detectedMime == null) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        String sha256 = WebClipboardMediaStore.sha256Hex(imageBytes);
        WebClipboardImageEchoGuard.ImageFingerprint fp =
                WebClipboardImageEchoGuard.computeFingerprint(imageBytes);
        if (webImageEchoSuppressor.shouldSuppressClipboardEvent(sha256, nowMs)
                || webEchoSuppressor.shouldSuppressClipboardEvent("img:" + sha256, nowMs)
                || imageEchoGuard.isRemoteEcho(fp)) {
            logInfo(LOG_PREFIX + " portal image publish suppressed web echo"
                    + " bytes=" + imageBytes.length);
            return true;
        }
        if (imageEchoGuard.isDuplicatePhonePublish(fp)
                || ("image".equals(latestPhoneKind)
                        && sha256.equals(latestPhoneImageSha256)
                        && nowMs - latestPhoneImageAtMs <= DUPLICATE_SUPPRESSION_WINDOW_MS)) {
            logInfo(LOG_PREFIX + " portal image publish suppressed duplicate"
                    + " bytes=" + imageBytes.length);
            return true;
        }
        if (!imageEchoGuard.tryBeginOutgoingPublish(fp, nowMs)) {
            logInfo(LOG_PREFIX + " portal image publish blocked by loop breaker"
                    + " bytes=" + imageBytes.length);
            return true;
        }
        WebClipboardMediaStore.MediaEntry entry;
        try {
            entry = mediaStore.put(imageBytes, detectedMime, fileName);
        } catch (Throwable throwable) {
            logInfo(LOG_PREFIX + " portal image store failed: "
                    + throwable.getClass().getSimpleName());
            return false;
        }
        latestPhoneKind = "image";
        latestPhoneImage = entry;
        latestPhoneImageAtMs = nowMs;
        latestPhoneImageSha256 = sha256;
        latestPhoneClipboardImage = imageBytes;
        latestPhoneClipboardImageMime = detectedMime;
        latestPhoneClipboardType = "image";
        latestPhoneClipboardText = "";
        latestPhoneClipboardAtMs = nowMs;
        String clipId = "phone-img-" + nowMs + "-" + Long.toHexString(System.nanoTime());
        broadcastImageClipboardEvent(imageBytes, detectedMime, entry, nowMs, "phone", "Phone", null, clipId);
        return true;
    }

    private long publishWebClipboard(String text, String senderLabel, String clientId, String clipId) {
        if (!hasClipboardText(text)) {
            return 0L;
        }
        latestWebClipboardText = text;
        latestWebClipboardImage = null;
        latestWebClipboardImageMime = "";
        latestWebClipboardType = "text";
        latestWebClipboardAtMs = System.currentTimeMillis();
        webEchoSuppressor.markWebApplied(text, latestWebClipboardAtMs);
        broadcastClipboardEvent(text, latestWebClipboardAtMs, "web", senderLabel, clientId, clipId);
        return latestWebClipboardAtMs;
    }

    private long publishWebImageClipboard(byte[] imageBytes, String mimeType, String senderLabel, String clientId, String clipId) {
        if (imageBytes == null || imageBytes.length == 0) {
            return 0L;
        }
        latestWebClipboardImage = imageBytes;
        latestWebClipboardImageMime = (mimeType != null && !mimeType.isEmpty()) ? mimeType : "image/png";
        latestWebClipboardType = "image";
        latestWebClipboardText = "";
        latestWebClipboardAtMs = System.currentTimeMillis();
        String sha256 = sha256Hex(imageBytes);
        String hash = "img:" + sha256;
        webEchoSuppressor.markWebApplied(hash, latestWebClipboardAtMs);
        webImageEchoSuppressor.markWebApplied(sha256, latestWebClipboardAtMs);
        imageEchoGuard.recordRemoteApplied(imageBytes);
        broadcastImageClipboardEvent(imageBytes, latestWebClipboardImageMime, null, latestWebClipboardAtMs, "web", senderLabel, clientId, clipId);
        return latestWebClipboardAtMs;
    }

    private void broadcastClipboardEvent(String text, long updatedAtMs, String source,
            String senderLabel, String clientId, String clipId) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("type", "text");
            payload.put("kind", "text");
            payload.put("text", text);
            payload.put("updatedAtMs", updatedAtMs);
            payload.put("source", source);
            if (senderLabel != null && !senderLabel.isBlank()) {
                payload.put("senderLabel", senderLabel);
            }
            if (clientId != null && !clientId.isBlank()) {
                payload.put("clientId", clientId);
            }
            if (clipId != null && !clipId.isBlank()) {
                payload.put("clipId", clipId);
            }
        } catch (Throwable ignored) {
            return;
        }
        String frame = "event: clipboard\r\n"
                + "data: " + payload.toString() + "\r\n\r\n";
        List<EventClient> clients = snapshotEventClients();
        logInfo(LOG_PREFIX + " portal published clipboard"
                + " instance=" + portalInstanceId
                + " source=" + source
                + " len=" + text.length()
                + ", clients=" + clients.size());
        List<EventClient> failedClients = writeFrameToClients(clients, frame, "clipboard");
        removeFailedEventClients(failedClients);
    }

    private void broadcastImageClipboardEvent(WebClipboardMediaStore.MediaEntry entry,
            long updatedAtMs, String source, String senderLabel, String clientId) {
        broadcastImageClipboardEvent(null, entry != null ? entry.mimeType : "", entry,
                updatedAtMs, source, senderLabel, clientId, null);
    }

    private void broadcastImageClipboardEvent(byte[] imageBytes, String mimeType,
            WebClipboardMediaStore.MediaEntry entry, long updatedAtMs,
            String source, String senderLabel, String clientId, String clipId) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("type", "image");
            payload.put("kind", "image");
            payload.put("hasImage", true);
            payload.put("text", "");
            if (entry != null) {
                putImageMetadata(payload, entry);
            } else {
                payload.put("mimeType", mimeType);
                payload.put("imageUrl", "/image/latest?source=" + source);
            }
            if (imageBytes != null) {
                payload.put("imageSize", imageBytes.length);
                if (imageBytes.length <= 4 * 1024 * 1024) {
                    String base64;
                    try {
                        base64 = android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP);
                    } catch (Throwable ignored) {
                        base64 = java.util.Base64.getEncoder().encodeToString(imageBytes);
                    }
                    payload.put("data", "data:" + mimeType + ";base64," + base64);
                }
            }
            payload.put("updatedAtMs", updatedAtMs);
            payload.put("source", source);
            if (senderLabel != null && !senderLabel.isBlank()) {
                payload.put("senderLabel", senderLabel);
            }
            if (clientId != null && !clientId.isBlank()) {
                payload.put("clientId", clientId);
            }
            if (clipId != null && !clipId.isBlank()) {
                payload.put("clipId", clipId);
            }
        } catch (Throwable ignored) {
            return;
        }
        String frame = "event: clipboard\r\n"
                + "data: " + payload.toString() + "\r\n\r\n";
        List<EventClient> clients = snapshotEventClients();
        long byteLen = imageBytes != null ? imageBytes.length : (entry != null ? entry.sizeBytes : 0L);
        logInfo(LOG_PREFIX + " portal published image clipboard"
                + " instance=" + portalInstanceId
                + " source=" + source
                + " bytes=" + byteLen
                + ", clients=" + clients.size());
        List<EventClient> failedClients = writeFrameToClients(clients, frame, "clipboard");
        removeFailedEventClients(failedClients);
    }

    private static void putImageMetadata(JSONObject payload, WebClipboardMediaStore.MediaEntry entry)
            throws Exception {
        payload.put("imageId", entry.id);
        payload.put("imageUrl", "/media/" + entry.id);
        payload.put("mimeType", entry.mimeType);
        payload.put("sizeBytes", entry.sizeBytes);
        if (entry.width > 0 && entry.height > 0) {
            payload.put("width", entry.width);
            payload.put("height", entry.height);
        }
        if (entry.fileName != null && !entry.fileName.isBlank()) {
            payload.put("fileName", entry.fileName);
        }
    }
    private void broadcastClientsEvent() {
        ClientsEventSnapshot snapshot = snapshotClientsEvent();
        List<EventClient> failedClients = writeFrameToClients(
                snapshot.clients,
                snapshot.frame,
                "clients");
        removeFailedEventClients(failedClients);
    }

    public void broadcastFileOffer(FileOffer offer) {
        if (offer == null || stopped) {
            return;
        }
        synchronized (clientsLock) {
            ensureClientHeartbeatThreadLocked();
        }
        fileOfferBroadcastExecutor.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("token", offer.getToken());
                payload.put("name", offer.getName());
                payload.put("size", offer.getSize());
                payload.put("mimeType", offer.getMimeType());
                payload.put("batchId", offer.getBatchId());
                payload.put("index", offer.getIndex());
                payload.put("total", offer.getTotal());
                payload.put("clientId", offer.getTargetClientId() != null ? offer.getTargetClientId() : "");
                String frame = "event: file\r\ndata: " + payload.toString() + "\r\n\r\n";
                List<EventClient> allClients = snapshotEventClients();
                List<EventClient> targetClients = new ArrayList<>();
                for (EventClient client : allClients) {
                    if (isEligibleFileOfferClient(client, offer.getTargetClientId())) {
                        targetClients.add(client);
                    }
                }
                if (!targetClients.isEmpty()) {
                    List<EventClient> failed = writeFrameToClients(targetClients, frame, "file");
                    removeFailedEventClients(failed);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private static boolean isEligibleFileOfferClient(EventClient client, String targetClientId) {
        if (client == null || client.id == null || client.id.isBlank()) {
            return false;
        }
        if (client.id.startsWith("web-")) {
            return false;
        }
        boolean isDesktop = client.id.startsWith("linux-")
                || client.id.startsWith("win-")
                || client.id.startsWith("mac-")
                || (client.agent != null && client.agent.startsWith("WebClip/"));
        if (!isDesktop) {
            return false;
        }
        if (targetClientId != null && !targetClientId.isBlank()) {
            return targetClientId.equals(client.id);
        }
        return true;
    }

    public boolean hasConnectedDesktopClients() {
        synchronized (clientsLock) {
            for (EventClient client : eventClients) {
                if (isEligibleFileOfferClient(client, null)) {
                    return true;
                }
            }
            return false;
        }
    }

    public FileStreamHandler getFileStreamHandler() {
        return fileStreamHandler;
    }

    public FileOfferRegistry getFileOfferRegistry() {
        return fileOfferRegistry;
    }

    public void setFileOfferRegistry(FileOfferRegistry registry) {
        this.fileOfferRegistry = registry != null ? registry : FileOfferRegistry.getInstance();
    }

    private static ExecutorService createBroadcastExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ClipboardSyncFileOfferBroadcast");
            t.setDaemon(true);
            return t;
        });
    }

    private static ExecutorService createRequestExecutor() {
        return new ThreadPoolExecutor(
                4,
                16,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(32),
                r -> {
                    Thread t = new Thread(r, "ClipboardSyncWebPortalClient");
                    t.setDaemon(true);
                    return t;
                });
    }

    private JSONObject buildClientsPayloadLocked() {
        JSONObject payload = new JSONObject();
        JSONArray clients = new JSONArray();
        try {
            for (ConnectedClientSnapshot client : buildClientSnapshotsLocked()) {
                JSONObject item = new JSONObject();
                item.put("id", client.id);
                item.put("address", client.address);
                item.put("label", client.label);
                if (client.browser != null && !client.browser.isBlank()) {
                    item.put("browser", client.browser);
                }
                if (client.agent != null && !client.agent.isBlank()) {
                    item.put("agent", client.agent);
                }
                item.put("connectedAtMs", client.connectedAtMs);
                clients.put(item);
            }
            payload.put("clients", clients);
        } catch (Throwable ignored) {
            JSONObject emptyPayload = new JSONObject();
            try {
                emptyPayload.put("clients", new JSONArray());
            } catch (Throwable ignoredAgain) {
                // Keep the empty object fallback.
            }
            return emptyPayload;
        }
        return payload;
    }

    private List<ConnectedClientSnapshot> buildClientSnapshotsLocked() {
        List<ConnectedClientSnapshot> snapshots = new ArrayList<>();
        Map<String, Integer> addressCounts = new HashMap<>();
        Map<String, Integer> emittedAddressCounts = new HashMap<>();
        for (EventClient client : eventClients) {
            addressCounts.put(client.address, addressCounts.getOrDefault(client.address, 0) + 1);
        }
        for (EventClient client : eventClients) {
            int index = emittedAddressCounts.getOrDefault(client.address, 0) + 1;
            emittedAddressCounts.put(client.address, index);
            String label = addressCounts.getOrDefault(client.address, 0) > 1
                    ? client.address + " #" + index
                    : client.address;
            snapshots.add(new ConnectedClientSnapshot(
                    client.id,
                    client.address,
                    label,
                    client.browser,
                    client.agent,
                    client.connectedAtMs));
        }
        return snapshots;
    }

    private List<EventClient> snapshotEventClients() {
        synchronized (clientsLock) {
            return new ArrayList<>(eventClients);
        }
    }

    private ClientsEventSnapshot snapshotClientsEvent() {
        synchronized (clientsLock) {
            return new ClientsEventSnapshot(
                    buildSseFrame("clients", buildClientsPayloadLocked().toString()),
                    new ArrayList<>(eventClients));
        }
    }

    private List<EventClient> writeFrameToClients(List<EventClient> clients, String frame,
            String frameType) {
        if (clients == null || clients.isEmpty()) {
            return Collections.emptyList();
        }
        List<EventClient> failedClients = new ArrayList<>();
        for (EventClient client : clients) {
            if (!writeClientFrame(client, frame, frameType)) {
                failedClients.add(client);
            }
        }
        return failedClients;
    }

    private void removeFailedEventClients(List<EventClient> failedClients) {
        if (failedClients == null || failedClients.isEmpty()) {
            return;
        }
        List<EventClient> removedClients = new ArrayList<>();
        synchronized (clientsLock) {
            for (EventClient client : failedClients) {
                if (eventClients.remove(client)) {
                    removedClients.add(client);
                }
            }
        }
        stopClientHeartbeatThreadIfIdle();
        for (EventClient client : removedClients) {
            client.close();
        }
    }

    private String buildSseFrame(String event, String data) {
        return "event: " + event + "\r\n"
                + "data: " + data + "\r\n\r\n";
    }

    private Thread startAcceptThread(ServerSocket listenSocket, String name) {
        Thread thread = new Thread(() -> runAcceptLoop(listenSocket), name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private Thread startClientHeartbeatThread() {
        Thread thread = new Thread(this::runClientHeartbeatLoop, "ClipboardSyncWebPortalHeartbeat");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private void runClientHeartbeatLoop() {
        Thread currentThread = Thread.currentThread();
        try {
            while (!stopped) {
                sleepQuietly(CLIENT_HEARTBEAT_INTERVAL_MS);
                if (stopped) {
                    return;
                }
                long now = System.currentTimeMillis();
                fileStreamHandler.checkStalledStreams(now, 45_000L);
                fileOfferRegistry.cleanExpiredOffers(now);
                fileUploadHandler.cleanExpiredSessions(now);
                incomingOfferRegistry.cleanExpiredOffers(now,
                        fileUploadHandler.getActiveUploadRegistry()::hasActiveBatch);
                List<EventClient> clients = snapshotEventClients();
                if (clients.isEmpty() && !fileStreamHandler.hasActiveStreams() && fileOfferRegistry.size() == 0 && !fileUploadHandler.hasActiveUploads() && incomingOfferRegistry.size() == 0) {
                    stopClientHeartbeatThreadIfIdle();
                    return;
                }
                if (!clients.isEmpty()) {
                    List<EventClient> failedClients = writeFrameToClients(
                            clients,
                            ": heartbeat\r\n\r\n",
                            "heartbeat");
                    removeFailedEventClients(failedClients);
                    if (eventClientCount() == 0 && !fileStreamHandler.hasActiveStreams() && fileOfferRegistry.size() == 0 && !fileUploadHandler.hasActiveUploads() && incomingOfferRegistry.size() == 0) {
                        return;
                    }
                    if (!failedClients.isEmpty()) {
                        broadcastClientsEvent();
                    }
                }
            }
        } finally {
            clearHeartbeatThreadIfCurrent(currentThread);
        }
    }

    private void runAcceptLoop(ServerSocket listenSocket) {
        while (!stopped) {
            try {
                Socket socket = listenSocket.accept();
                try {
                    socket.setTcpNoDelay(true);
                    socket.setReceiveBufferSize(512 * 1024);
                    socket.setSendBufferSize(512 * 1024);
                } catch (Throwable ignored) {
                }
                ExecutorService executor = requestExecutor;
                if (executor == null || executor.isShutdown()) {
                    closeQuietly(socket);
                    continue;
                }
                try {
                    executor.execute(() -> handleClient(socket));
                } catch (RejectedExecutionException rejected) {
                    try {
                        writeResponse(socket, 503, "Service Unavailable",
                                "application/json; charset=utf-8",
                                "{\"ok\":false,\"error\":\"server_busy\"}");
                    } catch (Throwable ignored) {
                        closeQuietly(socket);
                    }
                }
            } catch (Throwable ignored) {
                if (!stopped) {
                    sleepQuietly(100L);
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        boolean shouldCloseSocket = true;
        try {
            InputStream input = new BufferedInputStream(socket.getInputStream(), 16 * 1024);
            for (int reqCount = 0; reqCount < 100 && !stopped; reqCount++) {
                socket.setSoTimeout(reqCount == 0 ? 10_000 : 15_000);
                String requestLine;
                try {
                    requestLine = readHttpLine(input);
                } catch (SocketTimeoutException timeout) {
                    break;
                }
                if (requestLine == null || requestLine.isBlank()) {
                    break;
                }
                Request request = readRequestHeaders(requestLine, input);
                if (request.headersTooLarge) {
                    currentKeepAlive.set(Boolean.FALSE);
                    writeResponse(socket, 431, "Request Header Fields Too Large",
                            "application/json; charset=utf-8",
                            "{\"ok\":false,\"error\":\"headers_too_large\"}");
                    shouldCloseSocket = false;
                    break;
                }
                boolean isStreamingRoute = ("GET".equals(request.method) && "/events".equals(request.path))
                        || ("POST".equals(request.method) && "/files/upload".equals(request.path))
                        || ("GET".equals(request.method) && request.path.startsWith("/files/")
                                && !request.path.startsWith("/files/upload/")
                                && !request.path.startsWith("/files/offer/"));
                boolean keepAlive = !isStreamingRoute
                        && "HTTP/1.1".equals(request.httpVersion)
                        && !"close".equalsIgnoreCase(request.header("connection"));
                currentKeepAlive.set(keepAlive);
                boolean continueLoop = handleSingleRequest(socket, input, request);
                if (isStreamingRoute) {
                    shouldCloseSocket = false;
                    break;
                }
                if (!continueLoop || !keepAlive) {
                    shouldCloseSocket = false;
                    break;
                }
            }
        } catch (Throwable throwable) {
            logInfo(LOG_PREFIX + " error handling client request: " + throwable.getMessage());
            currentKeepAlive.set(Boolean.FALSE);
            try {
                if (socket != null && !socket.isClosed() && !socket.isOutputShutdown()) {
                    writeResponse(socket, 500, "Internal Server Error", "application/json; charset=utf-8",
                            "{\"ok\":false,\"error\":\"internal_server_error\"}");
                    shouldCloseSocket = false;
                }
            } catch (Throwable ignored) {
            }
        } finally {
            currentKeepAlive.remove();
            if (shouldCloseSocket) {
                closeQuietly(socket);
            }
        }
    }

    private boolean handleSingleRequest(Socket socket, InputStream input, Request request) throws Exception {
        if (requiresActiveClientSession(request)
                && isRevokedClientId(requestClientId(request))) {
            currentKeepAlive.set(Boolean.FALSE);
            writeResponse(socket, 401, "Unauthorized", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"client_revoked\"}");
            return false;
        }
        if ("GET".equals(request.method) && "/".equals(request.path)) {
            currentKeepAlive.set(Boolean.FALSE);
            writeAssetResponse(socket, "index.html", "text/html; charset=utf-8",
                    INDEX_HTML.getBytes(StandardCharsets.UTF_8));
            return false;
        }
        if ("GET".equals(request.method) && request.path.startsWith("/assets/")) {
            currentKeepAlive.set(Boolean.FALSE);
            writeAssetResponse(socket, request.path.substring(1),
                    contentTypeForPath(request.path), null);
            return false;
        }
        if ("GET".equals(request.method) && isRootAssetRequest(request.path)) {
            currentKeepAlive.set(Boolean.FALSE);
            writeAssetResponse(socket, request.path.substring(1),
                    contentTypeForPath(request.path), null);
            return false;
        }
        if ("GET".equals(request.method) && "/status".equals(request.path)) {
            boolean statusAuthorized = !securityConfig.pairingRequired;
            if (securityConfig.pairingRequired) {
                String suppliedCode = extractSuppliedPairingCode(request);
                if (!suppliedCode.isBlank()) {
                    InetAddress remoteAddress = socket != null ? socket.getInetAddress() : null;
                    long retryAfter = pairingRateLimiter.getRetryAfterSeconds(remoteAddress);
                    if (retryAfter > 0) {
                        writeResponse(socket, 429, "Too Many Requests",
                                "application/json; charset=utf-8",
                                "{\"ok\":false,\"error\":\"rate_limited\"}",
                                Collections.singletonMap("Retry-After", String.valueOf(retryAfter)));
                        return Boolean.TRUE.equals(currentKeepAlive.get());
                    }
                    if (isAuthorized(request)) {
                        pairingRateLimiter.recordSuccess(remoteAddress);
                        statusAuthorized = true;
                    } else {
                        pairingRateLimiter.recordFailure(remoteAddress);
                        statusAuthorized = false;
                    }
                }
            }
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                    buildStatusJson(request, socket, statusAuthorized));
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if (requiresPairing(request, socket)) {
            InetAddress remoteAddress = socket != null ? socket.getInetAddress() : null;
            long retryAfter = pairingRateLimiter.getRetryAfterSeconds(remoteAddress);
            if (retryAfter > 0) {
                writeResponse(socket, 429, "Too Many Requests", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"rate_limited\"}",
                        Collections.singletonMap("Retry-After", String.valueOf(retryAfter)));
                return Boolean.TRUE.equals(currentKeepAlive.get());
            }
            String suppliedCode = extractSuppliedPairingCode(request);
            if (suppliedCode.isBlank()) {
                writeResponse(socket, 401, "Unauthorized", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"pairing_required\"}");
                return Boolean.TRUE.equals(currentKeepAlive.get());
            }
            if (!isAuthorized(request)) {
                pairingRateLimiter.recordFailure(remoteAddress);
                writeResponse(socket, 401, "Unauthorized", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"pairing_required\"}");
                return Boolean.TRUE.equals(currentKeepAlive.get());
            }
            pairingRateLimiter.recordSuccess(remoteAddress);
        }
        if ("GET".equals(request.method) && request.path.startsWith("/files/upload/")) {
            String uploadId = request.path.substring("/files/upload/".length());
            fileUploadHandler.handleUploadStatus(socket, uploadId, this::writeResponse);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("GET".equals(request.method) && request.path.startsWith("/files/offer/")) {
            String batchId = request.path.substring("/files/offer/".length());
            handleGetFileOfferStatus(socket, batchId);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("DELETE".equals(request.method) && request.path.startsWith("/files/batch/")) {
            String batchId = request.path.substring("/files/batch/".length());
            handleDeleteFileBatch(socket, batchId);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/files/upload".equals(request.path)) {
            currentKeepAlive.set(Boolean.FALSE);
            synchronized (clientsLock) {
                ensureClientHeartbeatThreadLocked();
            }
            fileUploadHandler.handleUpload(socket, input, request.headers, this::writeResponse,
                    requestClientId(request));
            return false;
        }
        readRequestBody(request, input, socket);
        if (request.bodyTooLarge) {
            currentKeepAlive.set(Boolean.FALSE);
            writeResponse(socket, 413, "Payload Too Large",
                    "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"payload_too_large\"}");
            return false;
        }
        if ("GET".equals(request.method) && "/events".equals(request.path)) {
            currentKeepAlive.set(Boolean.FALSE);
            attachEventClient(socket, request.header("user-agent"), request.query("clientId"));
            return false;
        }
        if ("GET".equals(request.method) && "/state".equals(request.path)) {
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                    buildLatestStateJson());
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("GET".equals(request.method) && request.path.startsWith("/media/")) {
            handleMediaGet(socket, request.path.substring("/media/".length()));
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("GET".equals(request.method) && "/image/latest".equals(request.path)) {
            handleGetLatestImage(socket, request);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("GET".equals(request.method) && "/clients".equals(request.path)) {
            synchronized (clientsLock) {
                writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                        buildClientsPayloadLocked().toString());
            }
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("GET".equals(request.method) && request.path.startsWith("/files/")) {
            currentKeepAlive.set(Boolean.FALSE);
            fileStreamHandler.handleFileDownload(
                    socket,
                    request.path.substring("/files/".length()),
                    request.header("range"),
                    fileOfferRegistry,
                    () -> stopped,
                    requestClientId(request));
            return false;
        }
        if ("POST".equals(request.method) && "/files/offer".equals(request.path)) {
            if (!isJsonContentType(request.header("content-type"))) {
                writeResponse(socket, 415, "Unsupported Media Type", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"unsupported_media_type\"}");
                return Boolean.TRUE.equals(currentKeepAlive.get());
            }
            handlePostFileOffer(socket, request.body);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && request.path.startsWith("/files/offer/") && request.path.endsWith("/respond")) {
            if (!isJsonContentType(request.header("content-type"))) {
                writeResponse(socket, 415, "Unsupported Media Type", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"unsupported_media_type\"}");
                return Boolean.TRUE.equals(currentKeepAlive.get());
            }
            String sub = request.path.substring("/files/offer/".length());
            String batchId = sub.substring(0, sub.length() - "/respond".length());
            handlePostFileOfferRespond(socket, batchId, request.body);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/clipboard".equals(request.path)) {
            handleClipboardPost(socket, request.body);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/clipboard-image".equals(request.path)) {
            handleClipboardImagePost(socket, request);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/clear".equals(request.path)) {
            handleClearPost(socket);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/clients/kick".equals(request.path)) {
            handleKickClientPost(socket, request.body);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/phone-clipboard".equals(request.path)) {
            handlePhoneClipboardIngressPost(socket, request);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        if ("POST".equals(request.method) && "/phone-clipboard-image".equals(request.path)) {
            handlePhoneClipboardImageIngressPost(socket, request);
            return Boolean.TRUE.equals(currentKeepAlive.get());
        }
        writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                "{\"ok\":false,\"error\":\"not_found\"}");
        return Boolean.TRUE.equals(currentKeepAlive.get());
    }

    private static boolean isJsonContentType(String contentType) {
        if (contentType == null) {
            return false;
        }
        String normalized = contentType.trim().toLowerCase(Locale.US);
        return normalized.equals("application/json") || normalized.startsWith("application/json;");
    }

    private void handleDeleteFileBatch(Socket socket, String batchId) throws Exception {
        if (batchId == null || batchId.isBlank()) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_batch_id\"}");
            return;
        }
        fileUploadHandler.getActiveUploadRegistry().abortAndRemoveBatch(batchId);
        fileOfferRegistry.cancelBatch(batchId);
        fileStreamHandler.abortBatchStreams(batchId);
        FileTransferNotificationManager.getInstance().cancelBatch(batchId);
        FileTransferNotificationManager.getInstance().dismissOfferNotification(batchId);
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                "{\"ok\":true,\"batchId\":" + JSONObject.quote(batchId) + "}");
    }

    private void handleGetFileOfferStatus(Socket socket, String batchId) throws Exception {
        if (batchId == null || batchId.isBlank()) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_batch_id\"}");
            return;
        }
        IncomingOfferRegistry.OfferState state = incomingOfferRegistry.getState(batchId);
        if (state != null) {
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                    "{\"ok\":true,\"state\":\"" + state.name().toLowerCase(Locale.US) + "\"}");
            return;
        }
        if (fileOfferRegistry.hasBatch(batchId)) {
            boolean accepted = fileOfferRegistry.isBatchAccepted(batchId);
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                    "{\"ok\":true,\"state\":\"" + (accepted ? "accepted" : "pending") + "\"}");
            return;
        }
        writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                "{\"ok\":false,\"error\":\"offer_not_found\"}");
    }

    private void handlePostFileOffer(Socket socket, String body) throws Exception {
        if (!fileUploadHandler.isAcceptFilesAllowed()) {
            writeResponse(socket, 403, "Forbidden", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"uploads_disabled\"}");
            return;
        }
        JSONObject json;
        try {
            json = new JSONObject(body != null ? body : "{}");
        } catch (Throwable t) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_json\"}");
            return;
        }
        String batchId = json.optString("batchId", "");
        if (batchId.isBlank()) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"missing_batch_id\"}");
            return;
        }
        long totalSize = json.optLong("totalSize", 0L);
        JSONArray filesArray = json.optJSONArray("files");
        if (filesArray != null && filesArray.length() > FileOfferRegistry.MAX_OFFERS_PER_BATCH) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"too_many_files\"}");
            return;
        }
        long maxFileSizeBytes = maxFileSizeBytesSupplier != null
                ? maxFileSizeBytesSupplier.getAsLong()
                : (10L * 1024L * 1024L * 1024L);
        List<IncomingOfferRegistry.FileInfo> files = new ArrayList<>();
        if (filesArray != null) {
            for (int i = 0; i < filesArray.length(); i++) {
                JSONObject fileObj = filesArray.optJSONObject(i);
                if (fileObj != null) {
                    long fSize = fileObj.optLong("size", 0L);
                    if (maxFileSizeBytes > 0L && fSize > maxFileSizeBytes) {
                        writeResponse(socket, 413, "Payload Too Large", "application/json; charset=utf-8",
                                "{\"ok\":false,\"error\":\"file_too_large\"}");
                        return;
                    }
                    files.add(new IncomingOfferRegistry.FileInfo(
                            fileObj.optString("name", "file"),
                            fSize));
                }
            }
        }
        if (maxFileSizeBytes > 0L && files.isEmpty() && totalSize > maxFileSizeBytes) {
            writeResponse(socket, 413, "Payload Too Large", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"file_too_large\"}");
            return;
        }
        boolean ask = askReceiveFilesSupplier != null ? askReceiveFilesSupplier.getAsBoolean() : true;
        if (!ask) {
            incomingOfferRegistry.register(batchId, files, totalSize, true);
            synchronized (clientsLock) {
                ensureClientHeartbeatThreadLocked();
            }
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                    "{\"ok\":true,\"state\":\"accepted\"}");
            return;
        }
        if (!areNotificationsEnabled()) {
            writeResponse(socket, 409, "Conflict", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"notifications_disabled\"}");
            return;
        }
        incomingOfferRegistry.register(batchId, files, totalSize, false);
        synchronized (clientsLock) {
            ensureClientHeartbeatThreadLocked();
        }
        FileTransferNotificationManager.getInstance().showOfferNotification(batchId, files, totalSize);
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                "{\"ok\":true,\"state\":\"pending\"}");
    }

    private void handlePostFileOfferRespond(Socket socket, String batchId, String body) throws Exception {
        if (batchId == null || batchId.isBlank()) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_batch_id\"}");
            return;
        }
        JSONObject json;
        try {
            json = new JSONObject(body != null ? body : "{}");
        } catch (Throwable t) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_json\"}");
            return;
        }
        if (!json.has("accept")) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"missing_accept_field\"}");
            return;
        }
        boolean accept = json.optBoolean("accept", false);
        if (fileOfferRegistry.hasBatch(batchId)) {
            if (accept) {
                fileOfferRegistry.acceptBatch(batchId);
            } else {
                fileOfferRegistry.declineBatch(batchId);
                FileTransferNotificationManager.getInstance().cancelBatch(batchId);
            }
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                    "{\"ok\":true,\"state\":\"" + (accept ? "accepted" : "declined") + "\"}");
            return;
        }
        if (incomingOfferRegistry.get(batchId) != null) {
            writeResponse(socket, 403, "Forbidden", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"local_approval_required\"}");
            return;
        }
        writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                "{\"ok\":false,\"error\":\"offer_not_found\"}");
    }

    private Request readRequestHeaders(String requestLine, InputStream input) throws Exception {
        String[] parts = requestLine.split(" ");
        Request request = new Request();
        request.method = parts.length > 0 ? parts[0].toUpperCase(Locale.US) : "";
        request.path = parts.length > 1 ? parts[1] : "/";
        request.httpVersion = parts.length > 2 ? parts[2].toUpperCase(Locale.US) : "HTTP/1.0";
        request.headers = new HashMap<>();
        request.query = new HashMap<>();
        int queryIndex = request.path.indexOf('?');
        if (queryIndex >= 0) {
            request.query = parseQuery(request.path.substring(queryIndex + 1));
            request.path = request.path.substring(0, queryIndex);
        }
        long contentLength = 0L;
        int headerCount = 0;
        int totalHeaderBytes = requestLine.length();
        String line;
        while ((line = readHttpLine(input)) != null && !line.isEmpty()) {
            headerCount++;
            totalHeaderBytes += line.length() + 2;
            if (headerCount > MAX_HEADER_COUNT || totalHeaderBytes > MAX_TOTAL_HEADER_BYTES) {
                request.headersTooLarge = true;
                break;
            }
            int separator = line.indexOf(':');
            if (separator <= 0) {
                continue;
            }
            String name = line.substring(0, separator).trim();
            String value = line.substring(separator + 1).trim();
            if (!name.isBlank()) {
                request.headers.put(name.toLowerCase(Locale.US), value);
            }
            if ("content-length".equalsIgnoreCase(name)) {
                contentLength = parseContentLengthLong(value);
            }
        }
        request.contentLength = contentLength;
        request.body = "";
        request.rawBody = new byte[0];
        return request;
    }

    private void readRequestBody(Request request, InputStream input, Socket socket) throws Exception {
        long contentLength = request.contentLength;
        boolean isBinaryUpload = isBinaryImageUploadPath(request.method, request.path);
        int maxAllowedBytes = isBinaryUpload ? MAX_IMAGE_REQUEST_BODY_BYTES : MAX_REQUEST_BODY_BYTES;
        if (contentLength > 0L) {
            if (contentLength > maxAllowedBytes) {
                request.bodyTooLarge = true;
                request.body = "";
                request.rawBody = new byte[0];
                return;
            }
            if (isBinaryUpload && !canAcceptBinaryUploadBody(request, socket)) {
                request.body = "";
                request.rawBody = new byte[0];
                return;
            }
            if (isBinaryUpload && socket != null) {
                socket.setSoTimeout(IMAGE_READ_TIMEOUT_MS);
            }
            byte[] bytes = new byte[(int) contentLength];
            int read = 0;
            while (read < bytes.length) {
                int count = input.read(bytes, read, bytes.length - read);
                if (count < 0) {
                    break;
                }
                read += count;
            }
            if (read != bytes.length) {
                request.bodyIncomplete = true;
                byte[] truncated = new byte[read];
                System.arraycopy(bytes, 0, truncated, 0, read);
                bytes = truncated;
            }
            request.rawBody = bytes;
            request.body = isBinaryUpload ? "" : new String(bytes, StandardCharsets.UTF_8);
        } else {
            request.rawBody = new byte[0];
            request.body = "";
        }
    }

    private boolean canAcceptBinaryUploadBody(Request request, Socket socket) {
        if ("/phone-clipboard-image".equals(request.path)) {
            return socket != null
                    && socket.getInetAddress() != null
                    && socket.getInetAddress().isLoopbackAddress()
                    && isLoopbackIngressAuthorized(request);
        }
        if (requiresPairing(request, socket) && !isAuthorized(request)) {
            return false;
        }
        return !isRevokedClientId(requestClientId(request));
    }

    private static boolean isBinaryImageUploadPath(String method, String path) {
        return "POST".equals(method)
                && ("/clipboard-image".equals(path) || "/phone-clipboard-image".equals(path));
    }

    private Map<String, String> parseQuery(String query) {
        Map<String, String> result = new HashMap<>();
        if (query == null || query.isBlank()) {
            return result;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int separator = pair.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            String key = decodeUtf8(pair.substring(0, separator));
            String value = decodeUtf8(pair.substring(separator + 1));
            if (!key.isBlank()) {
                result.put(key, value);
            }
        }
        return result;
    }

    private boolean requiresPairing(Request request, Socket socket) {
        if (!securityConfig.pairingRequired) {
            return false;
        }
        if ("POST".equals(request.method)
                && ("/phone-clipboard".equals(request.path)
                || "/phone-clipboard-image".equals(request.path))
                && socket != null
                && socket.getInetAddress() != null
                && socket.getInetAddress().isLoopbackAddress()) {
            return false;
        }
        return "/events".equals(request.path)
                || "/state".equals(request.path)
                || "/image/latest".equals(request.path)
                || "/clipboard".equals(request.path)
                || "/clipboard-image".equals(request.path)
                || "/clear".equals(request.path)
                || "/clients".equals(request.path)
                || "/clients/kick".equals(request.path)
                || "/phone-clipboard".equals(request.path)
                || "/phone-clipboard-image".equals(request.path)
                || request.path.startsWith("/media/")
                || request.path.startsWith("/files/");
    }

    private String extractSuppliedPairingCode(Request request) {
        if (request == null) {
            return "";
        }
        String suppliedCode = request.query("code");
        if (suppliedCode.isBlank()) {
            suppliedCode = request.query("pairingCode");
        }
        if (suppliedCode.isBlank()) {
            suppliedCode = request.header("x-pairing-code");
        }
        if (suppliedCode.isBlank()) {
            suppliedCode = extractField(request.body, "code");
        }
        if (suppliedCode.isBlank()) {
            suppliedCode = extractField(request.body, "pairingCode");
        }
        return suppliedCode;
    }

    private boolean isAuthorized(Request request) {
        if (!securityConfig.pairingRequired) {
            return true;
        }
        String suppliedCode = extractSuppliedPairingCode(request);
        if (suppliedCode.isBlank()) {
            return false;
        }
        String expectedCode = securityConfig.pairingCode == null ? "" : securityConfig.pairingCode;
        String sanitizedSuppliedCode = WebClipboardPreferences.sanitizePairingCode(suppliedCode);
        return MessageDigest.isEqual(
                expectedCode.getBytes(StandardCharsets.UTF_8),
                sanitizedSuppliedCode.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isLoopbackIngressAuthorized(Request request) {
        String expectedToken = securityConfig.loopbackIngressToken;
        String suppliedToken = request == null ? "" : request.header("x-loopback-ingress-token");
        return ClipboardSyncLoopbackAuth.tokenMatches(expectedToken, suppliedToken);
    }

    private String readHttpLine(InputStream input) throws Exception {
        StringBuilder builder = new StringBuilder();
        int current;
        boolean sawAny = false;
        while ((current = input.read()) >= 0) {
            sawAny = true;
            if (current == '\n') {
                break;
            }
            if (current != '\r') {
                builder.append((char) current);
            }
            if (builder.length() > 8192) {
                break;
            }
        }
        if (!sawAny && builder.length() == 0) {
            return null;
        }
        return builder.toString();
    }

    private void handleClipboardPost(Socket socket, String body) throws Exception {
        String type = extractField(body, "type");
        String mimeType = extractField(body, "mimeType");
        String data = extractField(body, "data");
        String text = extractText(body);
        String clientId = sanitizeClientId(extractClientId(body));
        String messageId = sanitizeMessageId(extractField(body, "messageId"));
        String clipId = extractField(body, "clipId");

        boolean isImage = "image".equalsIgnoreCase(type) || (data != null && data.startsWith("data:image/"));
        if (isImage) {
            byte[] imageBytes = extractImageBytesFromPayload(body, data);
            if (imageBytes == null || imageBytes.length == 0) {
                writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"empty_image\"}");
                return;
            }
            if (mimeType == null || mimeType.isEmpty()) {
                mimeType = extractMimeTypeFromDataUrl(data, "image/png");
            }
            long nowMs = System.currentTimeMillis();
            String sha256 = sha256Hex(imageBytes);
            webEchoSuppressor.markWebApplied("img:" + sha256, nowMs);
            webImageEchoSuppressor.markWebApplied(sha256, nowMs);
            imageEchoGuard.recordRemoteApplied(imageBytes);
            try {
                bridge.applyDesktopImage(imageBytes, mimeType);
            } catch (Throwable throwable) {
                writeResponse(socket, 500, "Internal Server Error", "application/json; charset=utf-8",
                        buildAckJson(false, messageId, clientId, "failed", 0L, "apply_failed"));
                return;
            }
            long appliedAtMs = publishWebImageClipboard(imageBytes, mimeType, senderLabelFor(socket), clientId, clipId);
            String ackJson = buildAckJson(true, messageId, clientId, "applied", appliedAtMs, "");
            broadcastAckEvent(ackJson);
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8", ackJson);
            return;
        }

        if (!hasClipboardText(text)) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"empty_text\"}");
            return;
        }
        try {
            bridge.applyDesktopClipboard(text);
        } catch (Throwable throwable) {
            writeResponse(socket, 500, "Internal Server Error", "application/json; charset=utf-8",
                    buildAckJson(false, messageId, clientId, "failed", 0L, "apply_failed"));
            return;
        }
        long appliedAtMs = publishWebClipboard(text, senderLabelFor(socket), clientId, clipId);
        String ackJson = buildAckJson(true, messageId, clientId, "applied", appliedAtMs, "");
        broadcastAckEvent(ackJson);
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                ackJson);
    }

    private void handleKickClientPost(Socket socket, String body) throws Exception {
        String clientId = extractField(body, "id");
        boolean kicked = kickClient(clientId);
        JSONObject payload = new JSONObject();
        payload.put("ok", true);
        payload.put("kicked", kicked);
        payload.put("id", sanitizeClientId(clientId));
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                payload.toString());
    }

    private void handleClipboardImagePost(Socket socket, Request request) throws Exception {
        if (request != null && request.bodyIncomplete) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"incomplete_image\"}");
            return;
        }
        byte[] rawBody = request == null ? null : request.rawBody;
        if (rawBody == null || rawBody.length == 0) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"empty_image\"}");
            return;
        }
        String declaredMime = request.header("content-type");
        String detectedMime = WebClipboardMediaStore.detectMimeType(rawBody, declaredMime);
        if (detectedMime == null) {
            writeResponse(socket, 415, "Unsupported Media Type", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"unsupported_image_type\"}");
            return;
        }
        String clientId = requestClientId(request);
        String messageId = sanitizeMessageId(
                !request.query("messageId").isBlank()
                        ? request.query("messageId")
                        : request.header("x-message-id"));
        String fileName = !request.query("fileName").isBlank()
                ? request.query("fileName")
                : request.header("x-file-name");
        WebClipboardMediaStore.MediaEntry entry;
        try {
            entry = mediaStore.put(rawBody, detectedMime, fileName);
        } catch (Throwable throwable) {
            writeResponse(socket, 500, "Internal Server Error", "application/json; charset=utf-8",
                    buildAckJson(false, messageId, clientId, "failed", 0L, "store_failed"));
            return;
        }
        long appliedAtMs = System.currentTimeMillis();
        webImageEchoSuppressor.markWebApplied(entry.sha256, appliedAtMs);
        webEchoSuppressor.markWebApplied("img:" + entry.sha256, appliedAtMs);
        imageEchoGuard.recordRemoteApplied(rawBody);
        try {
            bridge.applyDesktopClipboardImage(rawBody, entry.mimeType, entry.fileName);
        } catch (Throwable throwable) {
            writeResponse(socket, 500, "Internal Server Error", "application/json; charset=utf-8",
                    buildAckJson(false, messageId, clientId, "failed", 0L, "apply_failed"));
            return;
        }
        broadcastImageClipboardEvent(entry, appliedAtMs, "web", senderLabelFor(socket), clientId);
        String ackJson = buildImageAckJson(true, messageId, clientId, "applied", appliedAtMs, "", entry);
        broadcastAckEvent(ackJson);
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8", ackJson);
    }

    private void handleClearPost(Socket socket) throws Exception {
        clearPhoneClipboardState();
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                "{\"ok\":true}");
    }

    private void handleMediaGet(Socket socket, String imageId) throws Exception {
        WebClipboardMediaStore.MediaEntry entry = mediaStore.get(imageId);
        if (entry == null) {
            writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"media_not_found\"}");
            return;
        }
        byte[] bytes = mediaStore.readBytes(imageId);
        if (bytes == null) {
            writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"media_not_found\"}");
            return;
        }
        writeResponse(socket, 200, "OK", entry.mimeType, bytes);
    }

    private void handlePhoneClipboardImageIngressPost(Socket socket, Request request) throws Exception {
        if (socket == null || socket.getInetAddress() == null
                || !socket.getInetAddress().isLoopbackAddress()) {
            writeResponse(socket, 403, "Forbidden", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"loopback_required\"}");
            return;
        }
        if (!isLoopbackIngressAuthorized(request)) {
            writeResponse(socket, 403, "Forbidden", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_loopback_token\"}");
            return;
        }
        if (request.bodyIncomplete) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"incomplete_image\"}");
            return;
        }
        byte[] rawBody = request.rawBody;
        if (rawBody == null || rawBody.length == 0) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"empty_image\"}");
            return;
        }
        String declaredMime = request.header("content-type");
        if (WebClipboardMediaStore.detectMimeType(rawBody, declaredMime) == null) {
            writeResponse(socket, 415, "Unsupported Media Type", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"unsupported_image_type\"}");
            return;
        }
        String fileName = !request.header("x-file-name").isBlank()
                ? request.header("x-file-name")
                : request.query("fileName");
        boolean published = publishPhoneClipboardImage(rawBody, declaredMime, fileName);
        if (!published) {
            writeResponse(socket, 500, "Internal Server Error", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"image_publish_failed\"}");
            return;
        }
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                "{\"ok\":true}");
    }

    private void handlePhoneClipboardIngressPost(Socket socket, Request request) throws Exception {
        if (socket == null || socket.getInetAddress() == null
                || !socket.getInetAddress().isLoopbackAddress()) {
            writeResponse(socket, 403, "Forbidden", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"loopback_required\"}");
            return;
        }
        if (!isLoopbackIngressAuthorized(request)) {
            writeResponse(socket, 403, "Forbidden", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"invalid_loopback_token\"}");
            return;
        }
        String type = extractField(request.body, "type");
        if ("image".equalsIgnoreCase(type)) {
            String data = extractField(request.body, "data");
            String mimeType = extractField(request.body, "mimeType");
            byte[] imageBytes = extractImageBytesFromPayload(request.body, data);
            if (imageBytes == null || imageBytes.length == 0) {
                writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"empty_image\"}");
                return;
            }
            if (mimeType == null || mimeType.isEmpty()) {
                mimeType = "image/png";
            }
            publishPhoneImageClipboard(imageBytes, mimeType);
            writeResponse(socket, 200, "OK", "application/json; charset=utf-8", "{\"ok\":true}");
            return;
        }
        String text = extractText(request.body);
        if (!hasClipboardText(text)) {
            writeResponse(socket, 400, "Bad Request", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"empty_text\"}");
            return;
        }
        publishPhoneClipboard(text);
        writeResponse(socket, 200, "OK", "application/json; charset=utf-8",
                "{\"ok\":true}");
    }

    private void handleGetLatestImage(Socket socket, Request request) throws Exception {
        String source = request.query != null ? request.query.get("source") : null;
        byte[] imageBytes;
        String mimeType;
        if ("web".equalsIgnoreCase(source)) {
            imageBytes = latestWebClipboardImage;
            mimeType = latestWebClipboardImageMime;
        } else {
            imageBytes = latestPhoneClipboardImage;
            mimeType = latestPhoneClipboardImageMime;
        }
        if (imageBytes == null || imageBytes.length == 0) {
            writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                    "{\"ok\":false,\"error\":\"no_image\"}");
            return;
        }
        String contentType = (mimeType != null && !mimeType.isEmpty()) ? mimeType : "image/png";
        writeResponse(socket, 200, "OK", contentType, imageBytes);
    }

    private String buildLatestStateJson() {
        JSONObject payload = new JSONObject();
        try {
            if ("image".equals(latestPhoneKind) && latestPhoneImage != null) {
                payload.put("type", "image");
                payload.put("kind", "image");
                payload.put("text", "");
                payload.put("hasImage", true);
                payload.put("imageSize", latestPhoneClipboardImage != null
                        ? latestPhoneClipboardImage.length
                        : (int) latestPhoneImage.sizeBytes);
                payload.put("updatedAtMs", Math.max(0L, latestPhoneImageAtMs));
                putImageMetadata(payload, latestPhoneImage);
            } else if (latestPhoneClipboardImage != null && latestPhoneClipboardImage.length > 0) {
                payload.put("type", "image");
                payload.put("kind", "image");
                payload.put("text", "");
                payload.put("hasImage", true);
                payload.put("mimeType", latestPhoneClipboardImageMime == null ? "" : latestPhoneClipboardImageMime);
                payload.put("imageSize", latestPhoneClipboardImage.length);
                payload.put("imageUrl", "/image/latest?source=phone");
                payload.put("updatedAtMs", Math.max(0L, latestPhoneClipboardAtMs));
            } else {
                String text = latestPhoneClipboardText == null ? "" : latestPhoneClipboardText;
                payload.put("type", latestPhoneClipboardType);
                if (!text.isEmpty()) {
                    payload.put("kind", "text");
                }
                payload.put("text", text);
                payload.put("hasImage", false);
                payload.put("mimeType", "");
                payload.put("imageSize", 0);
                payload.put("updatedAtMs", Math.max(0L, latestPhoneClipboardAtMs));
            }
        } catch (Throwable ignored) {
            return "{\"type\":\"text\",\"text\":\"\",\"updatedAtMs\":0}";
        }
        return payload.toString();
    }

    private boolean requiresActiveClientSession(Request request) {
        if (request == null) {
            return false;
        }
        return "/status".equals(request.path)
                || "/events".equals(request.path)
                || "/state".equals(request.path)
                || "/image/latest".equals(request.path)
                || "/clipboard".equals(request.path)
                || "/clipboard-image".equals(request.path)
                || "/clear".equals(request.path)
                || "/clients".equals(request.path)
                || "/clients/kick".equals(request.path)
                || request.path.startsWith("/media/")
                || request.path.startsWith("/files/");
    }

    private String buildStatusJson(Request request, Socket socket, boolean authorized) {
        JSONObject payload = new JSONObject();
        synchronized (clientsLock) {
            try {
                payload.put("ok", true);
                payload.put("pairingRequired", securityConfig.pairingRequired);
                payload.put("pairingVerified", authorized);
                payload.put("codeLength", 4);
                payload.put("httpPort", getPort());
                payload.put("httpsPort", getHttpsPort());
                payload.put("clients",
                        authorized || !securityConfig.pairingRequired
                                ? buildClientsPayloadLocked().optJSONArray("clients")
                                : new JSONArray());
                String loopbackProof = loopbackProofForStatusRequest(request, socket);
                if (!loopbackProof.isEmpty()) {
                    payload.put(ClipboardSyncLoopbackAuth.PROOF_FIELD, loopbackProof);
                }
            } catch (Throwable ignored) {
                return "{\"ok\":false,\"pairingRequired\":true,\"pairingVerified\":false,\"codeLength\":4,\"clients\":[]}";
            }
        }
        return payload.toString();
    }

    private String loopbackProofForStatusRequest(Request request, Socket socket) {
        if (request == null || socket == null || socket.getInetAddress() == null
                || !socket.getInetAddress().isLoopbackAddress()) {
            return "";
        }
        return ClipboardSyncLoopbackAuth.proof(
                securityConfig.loopbackIngressToken,
                request.query(ClipboardSyncLoopbackAuth.CHALLENGE_QUERY));
    }

    private String buildAckJson(boolean ok, String messageId, String clientId, String status,
            long appliedAtMs, String error) {
        return buildImageAckJson(ok, messageId, clientId, status, appliedAtMs, error, null);
    }

    private String buildImageAckJson(boolean ok, String messageId, String clientId, String status,
            long appliedAtMs, String error, WebClipboardMediaStore.MediaEntry imageEntry) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("ok", ok);
            payload.put("status", status);
            if (messageId != null && !messageId.isBlank()) {
                payload.put("messageId", messageId);
            }
            if (clientId != null && !clientId.isBlank()) {
                payload.put("clientId", clientId);
            }
            if (appliedAtMs > 0L) {
                payload.put("appliedAtMs", appliedAtMs);
            }
            if (error != null && !error.isBlank()) {
                payload.put("error", error);
            }
            if (imageEntry != null) {
                payload.put("kind", "image");
                putImageMetadata(payload, imageEntry);
            }
        } catch (Throwable ignored) {
            return ok ? "{\"ok\":true,\"status\":\"applied\"}"
                    : "{\"ok\":false,\"status\":\"failed\"}";
        }
        return payload.toString();
    }

    private void broadcastAckEvent(String ackJson) {
        String frame = buildSseFrame("ack", ackJson);
        List<EventClient> clients = snapshotEventClients();
        List<EventClient> failedClients = writeFrameToClients(clients, frame, "ack");
        removeFailedEventClients(failedClients);
    }

    private String extractText(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JSONObject json = new JSONObject(body);
            return json.optString("text", "");
        } catch (Throwable ignored) {
            return decodeFormText(body);
        }
    }

    private static byte[] extractImageBytesFromPayload(String body, String dataField) {
        String base64 = dataField;
        if (base64 == null || base64.isEmpty()) {
            base64 = extractFieldStatic(body, "data");
        }
        if (base64 == null || base64.isEmpty()) {
            base64 = extractFieldStatic(body, "image");
        }
        if (base64 == null || base64.isEmpty()) {
            return null;
        }
        int comma = base64.indexOf(',');
        if (comma >= 0) {
            base64 = base64.substring(comma + 1);
        }
        base64 = base64.trim();
        if (base64.isEmpty()) {
            return null;
        }
        try {
            return java.util.Base64.getDecoder().decode(base64);
        } catch (Throwable ignored) {
            try {
                return android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
            } catch (Throwable ignoredAgain) {
                return null;
            }
        }
    }

    private static String extractMimeTypeFromDataUrl(String dataUrl, String fallback) {
        if (dataUrl != null && dataUrl.startsWith("data:") && dataUrl.contains(";")) {
            int semi = dataUrl.indexOf(';');
            if (semi > 5) {
                return dataUrl.substring(5, semi).trim();
            }
        }
        return fallback;
    }

    private static String extractFieldStatic(String body, String fieldName) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JSONObject json = new JSONObject(body);
            return json.optString(fieldName, "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String sha256Hex(byte[] bytes) {
        if (bytes == null) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte current : hash) {
                builder.append(Character.forDigit((current >> 4) & 0xF, 16));
                builder.append(Character.forDigit(current & 0xF, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException exception) {
            return Integer.toHexString(Arrays.hashCode(bytes));
        }
    }

    private String extractClientId(String body) {
        return extractField(body, "clientId");
    }

    private String requestClientId(Request request) {
        if (request == null) {
            return "";
        }
        String headerClientId = sanitizeClientId(request.header("x-client-id"));
        if (!headerClientId.isBlank()) {
            return headerClientId;
        }
        String queryClientId = sanitizeClientId(request.query("clientId"));
        if (!queryClientId.isBlank()) {
            return queryClientId;
        }
        return sanitizeClientId(extractClientId(request.body));
    }

    private String extractField(String body, String fieldName) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JSONObject json = new JSONObject(body);
            return json.optString(fieldName, "");
        } catch (Throwable ignored) {
            return decodeFormField(body, fieldName);
        }
    }

    private String decodeFormText(String body) {
        return decodeFormField(body, "text");
    }

    private String decodeFormField(String body, String fieldName) {
        String[] pairs = body.split("&");
        for (String pair : pairs) {
            int separator = pair.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            String key = pair.substring(0, separator);
            if (!fieldName.equals(key)) {
                continue;
            }
            return decodeUtf8(pair.substring(separator + 1));
        }
        return "";
    }

    private static String decodeUtf8(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String sanitizeClientId(String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < normalized.length() && builder.length() < 96; index++) {
            char current = normalized.charAt(index);
            if ((current >= 'a' && current <= 'z')
                    || (current >= 'A' && current <= 'Z')
                    || (current >= '0' && current <= '9')
                    || current == '-'
                    || current == '_'
                    || current == '.'
                    || current == ':') {
                builder.append(current);
            }
        }
        return builder.toString();
    }

    private String sanitizeMessageId(String value) {
        return sanitizeClientId(value);
    }

    private boolean isRevokedClientId(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            return false;
        }
        synchronized (clientsLock) {
            return revokedClientIds.contains(clientId);
        }
    }

    private String senderLabelFor(Socket socket) {
        if (socket == null || socket.getInetAddress() == null) {
            return "unknown";
        }
        String hostAddress = socket.getInetAddress().getHostAddress();
        return hostAddress == null || hostAddress.isBlank() ? "unknown" : hostAddress;
    }

    private String browserLabelFor(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "Browser";
        }
        String normalized = userAgent.toLowerCase(Locale.US);
        if (normalized.contains("edg/") || normalized.contains("edge/")) {
            return "Edge";
        }
        if (normalized.contains("firefox/")) {
            return "Firefox";
        }
        if (normalized.contains("opr/") || normalized.contains("opera/")) {
            return "Opera";
        }
        if (normalized.contains("samsungbrowser/")) {
            return "Samsung Internet";
        }
        if (normalized.contains("chrome/") || normalized.contains("crios/")) {
            return "Chrome";
        }
        if (normalized.contains("android") && normalized.contains("version/")
                && normalized.contains("safari/")) {
            return "Android Browser";
        }
        if (normalized.contains("safari/") && !normalized.contains("chrome/")) {
            return "Safari";
        }
        return "Browser";
    }

    private boolean isRootAssetRequest(String path) {
        return "/favicon.svg".equals(path) || "/icons.svg".equals(path);
    }

    private void writeAssetResponse(Socket socket, String assetPath, String contentType,
            byte[] fallbackBody) throws Exception {
        byte[] bytes = readAsset(assetPath);
        if (bytes == null) {
            if (fallbackBody == null) {
                writeResponse(socket, 404, "Not Found", "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"asset_not_found\"}");
                return;
            }
            bytes = fallbackBody;
        }
        writeResponse(socket, 200, "OK", contentType, bytes);
    }

    private byte[] readAsset(String assetPath) {
        try {
            return webAssets.read(assetPath);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void attachEventClient(Socket socket, String userAgent, String requestedClientId)
            throws Exception {
        synchronized (clientsLock) {
            String candidateId = sanitizeClientId(requestedClientId);
            boolean replacingExisting = !candidateId.isBlank()
                    && eventClients.stream().anyMatch(c -> candidateId.equals(c.id));
            if (!replacingExisting && eventClients.size() >= MAX_SSE_CLIENTS) {
                writeResponse(socket, 503, "Service Unavailable",
                        "application/json; charset=utf-8",
                        "{\"ok\":false,\"error\":\"too_many_clients\"}");
                return;
            }
        }
        socket.setSoTimeout(0);
        socket.setKeepAlive(true);
        socket.setTcpNoDelay(true);
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                socket.getOutputStream(), StandardCharsets.UTF_8));
        writer.write("HTTP/1.1 200 OK\r\n");
        writer.write("Content-Type: text/event-stream; charset=utf-8\r\n");
        writer.write("Cache-Control: no-cache, no-transform\r\n");
        writer.write("X-Accel-Buffering: no\r\n");
        writer.write("Connection: keep-alive\r\n");
        writer.write("\r\n");
        writer.flush();
        String clientId;
        synchronized (clientsLock) {
            clientId = sanitizeClientId(requestedClientId);
            if (clientId.isBlank()) {
                clientId = "web-" + nextEventClientId++;
            }
        }
        EventClient client = new EventClient(
                clientId,
                senderLabelFor(socket),
                browserLabelFor(userAgent),
                userAgent == null ? "" : userAgent,
                System.currentTimeMillis(),
                socket,
                writer);
        if (!writeClientFrame(client, ": connected\r\nretry: 1500\r\n\r\n", "connected")) {
            client.close();
            return;
        }
        if (!writeClientFrame(client,
                buildSseFrame("meta", buildPortalMetaJson(client).toString()),
                "meta")) {
            client.close();
            return;
        }
        List<EventClient> replacedClients;
        int clientCount;
        synchronized (clientsLock) {
            replacedClients = removeEventClientsByIdLocked(client.id);
            eventClients.add(client);
            clientCount = eventClients.size();
            ensureClientHeartbeatThreadLocked();
            logInfo(LOG_PREFIX + " portal event client attached"
                    + " instance=" + portalInstanceId
                    + ", clientId=" + client.id
                    + ", clients=" + clientCount);
        }
        for (EventClient replacedClient : replacedClients) {
            replacedClient.close();
        }
        broadcastClientsEvent();
    }

    private void ensureClientHeartbeatThreadLocked() {
        Thread existingHeartbeatThread = clientHeartbeatThread;
        if (existingHeartbeatThread != null && existingHeartbeatThread.isAlive()) {
            return;
        }
        clientHeartbeatThread = startClientHeartbeatThread();
    }

    private void stopClientHeartbeatThreadIfIdle() {
        Thread threadToInterrupt = null;
        synchronized (clientsLock) {
            if (!eventClients.isEmpty() || fileStreamHandler.hasActiveStreams()
                    || fileOfferRegistry.size() > 0 || fileUploadHandler.hasActiveUploads()
                    || incomingOfferRegistry.size() > 0) {
                return;
            }
            Thread existingHeartbeatThread = clientHeartbeatThread;
            if (existingHeartbeatThread == null) {
                return;
            }
            clientHeartbeatThread = null;
            if (existingHeartbeatThread != Thread.currentThread()) {
                threadToInterrupt = existingHeartbeatThread;
            }
        }
        if (threadToInterrupt != null) {
            threadToInterrupt.interrupt();
        }
    }

    private void clearHeartbeatThreadIfCurrent(Thread currentThread) {
        synchronized (clientsLock) {
            if (clientHeartbeatThread == currentThread) {
                clientHeartbeatThread = null;
            }
        }
    }

    private List<EventClient> removeEventClientsByIdLocked(String clientId) {
        List<EventClient> removedClients = new ArrayList<>();
        if (clientId == null || clientId.isBlank()) {
            return removedClients;
        }
        Iterator<EventClient> iterator = eventClients.iterator();
        while (iterator.hasNext()) {
            EventClient existingClient = iterator.next();
            if (!clientId.equals(existingClient.id)) {
                continue;
            }
            iterator.remove();
            removedClients.add(existingClient);
        }
        return removedClients;
    }

    private JSONObject buildPortalMetaJson(EventClient client) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("portalInstanceId", portalInstanceId);
            payload.put("clientId", client.id);
            payload.put("connectedAtMs", client.connectedAtMs);
            int httpPort = getPort();
            if (httpPort > 0) {
                payload.put("httpPort", httpPort);
            }
            int httpsPort = getHttpsPort();
            if (httpsPort > 0) {
                payload.put("httpsPort", httpsPort);
            }
        } catch (Throwable ignored) {
            // Keep the partial payload when metadata fields fail.
        }
        return payload;
    }

    private boolean writeClientFrame(EventClient client, String frame, String frameType) {
        if (client.write(frame)) {
            return true;
        }
        logInfo(LOG_PREFIX + " portal client write failed"
                + " instance=" + portalInstanceId
                + ", clientId=" + client.id
                + ", frameType=" + frameType
                + ", error=" + client.lastWriteErrorClass());
        return false;
    }

    private int eventClientCount() {
        synchronized (clientsLock) {
            return eventClients.size();
        }
    }

    private void writeResponse(Socket socket, int status, String reason, String contentType,
            String body) throws Exception {
        writeResponse(socket, status, reason, contentType, body, null);
    }

    private void writeResponse(Socket socket, int status, String reason, String contentType,
            String body, Map<String, String> extraHeaders) throws Exception {
        writeResponse(socket, status, reason, contentType, body.getBytes(StandardCharsets.UTF_8),
                extraHeaders);
    }

    private void writeResponse(Socket socket, int status, String reason, String contentType,
            byte[] bytes) throws Exception {
        writeResponse(socket, status, reason, contentType, bytes, null);
    }

    private void writeResponse(Socket socket, int status, String reason, String contentType,
            byte[] bytes, Map<String, String> extraHeaders) throws Exception {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                socket.getOutputStream(), StandardCharsets.UTF_8));
        writer.write("HTTP/1.1 " + status + " " + reason + "\r\n");
        writer.write("Content-Type: " + contentType + "\r\n");
        writer.write("Content-Length: " + bytes.length + "\r\n");
        writer.write("X-Content-Type-Options: nosniff\r\n");
        writer.write("Cache-Control: no-store\r\n");
        writer.write("Pragma: no-cache\r\n");
        writer.write("Expires: 0\r\n");
        boolean keepAlive = Boolean.TRUE.equals(currentKeepAlive.get());
        writer.write("Connection: " + (keepAlive ? "keep-alive" : "close") + "\r\n");
        if (extraHeaders != null) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                writer.write(entry.getKey() + ": " + entry.getValue() + "\r\n");
            }
        }
        writer.write("\r\n");
        writer.flush();
        socket.getOutputStream().write(bytes);
        socket.getOutputStream().flush();
        if (!keepAlive) {
            closeQuietly(socket);
        }
    }

    private static byte[] readAllBytes(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) >= 0) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static String contentTypeForPath(String path) {
        String normalized = path == null ? "" : path.toLowerCase(Locale.US);
        if (normalized.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (normalized.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        if (normalized.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (normalized.endsWith(".svg")) {
            return "image/svg+xml; charset=utf-8";
        }
        if (normalized.endsWith(".woff2")) {
            return "font/woff2";
        }
        if (normalized.endsWith(".png")) {
            return "image/png";
        }
        if (normalized.endsWith(".jpg") || normalized.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return "application/octet-stream";
    }

    private static long parseContentLengthLong(String value) {
        if (value == null) {
            return 0L;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return 0L;
        }
        for (int index = 0; index < trimmed.length(); index++) {
            char current = trimmed.charAt(index);
            if (current < '0' || current > '9') {
                return 0L;
            }
        }
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException overflow) {
            return Long.MAX_VALUE;
        }
    }

    private static int parsePositiveInt(String value) {
        try {
            return Math.max(0, Integer.parseInt(value.trim()));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static boolean hasClipboardText(String text) {
        return text != null && !text.isEmpty();
    }

    private static void sleepQuietly(long durationMs) {
        try {
            Thread.sleep(durationMs);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Throwable ignored) {
            // Best effort.
        }
    }

    private static void logInfo(String message) {
        try {
            Log.i(TAG, message);
        } catch (Throwable ignored) {
            // android.util.Log is unavailable in local JVM unit tests.
        }
    }

    private static final class Request {
        String method;
        String path;
        String httpVersion;
        String body;
        byte[] rawBody;
        Map<String, String> headers;
        Map<String, String> query;
        boolean bodyTooLarge;
        boolean headersTooLarge;
        long contentLength;
        boolean bodyIncomplete;

        String header(String name) {
            if (headers == null || name == null) {
                return "";
            }
            String value = headers.get(name.toLowerCase(Locale.US));
            return value == null ? "" : value;
        }

        String query(String name) {
            if (query == null || name == null) {
                return "";
            }
            String value = query.get(name);
            return value == null ? "" : value;
        }
    }

    private static final class ClientsEventSnapshot {
        final String frame;
        final List<EventClient> clients;

        ClientsEventSnapshot(String frame, List<EventClient> clients) {
            this.frame = frame;
            this.clients = clients;
        }
    }

    private static final class EventClient {
        private final String id;
        private final String address;
        private final String browser;
        private final String agent;
        private final long connectedAtMs;
        private final Socket socket;
        private final BufferedWriter writer;
        private final Object writeLock = new Object();
        private volatile String lastWriteErrorClass = "";

        EventClient(String id, String address, String browser, String agent, long connectedAtMs,
                Socket socket, BufferedWriter writer) {
            this.id = id;
            this.address = address;
            this.browser = browser;
            this.agent = agent;
            this.connectedAtMs = connectedAtMs;
            this.socket = socket;
            this.writer = writer;
        }

        boolean write(String frame) {
            synchronized (writeLock) {
                try {
                    writer.write(frame);
                    writer.flush();
                    lastWriteErrorClass = "";
                    return true;
                } catch (Throwable throwable) {
                    lastWriteErrorClass = throwable.getClass().getSimpleName();
                    return false;
                }
            }
        }

        String lastWriteErrorClass() {
            return lastWriteErrorClass.isBlank() ? "unknown" : lastWriteErrorClass;
        }

        void close() {
            synchronized (writeLock) {
                closeQuietly(writer);
                closeQuietly(socket);
            }
        }
    }

    private static final String INDEX_HTML = """
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Gboard Clipboard Glass</title>
  <style>
    :root {
      color-scheme: light;
      --ink: rgba(19, 31, 45, .92);
      --muted: rgba(31, 49, 68, .68);
      --line: rgba(255, 255, 255, .46);
      --glass: rgba(238, 250, 255, .48);
      --glass-strong: rgba(255, 255, 255, .66);
      --blue: #147eea;
      --blue-soft: rgba(20, 126, 234, .15);
      --red: #e23d60;
      --green: #29a676;
      font-family: ui-rounded, "SF Pro Rounded", "SF Pro Display", "Avenir Next",
        "Noto Sans TC", "Microsoft JhengHei", sans-serif;
    }

    * { box-sizing: border-box; }
    body {
      min-height: 100dvh;
      margin: 0;
      display: grid;
      place-items: center;
      color: var(--ink);
      background:
        radial-gradient(circle at 24% 20%, rgba(181, 243, 255, .92), transparent 34%),
        radial-gradient(circle at 70% 76%, rgba(105, 139, 255, .58), transparent 34%),
        linear-gradient(135deg, #edf8ff 0%, #84cff8 46%, #789dea 100%);
      overflow-x: hidden;
    }

    body::before {
      content: "";
      position: fixed;
      inset: -20%;
      background:
        radial-gradient(circle at 10% 80%, rgba(162, 250, 214, .44), transparent 26%),
        radial-gradient(circle at 92% 22%, rgba(255, 255, 255, .56), transparent 20%);
      filter: blur(18px);
      animation: drift 12s ease-in-out infinite alternate;
    }

    main {
      position: relative;
      width: min(960px, calc(100vw - 28px));
      min-height: min(760px, calc(100dvh - 28px));
      padding: 28px;
      border: 1px solid rgba(255, 255, 255, .48);
      border-radius: 42px;
      background: linear-gradient(145deg, rgba(177, 227, 250, .72), rgba(126, 169, 231, .64));
      box-shadow: 0 30px 80px rgba(29, 60, 107, .34), inset 0 1px 0 rgba(255, 255, 255, .58);
      backdrop-filter: blur(30px) saturate(1.28);
      -webkit-backdrop-filter: blur(30px) saturate(1.28);
      overflow: hidden;
    }

    .topbar, .grid, .dock { position: relative; z-index: 1; }
    .topbar {
      display: flex;
      justify-content: space-between;
      gap: 18px;
      align-items: center;
      margin-bottom: 24px;
    }
    .eyebrow {
      margin: 0 0 6px;
      color: var(--muted);
      font-size: 13px;
      font-weight: 800;
      letter-spacing: .18em;
      text-transform: uppercase;
    }
    h1 {
      margin: 0;
      font-size: clamp(30px, 5vw, 52px);
      line-height: .95;
      letter-spacing: -.06em;
    }
    .status {
      display: flex;
      align-items: center;
      gap: 10px;
      min-height: 44px;
      padding: 10px 14px;
      border-radius: 999px;
      background: rgba(255, 255, 255, .42);
      border: 1px solid var(--line);
      font-weight: 800;
      box-shadow: inset 0 1px 0 rgba(255,255,255,.42);
    }
    .dot {
      width: 10px;
      height: 10px;
      border-radius: 999px;
      background: var(--red);
      box-shadow: 0 0 0 6px rgba(226, 61, 96, .13);
    }
    .dot.online {
      background: var(--green);
      box-shadow: 0 0 0 6px rgba(41, 166, 118, .14);
    }

    .grid {
      display: grid;
      grid-template-columns: 1.05fr .95fr;
      gap: 22px;
    }
    .card {
      min-height: 210px;
      padding: 24px;
      border-radius: 30px;
      background: linear-gradient(180deg, var(--glass-strong), var(--glass));
      border: 1px solid var(--line);
      box-shadow: 0 18px 44px rgba(72, 121, 170, .16), inset 0 1px 0 rgba(255,255,255,.66);
      backdrop-filter: blur(22px) saturate(1.2);
      -webkit-backdrop-filter: blur(22px) saturate(1.2);
      animation: rise .52s ease-out both;
    }
    .card:nth-child(2) { animation-delay: .06s; }
    .card:nth-child(3) { animation-delay: .12s; }
    .card:nth-child(4) { animation-delay: .18s; }
    .card.large { grid-row: span 2; }
    .card-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 12px;
      margin-bottom: 16px;
    }
    .title {
      font-size: 22px;
      font-weight: 900;
      letter-spacing: -.03em;
    }
    .metric {
      color: var(--blue);
      font-size: 18px;
      font-weight: 900;
    }
    textarea, .clip-view {
      width: 100%;
      min-height: 214px;
      padding: 16px;
      resize: vertical;
      border: 1px solid rgba(255, 255, 255, .58);
      border-radius: 22px;
      outline: none;
      color: var(--ink);
      background: rgba(255, 255, 255, .38);
      box-shadow: inset 0 1px 18px rgba(86, 145, 191, .14);
      font: 600 16px/1.55 ui-rounded, "SF Pro Rounded", "Noto Sans TC", sans-serif;
    }
    textarea:focus {
      border-color: rgba(20, 126, 234, .55);
      box-shadow: 0 0 0 5px var(--blue-soft), inset 0 1px 18px rgba(86, 145, 191, .14);
    }
    .clip-view {
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
    .image-preview-container {
      display: none;
      width: 100%;
      min-height: 214px;
      max-height: 380px;
      padding: 12px;
      border: 1px solid rgba(255, 255, 255, .58);
      border-radius: 22px;
      background: rgba(255, 255, 255, .38);
      box-shadow: inset 0 1px 18px rgba(86, 145, 191, .14);
      align-items: center;
      justify-content: center;
      overflow: hidden;
      text-align: center;
    }
    .image-preview-container img {
      max-width: 100%;
      max-height: 320px;
      border-radius: 14px;
      object-fit: contain;
      box-shadow: 0 8px 24px rgba(0, 0, 0, .12);
    }
    .drop-zone {
      margin-top: 10px;
      padding: 12px;
      border: 2px dashed rgba(20, 126, 234, .4);
      border-radius: 16px;
      text-align: center;
      font-size: 13px;
      font-weight: 700;
      color: var(--muted);
      background: rgba(255, 255, 255, .25);
      transition: background .2s ease, border-color .2s ease;
      cursor: pointer;
    }
    .drop-zone.dragover {
      background: rgba(20, 126, 234, .12);
      border-color: var(--blue);
      color: var(--blue);
    }
    .hint {
      margin: 12px 0 0;
      color: var(--muted);
      font-size: 14px;
      line-height: 1.45;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
      margin-top: 14px;
    }
    button {
      min-height: 44px;
      padding: 0 16px;
      border: 0;
      border-radius: 16px;
      color: white;
      background: linear-gradient(180deg, #299bff, #0976dc);
      box-shadow: 0 10px 20px rgba(12, 109, 210, .24), inset 0 1px 0 rgba(255,255,255,.38);
      font-weight: 900;
      cursor: pointer;
      transition: transform .18s ease, filter .18s ease;
    }
    button.secondary {
      color: var(--ink);
      background: rgba(255,255,255,.55);
    }
    button:active { transform: scale(.97); }
    .dock {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 14px;
      margin: 28px -28px -28px;
      padding: 20px 32px;
      color: rgba(255,255,255,.95);
      background: rgba(53, 82, 122, .36);
      border-top: 1px solid rgba(255,255,255,.28);
      font-size: 18px;
      font-weight: 900;
      text-shadow: 0 1px 10px rgba(20, 45, 75, .32);
    }
    .dock small { font-size: 13px; opacity: .78; }

    @keyframes rise {
      from { opacity: 0; transform: translateY(14px) scale(.985); }
      to { opacity: 1; transform: none; }
    }
    @keyframes drift {
      from { transform: translate3d(-2%, -1%, 0) rotate(-2deg); }
      to { transform: translate3d(2%, 1%, 0) rotate(2deg); }
    }
    @media (max-width: 760px) {
      main { padding: 18px; border-radius: 30px; }
      .topbar { align-items: flex-start; flex-direction: column; }
      .grid { grid-template-columns: 1fr; }
      .card.large { grid-row: auto; }
      .dock { margin: 18px -18px -18px; padding: 18px; flex-direction: column; align-items: flex-start; }
    }
    @media (prefers-reduced-motion: reduce) {
      *, body::before { animation: none !important; transition: none !important; }
    }
  </style>
</head>
<body>
  <main>
    <section class="topbar">
      <div>
        <p class="eyebrow">Zero install clipboard</p>
        <h1>Gboard Clipboard Glass</h1>
      </div>
      <div class="status" aria-live="polite"><span id="dot" class="dot"></span><span id="status">Connecting</span></div>
    </section>

    <section class="grid">
      <article class="card large">
        <div class="card-header">
          <div class="title">Desktop → Phone</div>
          <div class="metric" id="desktopCount">0 chars</div>
        </div>
        <textarea id="desktopText" placeholder="Paste text or screenshot (Ctrl+V) from Windows / macOS / Linux to sync to phone."></textarea>
        <div class="drop-zone" id="dropZone">Drop image / screenshot file here or paste directly (Ctrl+V)</div>
        <div class="actions">
          <button id="sendButton">Send text to phone</button>
          <button class="secondary" id="pasteButton">Paste from browser</button>
          <input type="file" id="fileInput" accept="image/*" style="display:none">
          <button class="secondary" id="uploadImageButton">Send image file</button>
        </div>
        <p class="hint">Supports text, screenshots, and image files up to 10MB.</p>
      </article>

      <article class="card">
        <div class="card-header">
          <div class="title">Phone → Web</div>
          <div class="metric" id="phoneCount">0 chars</div>
        </div>
        <div id="phoneText" class="clip-view">Waiting for phone clipboard / screenshot...</div>
        <div id="imagePreviewContainer" class="image-preview-container">
          <img id="phoneImage" alt="Phone Screenshot / Image">
        </div>
        <div class="actions">
          <button id="copyButton">Copy on desktop</button>
          <button class="secondary" id="downloadImageButton" style="display:none">Save image</button>
        </div>
      </article>

      <article class="card">
        <div class="card-header">
          <div class="title">Live Link</div>
          <div class="metric">LAN</div>
        </div>
        <p class="hint">Keep this tab open. Phone copies & screenshots sync instantly via Server-Sent Events.</p>
        <p class="hint" id="lastUpdated">No clipboard received yet.</p>
      </article>
    </section>

    <section class="dock">
      <span>Zero-install real-time clipboard sync for text and screenshots</span>
      <small id="endpoint"></small>
    </section>
  </main>
  <script>
    const desktopText = document.getElementById("desktopText");
    const phoneText = document.getElementById("phoneText");
    const phoneImage = document.getElementById("phoneImage");
    const imagePreviewContainer = document.getElementById("imagePreviewContainer");
    const desktopCount = document.getElementById("desktopCount");
    const phoneCount = document.getElementById("phoneCount");
    const statusText = document.getElementById("status");
    const dot = document.getElementById("dot");
    const lastUpdated = document.getElementById("lastUpdated");
    const endpoint = document.getElementById("endpoint");
    const copyButton = document.getElementById("copyButton");
    const downloadImageButton = document.getElementById("downloadImageButton");
    const dropZone = document.getElementById("dropZone");
    const fileInput = document.getElementById("fileInput");

    let lastPhonePayload = null;
    let lastPhoneUpdatedAtMs = 0;

    endpoint.textContent = location.host;

    function setOnline(online, label) {
      statusText.textContent = label;
      dot.classList.toggle("online", online);
    }

    function formatBytes(bytes) {
      if (bytes < 1024) return bytes + " B";
      if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + " KB";
      return (bytes / (1024 * 1024)).toFixed(1) + " MB";
    }

    function applyPhoneClipboard(payload) {
      if (!payload) return;
      const nextUpdatedAtMs = Number(payload.updatedAtMs || 0);
      if (nextUpdatedAtMs > 0 && nextUpdatedAtMs < lastPhoneUpdatedAtMs) {
        return;
      }
      lastPhonePayload = payload;
      lastPhoneUpdatedAtMs = nextUpdatedAtMs;

      if (payload.type === "image" || payload.hasImage) {
        phoneText.style.display = "none";
        imagePreviewContainer.style.display = "flex";
        phoneImage.src = payload.data || (payload.imageUrl ? payload.imageUrl + "&t=" + Date.now() : "/image/latest?source=phone&t=" + Date.now());
        phoneCount.textContent = formatBytes(payload.imageSize || 0);
        downloadImageButton.style.display = "inline-block";
        copyButton.textContent = "Copy image";
        setOnline(true, "Phone image copied");
      } else {
        imagePreviewContainer.style.display = "none";
        phoneText.style.display = "block";
        const text = payload.text || "";
        phoneText.textContent = text || "Empty clipboard";
        phoneCount.textContent = text.length + " chars";
        downloadImageButton.style.display = "none";
        copyButton.textContent = "Copy on desktop";
        if (text) setOnline(true, "Phone text copied");
      }

      lastUpdated.textContent = nextUpdatedAtMs > 0
        ? "Updated " + new Date(nextUpdatedAtMs).toLocaleTimeString()
        : "Updated " + new Date().toLocaleTimeString();
    }

    async function pollLatestClipboard() {
      try {
        const response = await fetch("/state", { cache: "no-store" });
        if (!response.ok) return;
        const payload = await response.json();
        applyPhoneClipboard(payload);
      } catch {
        // Fallback
      }
    }

    async function sendTextToPhone() {
      const text = desktopText.value;
      if (text.length === 0) return;
      const response = await fetch("/clipboard", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ type: "text", text: text })
      });
      if (!response.ok) throw new Error("send failed");
      desktopCount.textContent = text.length + " chars";
      setOnline(true, "Text sent");
    }

    async function sendImageToPhone(fileOrBlob) {
      if (!fileOrBlob) return;
      setOnline(true, "Sending image...");
      const reader = new FileReader();
      reader.onload = async () => {
        const dataUrl = reader.result;
        try {
          const response = await fetch("/clipboard", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              type: "image",
              mimeType: fileOrBlob.type || "image/png",
              data: dataUrl
            })
          });
          if (!response.ok) throw new Error("send image failed");
          desktopCount.textContent = formatBytes(fileOrBlob.size);
          setOnline(true, "Image sent");
        } catch (e) {
          setOnline(false, "Image send failed");
        }
      };
      reader.readAsDataURL(fileOrBlob);
    }

    document.getElementById("sendButton").addEventListener("click", () => {
      sendTextToPhone().catch(() => setOnline(false, "Send failed"));
    });

    document.getElementById("uploadImageButton").addEventListener("click", () => {
      fileInput.click();
    });

    fileInput.addEventListener("change", () => {
      if (fileInput.files && fileInput.files[0]) {
        sendImageToPhone(fileInput.files[0]);
      }
    });

    // Paste handling on textarea and whole document
    desktopText.addEventListener("paste", (event) => {
      const items = (event.clipboardData || event.originalEvent.clipboardData).items;
      for (let index = 0; index < items.length; index++) {
        const item = items[index];
        if (item.kind === 'file' && item.type.startsWith('image/')) {
          const blob = item.getAsFile();
          event.preventDefault();
          sendImageToPhone(blob);
          return;
        }
      }
      setTimeout(() => sendTextToPhone().catch(() => setOnline(false, "Send failed")), 20);
    });

    // Drag and drop support
    dropZone.addEventListener("click", () => fileInput.click());
    ["dragenter", "dragover"].forEach(eventName => {
      dropZone.addEventListener(eventName, (e) => {
        e.preventDefault();
        e.stopPropagation();
        dropZone.classList.add("dragover");
      });
    });
    ["dragleave", "drop"].forEach(eventName => {
      dropZone.addEventListener(eventName, (e) => {
        e.preventDefault();
        e.stopPropagation();
        dropZone.classList.remove("dragover");
      });
    });
    dropZone.addEventListener("drop", (e) => {
      const files = e.dataTransfer.files;
      if (files && files.length > 0 && files[0].type.startsWith("image/")) {
        sendImageToPhone(files[0]);
      }
    });

    document.getElementById("pasteButton").addEventListener("click", async () => {
      try {
        if (navigator.clipboard && navigator.clipboard.read) {
          const items = await navigator.clipboard.read();
          for (const item of items) {
            const imageType = item.types.find(type => type.startsWith("image/"));
            if (imageType) {
              const blob = await item.getType(imageType);
              await sendImageToPhone(blob);
              return;
            }
          }
        }
        desktopText.value = await navigator.clipboard.readText();
        await sendTextToPhone();
      } catch {
        desktopText.focus();
        setOnline(false, "Use Ctrl+V");
      }
    });

    copyButton.addEventListener("click", async () => {
      if (!lastPhonePayload) return;
      if (lastPhonePayload.type === "image" || lastPhonePayload.hasImage) {
        try {
          const imgUrl = lastPhonePayload.data || (lastPhonePayload.imageUrl ? lastPhonePayload.imageUrl : "/image/latest?source=phone");
          const res = await fetch(imgUrl);
          const blob = await res.blob();
          const pngBlob = blob.type === "image/png" ? blob : new Blob([blob], { type: "image/png" });
          await navigator.clipboard.write([
            new ClipboardItem({ [pngBlob.type]: pngBlob })
          ]);
          setOnline(true, "Image copied");
        } catch {
          window.open(lastPhonePayload.imageUrl || "/image/latest?source=phone", "_blank");
          setOnline(false, "Opened in new tab");
        }
      } else {
        const text = lastPhonePayload.text || "";
        if (!text) return;
        try {
          await navigator.clipboard.writeText(text);
          setOnline(true, "Text copied");
        } catch {
          const range = document.createRange();
          range.selectNodeContents(phoneText);
          const selection = getSelection();
          selection.removeAllRanges();
          selection.addRange(range);
          setOnline(false, "Press Ctrl+C");
        }
      }
    });

    downloadImageButton.addEventListener("click", () => {
      const url = phoneImage.src || "/image/latest?source=phone";
      const a = document.createElement("a");
      a.href = url;
      a.download = "screenshot-" + Date.now() + ".png";
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
    });

    const events = new EventSource("/events");
    events.onopen = () => setOnline(true, "Connected");
    events.onerror = () => {
      setOnline(false, "Reconnecting");
      void pollLatestClipboard();
    };
    events.addEventListener("clipboard", event => {
      try {
        const payload = JSON.parse(event.data);
        applyPhoneClipboard(payload);
      } catch (e) {
        // Ignore
      }
    });
    void pollLatestClipboard();
    setInterval(() => { void pollLatestClipboard(); }, 2000);
  </script>
</body>
</html>
""";
}


