package net.programmierecke.radiodroid2.desktop.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import net.programmierecke.radiodroid2.recording.AudioContainer;
import net.programmierecke.radiodroid2.recording.AudioContainerSniffer;

import org.jetbrains.annotations.NotNull;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Desktop stream recorder. It opens a second HTTP connection to the station
 * stream (without requesting ICY metadata, so the saved bytes are pure audio)
 * and writes the bytes to the recordings directory. The container extension
 * is sniffed from the first audio bytes with RadioDroid's ported
 * {@link AudioContainerSniffer}; a failed/partial stream keeps the bytes that
 * were received and reports the result to the listener.
 */
public final class StreamRecorder {

    public interface Listener {
        /** Called once the container is known and the target file is chosen. */
        void onTarget(@NotNull File audioFile, @NotNull AudioContainer container,
                      @NotNull String contentType);

        void onProgress(long bytesWritten);

        /**
         * Called once when the recorder thread ends.
         *
         * @param complete true when the stream ended cleanly after stop/EOF with bytes
         * @param bytes    total bytes saved to the target (0 when nothing was saved)
         */
        void onFinished(boolean complete, long bytes, @NotNull String message);
    }

    public static final class Handle {
        private final AtomicBoolean stopRequested = new AtomicBoolean(false);
        private final AtomicLong bytes = new AtomicLong(0L);
        private volatile Call call;
        private volatile ResponseBody body;
        private volatile InputStream stream;
        private volatile File targetFile;
        private volatile AudioContainer container = AudioContainer.UNKNOWN;
        private volatile String contentType = "";
        private volatile Thread thread;
        private volatile boolean finished;

        public void stop() {
            stopRequested.set(true);
            try {
                if (call != null) call.cancel();
            } catch (Throwable ignored) {
            }
            try {
                if (body != null) body.close();
            } catch (Throwable ignored) {
            }
            try {
                if (stream != null) stream.close();
            } catch (Throwable ignored) {
            }
        }

        public boolean isRunning() {
            return !finished && (thread == null || thread.isAlive());
        }

        public boolean isFinished() {
            return finished;
        }

        public long bytesWritten() {
            return bytes.get();
        }

        public File targetFile() {
            return targetFile;
        }

        public AudioContainer container() {
            return container;
        }

        public String contentType() {
            return contentType;
        }
    }

    private StreamRecorder() {
    }

    public static Handle start(OkHttpClient baseClient, String streamUrl, File recordingsDir,
                               String baseNameWithoutExtension, String codecHint,
                               Listener listener) {
        return start(baseClient, streamUrl, recordingsDir, baseNameWithoutExtension, codecHint,
                null, listener);
    }

    /**
     * Starts the recorder with an optional block of audio bytes that belongs
     * in front of the live capture (the pre-recording from the time shift).
     * The prefix bytes are the same stream's earlier audio and are written
     * before the live bytes, so the file stays one continuous stream.
     */
    public static Handle start(OkHttpClient baseClient, String streamUrl, File recordingsDir,
                               String baseNameWithoutExtension, String codecHint,
                               byte[] prefixBytes, Listener listener) {
        Handle handle = new Handle();
        Thread worker = new Thread(() -> run(baseClient, streamUrl, recordingsDir,
                baseNameWithoutExtension, codecHint, prefixBytes, listener, handle), "RadioDroidRecorder");
        worker.setDaemon(true);
        handle.thread = worker;
        worker.start();
        return handle;
    }

    private static void run(OkHttpClient baseClient, String streamUrl, File recordingsDir,
                            String baseName, String codecHint, byte[] prefixBytes,
                            Listener listener, Handle handle) {
        File partFile = null;
        long saved = 0L;
        boolean clean = false;
        String message = "";
        try {
            if (recordingsDir.exists() || recordingsDir.mkdirs()) {
                OkHttpClient client = baseClient.newBuilder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(0, TimeUnit.MILLISECONDS)
                        .callTimeout(0, TimeUnit.MILLISECONDS)
                        .retryOnConnectionFailure(true)
                        .build();
                Request request = new Request.Builder()
                        .url(streamUrl.trim())
                        .header("User-Agent", "RadioDroidDesktop/1.0")
                        .header("Accept", "*/*")
                        .header("Icy-MetaData", "0")
                        .get()
                        .build();
                Call call = client.newCall(request);
                handle.call = call;
                try (Response response = call.execute()) {
                    ResponseBody responseBody = response.body();
                    if (!response.isSuccessful() || responseBody == null) {
                        message = "Stream returned HTTP " + response.code();
                        handle.finished = true;
                        listener.onFinished(false, 0L, message);
                        return;
                    }
                    handle.body = responseBody;
                    String type = response.header("Content-Type", "");
                    handle.contentType = type == null ? "" : type;
                    InputStream input = responseBody.byteStream();
                    handle.stream = input;

                    byte[] buffer = new byte[16 * 1024];
                    byte[] head = new byte[AudioContainerSniffer.SNIFF_LENGTH];
                    int headLength = 0;
                    AudioContainer container = AudioContainer.UNKNOWN;
                    FileOutputStream output = null;
                    // The pre-recording bytes are the file's first audio; the
                    // container is sniffed from them when they are present.
                    byte[] sniffSource;
                    int sniffLength;
                    if (prefixBytes != null && prefixBytes.length > 0) {
                        sniffSource = prefixBytes;
                        sniffLength = Math.min(prefixBytes.length, AudioContainerSniffer.SNIFF_LENGTH);
                    } else {
                        while (!handle.stopRequested.get() && headLength < head.length) {
                            int read = input.read(head, headLength, head.length - headLength);
                            if (read < 0) break;
                            headLength += read;
                            if (headLength >= 64) break;
                        }
                        sniffSource = head;
                        sniffLength = headLength;
                    }
                    try {
                        container = AudioContainerSniffer.sniffFirstFrame(sniffSource, 0, sniffLength);
                        if (!container.isKnown()) container = AudioContainer.fromMimeType(handle.contentType);
                        if (!container.isKnown()) container = AudioContainer.fromExtension(codecHint);
                        if (!container.isKnown()) {
                            message = "The stream container could not be identified";
                            handle.finished = true;
                            listener.onFinished(false, 0L, message);
                            return;
                        }
                        handle.container = container;
                        File target = uniqueTarget(recordingsDir, baseName, container.getExtension());
                        partFile = new File(recordingsDir, target.getName() + ".part");
                        handle.targetFile = target;
                        listener.onTarget(target, container, handle.contentType);
                        output = new FileOutputStream(partFile);
                        if (prefixBytes != null && prefixBytes.length > 0) {
                            output.write(prefixBytes);
                            saved += prefixBytes.length;
                            handle.bytes.set(saved);
                            listener.onProgress(saved);
                        }
                        if (sniffSource == head && headLength > 0) {
                            output.write(head, 0, headLength);
                            saved += headLength;
                            handle.bytes.set(saved);
                        }
                        long lastReport = System.currentTimeMillis();
                        while (!handle.stopRequested.get()) {
                            int read = input.read(buffer);
                            if (read < 0) {
                                clean = true;
                                break;
                            }
                            output.write(buffer, 0, read);
                            saved += read;
                            handle.bytes.set(saved);
                            long now = System.currentTimeMillis();
                            if (now - lastReport >= 1000L) {
                                lastReport = now;
                                listener.onProgress(saved);
                            }
                        }
                        if (handle.stopRequested.get()) {
                            clean = true;
                            message = "Stopped by user";
                        } else {
                            message = "Stream ended";
                        }
                        output.flush();
                    } finally {
                        if (output != null) {
                            try {
                                output.close();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            } else {
                message = "Recordings folder could not be created";
            }
        } catch (Throwable failure) {
            if (handle.stopRequested.get()) {
                clean = true;
                message = "Stopped by user";
            } else {
                message = failure.getClass().getSimpleName()
                        + (failure.getMessage() == null ? "" : ": " + failure.getMessage());
            }
        } finally {
            boolean kept = false;
            if (partFile != null && partFile.isFile() && partFile.length() > 0L) {
                File target = handle.targetFile;
                if (target != null) {
                    if (target.exists()) target.delete();
                    kept = partFile.renameTo(target);
                    if (!kept) {
                        try {
                            java.nio.file.Files.move(partFile.toPath(), target.toPath(),
                                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            kept = true;
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } else if (partFile != null) {
                partFile.delete();
            }
            handle.finished = true;
            boolean targetExists = handle.targetFile != null && handle.targetFile.isFile();
            long finalBytes = targetExists ? saved : 0L;
            if (finalBytes <= 0L && message.isEmpty()) message = "No audio was saved";
            listener.onFinished(clean && finalBytes > 0L, finalBytes,
                    message.isEmpty() ? "Recording finished" : message);
        }
    }

    private static File uniqueTarget(File dir, String baseName, String extension) {
        String base = baseName == null || baseName.trim().isEmpty() ? "RadioDroid" : baseName.trim();
        File candidate = new File(dir, base + "." + extension);
        int counter = 2;
        while (candidate.exists()) {
            candidate = new File(dir, base + " (" + counter + ")." + extension);
            counter++;
        }
        return candidate;
    }
}
