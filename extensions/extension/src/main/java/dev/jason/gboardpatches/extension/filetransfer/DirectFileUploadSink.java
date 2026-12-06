package dev.jason.gboardpatches.extension.filetransfer;

import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Environment;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.UUID;

public final class DirectFileUploadSink implements UploadSink {
    private final Context context;
    private final File targetDir;
    private final String requestedFileName;
    private final File partFile;
    private File finalFile;
    private final RandomAccessFile raf;
    private final FileChannel channel;
    private long currentPosition;
    private boolean published;
    private Uri scannedUri;

    public DirectFileUploadSink(Context context, String fileName) throws IOException {
        this(context, fileName, UUID.randomUUID().toString());
    }

    public DirectFileUploadSink(Context context, String fileName, String uploadId) throws IOException {
        if (context == null) {
            throw new IOException("Context is null");
        }
        this.context = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        this.targetDir = resolveTargetDirectory(this.context);
        if (this.targetDir == null) {
            throw new IOException("No writable directory available");
        }
        if (!this.targetDir.exists() && !this.targetDir.mkdirs()) {
            throw new IOException("Failed to create target directory: " + this.targetDir.getAbsolutePath());
        }
        this.requestedFileName = (fileName != null && !fileName.isBlank()) ? fileName : "file";
        String safeUploadId = sanitizeUploadId(uploadId);
        this.partFile = new File(this.targetDir, "." + safeUploadId + ".part");
        this.raf = new RandomAccessFile(this.partFile, "rw");
        this.channel = this.raf.getChannel();
    }

    private static String sanitizeUploadId(String uploadId) {
        if (uploadId == null || uploadId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < uploadId.length() && sb.length() < 64; i++) {
            char c = uploadId.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        return sb.length() > 0 ? sb.toString() : UUID.randomUUID().toString();
    }

    private static File resolveUniqueFinalFile(File dir, String fileName) {
        File candidate = new File(dir, fileName);
        if (!candidate.exists()) {
            return candidate;
        }
        int dot = fileName.lastIndexOf('.');
        String stem = (dot > 0 && dot < fileName.length() - 1) ? fileName.substring(0, dot) : fileName;
        String ext = (dot > 0 && dot < fileName.length() - 1) ? fileName.substring(dot) : "";
        for (int i = 1; i <= 1000; i++) {
            File next = new File(dir, stem + " (" + i + ")" + ext);
            if (!next.exists()) {
                return next;
            }
        }
        return new File(dir, stem + " (" + UUID.randomUUID().toString().substring(0, 8) + ")" + ext);
    }

    private static File resolveTargetDirectory(Context context) {
        try {
            File publicDownload = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (publicDownload != null && (publicDownload.exists() || publicDownload.mkdirs())) {
                File webClipDir = new File(publicDownload, "WebClip");
                if ((webClipDir.exists() || webClipDir.mkdirs()) && webClipDir.canWrite()) {
                    return webClipDir;
                }
                if (publicDownload.canWrite()) {
                    return publicDownload;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            File extFiles = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (extFiles != null) {
                File webClipDir = new File(extFiles, "WebClip");
                if (webClipDir.exists() || webClipDir.mkdirs()) {
                    return webClipDir;
                }
                return extFiles;
            }
        } catch (Throwable ignored) {
        }
        File internal = new File(context.getFilesDir(), "WebClip");
        if (internal.exists() || internal.mkdirs()) {
            return internal;
        }
        return context.getFilesDir();
    }

    @Override
    public synchronized void writeAt(long offset, byte[] data, int length) throws IOException {
        if (published) {
            throw new IOException("Sink already published");
        }
        if (currentPosition != offset) {
            channel.position(offset);
        }
        ByteBuffer buf = ByteBuffer.wrap(data, 0, length);
        while (buf.hasRemaining()) {
            channel.write(buf);
        }
        currentPosition = offset + length;
    }

    @Override
    public synchronized void fsync() throws IOException {
        if (channel.isOpen()) {
            channel.force(true);
        }
    }

    @Override
    public synchronized void publish() throws IOException {
        if (published) {
            return;
        }
        fsync();
        close();
        File target = resolveUniqueFinalFile(targetDir, requestedFileName);
        if (!partFile.renameTo(target)) {
            throw new IOException("Failed to rename part file to " + target.getName());
        }
        this.finalFile = target;
        try {
            MediaScannerConnection.scanFile(
                    context,
                    new String[]{finalFile.getAbsolutePath()},
                    null,
                    (path, uri) -> {
                        if (uri != null) {
                            scannedUri = uri;
                        }
                    });
        } catch (Throwable ignored) {
        }
        published = true;
    }

    @Override
    public synchronized void abort() {
        try {
            close();
        } catch (Throwable ignored) {
        }
        if (!published && partFile != null && partFile.exists()) {
            try {
                partFile.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public synchronized void close() throws IOException {
        try {
            if (channel != null && channel.isOpen()) {
                channel.close();
            }
        } finally {
            if (raf != null) {
                raf.close();
            }
        }
    }

    @Override
    public synchronized long getPosition() {
        return currentPosition;
    }

    @Override
    public synchronized Uri getUri() {
        return scannedUri;
    }

    public synchronized File getFinalFile() {
        return finalFile;
    }

    public File getPartFile() {
        return partFile;
    }
}
