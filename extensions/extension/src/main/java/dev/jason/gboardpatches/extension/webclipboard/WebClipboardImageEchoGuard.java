package dev.jason.gboardpatches.extension.webclipboard;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

final class WebClipboardImageEchoGuard {
    private static final String TAG = "GboardWebClipboard";
    private static final String LOG_PREFIX = "[gboard-clipboard-sync]";
    private static final int GRID_DIM = 16;
    private static final int GRID_BYTES = GRID_DIM * GRID_DIM * 3;
    private static final int MAX_SAMPLE_DIM = 256;
    private static final int MAX_RECENT_REMOTE = 32;
    private static final int MAX_SELF_URIS = 64;
    private static final long LOOP_WINDOW_MS = 60_000L;
    private static final int MAX_PUBLISHES_PER_WINDOW = 3;

    private static final WebClipboardImageEchoGuard INSTANCE = new WebClipboardImageEchoGuard();

    private final Deque<ImageFingerprint> recentRemote = new ArrayDeque<>();
    private final Set<String> selfWrittenUris = new LinkedHashSet<>();
    private final Deque<PublishRecord> publishHistory = new ArrayDeque<>();
    private ImageFingerprint lastPublishedPhone;

    WebClipboardImageEchoGuard() {
    }

    static WebClipboardImageEchoGuard getInstance() {
        return INSTANCE;
    }

    static final class ImageFingerprint {
        final String sha256;
        final int width;
        final int height;
        final int[] rgbGrid;

        ImageFingerprint(String sha256, int width, int height, int[] rgbGrid) {
            this.sha256 = sha256 == null ? "" : sha256;
            this.width = width;
            this.height = height;
            this.rgbGrid = rgbGrid;
        }

        boolean isValid() {
            return !sha256.isEmpty() || rgbGrid != null;
        }

        boolean matches(ImageFingerprint other) {
            if (other == null) {
                return false;
            }
            if (!sha256.isEmpty() && sha256.equals(other.sha256)) {
                return true;
            }
            if (rgbGrid == null || other.rgbGrid == null
                    || rgbGrid.length != GRID_BYTES || other.rgbGrid.length != GRID_BYTES
                    || width <= 0 || height <= 0 || other.width <= 0 || other.height <= 0) {
                return false;
            }
            long lhs = (long) width * (long) other.height;
            long rhs = (long) other.width * (long) height;
            long maxArea = Math.max(lhs, rhs);
            if (Math.abs(lhs - rhs) * 50L > maxArea) {
                return false;
            }
            long sumDiff = 0L;
            int maxDiff = 0;
            long sumYDiff = 0L;
            int maxYDiff = 0;
            for (int cell = 0; cell < GRID_DIM * GRID_DIM; cell++) {
                int r1 = rgbGrid[cell * 3];
                int g1 = rgbGrid[cell * 3 + 1];
                int b1 = rgbGrid[cell * 3 + 2];
                int r2 = other.rgbGrid[cell * 3];
                int g2 = other.rgbGrid[cell * 3 + 1];
                int b2 = other.rgbGrid[cell * 3 + 2];
                int dr = Math.abs(r1 - r2);
                int dg = Math.abs(g1 - g2);
                int db = Math.abs(b1 - b2);
                sumDiff += dr + dg + db;
                int cellMax = Math.max(dr, Math.max(dg, db));
                if (cellMax > maxDiff) {
                    maxDiff = cellMax;
                }
                int y1 = (77 * r1 + 150 * g1 + 29 * b1) >> 8;
                int y2 = (77 * r2 + 150 * g2 + 29 * b2) >> 8;
                int dy = Math.abs(y1 - y2);
                sumYDiff += dy;
                if (dy > maxYDiff) {
                    maxYDiff = dy;
                }
            }
            return (sumYDiff <= GRID_DIM * GRID_DIM * 3L) && (maxYDiff <= 16)
                    && (sumDiff <= GRID_BYTES * 5L) && (maxDiff <= 36);
        }
    }

    private static final class PublishRecord {
        final ImageFingerprint fp;
        final long timestampMs;

        PublishRecord(ImageFingerprint fp, long timestampMs) {
            this.fp = fp;
            this.timestampMs = timestampMs;
        }
    }

    static ImageFingerprint computeFingerprint(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            return new ImageFingerprint("", 0, 0, null);
        }
        String sha256 = WebClipboardMediaStore.sha256Hex(imageBytes);
        ImageFingerprint decoded = decodeViaImageIoIfAvailable(imageBytes, sha256);
        if (decoded != null) {
            return decoded;
        }
        decoded = decodeViaAndroidBitmapFactory(imageBytes, sha256);
        if (decoded != null) {
            return decoded;
        }
        return new ImageFingerprint(sha256, 0, 0, null);
    }

    private static ImageFingerprint decodeViaImageIoIfAvailable(byte[] imageBytes, String sha256) {
        try {
            Class<?> imageIoClass = Class.forName("javax.imageio.ImageIO");
            Method readMethod = imageIoClass.getMethod("read", java.io.InputStream.class);
            Object bufferedImage = readMethod.invoke(null, new ByteArrayInputStream(imageBytes));
            if (bufferedImage == null) {
                return null;
            }
            Class<?> bufferedImageClass = bufferedImage.getClass();
            int width = (Integer) bufferedImageClass.getMethod("getWidth").invoke(bufferedImage);
            int height = (Integer) bufferedImageClass.getMethod("getHeight").invoke(bufferedImage);
            if (width <= 0 || height <= 0) {
                return null;
            }
            Method getRgb = bufferedImageClass.getMethod("getRGB", int.class, int.class);

            int stepX = Math.max(1, width / MAX_SAMPLE_DIM);
            int stepY = Math.max(1, height / MAX_SAMPLE_DIM);
            long[] sumR = new long[GRID_DIM * GRID_DIM];
            long[] sumG = new long[GRID_DIM * GRID_DIM];
            long[] sumB = new long[GRID_DIM * GRID_DIM];
            long[] counts = new long[GRID_DIM * GRID_DIM];

            for (int y = 0; y < height; y += stepY) {
                int gy = Math.min(GRID_DIM - 1, (y * GRID_DIM) / height);
                for (int x = 0; x < width; x += stepX) {
                    int gx = Math.min(GRID_DIM - 1, (x * GRID_DIM) / width);
                    int cell = gy * GRID_DIM + gx;
                    int argb = (Integer) getRgb.invoke(bufferedImage, x, y);
                    int a = (argb >>> 24) & 0xFF;
                    int r = (argb >>> 16) & 0xFF;
                    int g = (argb >>> 8) & 0xFF;
                    int b = argb & 0xFF;
                    int invA = 255 - a;
                    sumR[cell] += (r * a + 255 * invA + 127) / 255;
                    sumG[cell] += (g * a + 255 * invA + 127) / 255;
                    sumB[cell] += (b * a + 255 * invA + 127) / 255;
                    counts[cell]++;
                }
            }

            return buildGridFingerprint(sha256, width, height, sumR, sumG, sumB, counts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ImageFingerprint decodeViaAndroidBitmapFactory(byte[] imageBytes, String sha256) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length, bounds);
            int origW = bounds.outWidth;
            int origH = bounds.outHeight;
            if (origW <= 0 || origH <= 0) {
                return null;
            }
            int sampleSize = 1;
            int maxDim = Math.max(origW, origH);
            while (maxDim / sampleSize > MAX_SAMPLE_DIM * 2) {
                sampleSize *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length, opts);
            if (bitmap == null) {
                return null;
            }
            try {
                int sw = bitmap.getWidth();
                int sh = bitmap.getHeight();
                if (sw <= 0 || sh <= 0) {
                    return null;
                }
                int[] pixels = new int[sw * sh];
                bitmap.getPixels(pixels, 0, sw, 0, 0, sw, sh);

                long[] sumR = new long[GRID_DIM * GRID_DIM];
                long[] sumG = new long[GRID_DIM * GRID_DIM];
                long[] sumB = new long[GRID_DIM * GRID_DIM];
                long[] counts = new long[GRID_DIM * GRID_DIM];

                for (int y = 0; y < sh; y++) {
                    int gy = Math.min(GRID_DIM - 1, (y * GRID_DIM) / sh);
                    int rowOffset = y * sw;
                    for (int x = 0; x < sw; x++) {
                        int gx = Math.min(GRID_DIM - 1, (x * GRID_DIM) / sw);
                        int cell = gy * GRID_DIM + gx;
                        int argb = pixels[rowOffset + x];
                        int a = (argb >>> 24) & 0xFF;
                        int r = (argb >>> 16) & 0xFF;
                        int g = (argb >>> 8) & 0xFF;
                        int b = argb & 0xFF;
                        int invA = 255 - a;
                        sumR[cell] += (r * a + 255 * invA + 127) / 255;
                        sumG[cell] += (g * a + 255 * invA + 127) / 255;
                        sumB[cell] += (b * a + 255 * invA + 127) / 255;
                        counts[cell]++;
                    }
                }
                return buildGridFingerprint(sha256, origW, origH, sumR, sumG, sumB, counts);
            } finally {
                bitmap.recycle();
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ImageFingerprint buildGridFingerprint(
            String sha256,
            int width,
            int height,
            long[] sumR,
            long[] sumG,
            long[] sumB,
            long[] counts) {
        int[] grid = new int[GRID_BYTES];
        Arrays.fill(grid, 255);
        for (int cell = 0; cell < GRID_DIM * GRID_DIM; cell++) {
            long c = counts[cell];
            if (c > 0) {
                grid[cell * 3] = (int) ((sumR[cell] + c / 2L) / c);
                grid[cell * 3 + 1] = (int) ((sumG[cell] + c / 2L) / c);
                grid[cell * 3 + 2] = (int) ((sumB[cell] + c / 2L) / c);
            }
        }
        return new ImageFingerprint(sha256, width, height, grid);
    }

    synchronized void recordRemoteApplied(byte[] imageBytes) {
        recordRemoteApplied(computeFingerprint(imageBytes));
    }

    synchronized void recordRemoteApplied(ImageFingerprint fp) {
        if (fp == null || !fp.isValid()) {
            return;
        }
        Iterator<ImageFingerprint> it = recentRemote.iterator();
        while (it.hasNext()) {
            if (it.next().matches(fp)) {
                it.remove();
                break;
            }
        }
        recentRemote.addLast(fp);
        while (recentRemote.size() > MAX_RECENT_REMOTE) {
            recentRemote.removeFirst();
        }
    }

    synchronized boolean isRemoteEcho(byte[] imageBytes) {
        return isRemoteEcho(computeFingerprint(imageBytes));
    }

    synchronized boolean isRemoteEcho(ImageFingerprint fp) {
        if (fp == null || !fp.isValid()) {
            return false;
        }
        for (ImageFingerprint known : recentRemote) {
            if (known.matches(fp)) {
                return true;
            }
        }
        return false;
    }

    synchronized void recordSelfWrittenUri(String uri) {
        if (uri == null || uri.isBlank()) {
            return;
        }
        selfWrittenUris.remove(uri);
        selfWrittenUris.add(uri);
        while (selfWrittenUris.size() > MAX_SELF_URIS) {
            Iterator<String> it = selfWrittenUris.iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            } else {
                break;
            }
        }
    }

    synchronized boolean isSelfWrittenUri(String uri) {
        return uri != null && !uri.isBlank() && selfWrittenUris.contains(uri);
    }

    synchronized boolean isDuplicatePhonePublish(ImageFingerprint fp) {
        if (fp == null || !fp.isValid() || lastPublishedPhone == null) {
            return false;
        }
        return lastPublishedPhone.matches(fp);
    }

    synchronized boolean tryBeginOutgoingPublish(ImageFingerprint fp, long nowMs) {
        if (fp == null || !fp.isValid()) {
            return true;
        }
        while (!publishHistory.isEmpty() && (nowMs - publishHistory.peekFirst().timestampMs) > LOOP_WINDOW_MS) {
            publishHistory.removeFirst();
        }
        int count = 0;
        for (PublishRecord record : publishHistory) {
            if (record.fp.matches(fp)) {
                count++;
            }
        }
        if (count >= MAX_PUBLISHES_PER_WINDOW) {
            logWarn("Image publish loop breaker tripped for sha256=" + fp.sha256);
            return false;
        }
        publishHistory.addLast(new PublishRecord(fp, nowMs));
        lastPublishedPhone = fp;
        return true;
    }

    synchronized void clearLastPublishedPhone() {
        lastPublishedPhone = null;
    }

    synchronized void resetForTesting() {
        recentRemote.clear();
        selfWrittenUris.clear();
        publishHistory.clear();
        lastPublishedPhone = null;
    }

    private static void logWarn(String message) {
        try {
            Log.w(TAG, LOG_PREFIX + " " + message);
        } catch (Throwable ignored) {
        }
    }
}
