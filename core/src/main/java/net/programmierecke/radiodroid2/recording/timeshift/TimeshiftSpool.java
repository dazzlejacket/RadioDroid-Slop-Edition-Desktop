/*
 * Desktop time-shift for RadioDroid Desktop.
 *
 * The Android app keeps a 20 s in-memory ring buffer for the -15 s rewind and
 * a separate on-disk spool for "save part of the stream"; the desktop player
 * (libVLC) has no data-source hook, so one on-disk spool serves both: the
 * rewind snapshots its tail, "save part of the stream" copies a longer window
 * and the pre-recording of a recording takes its bytes from it.
 *
 * GPL-3.0. See LICENCE.
 */
package net.programmierecke.radiodroid2.recording.timeshift;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import net.programmierecke.radiodroid2.recording.AudioContainer;
import net.programmierecke.radiodroid2.recording.AudioContainerSniffer;
import net.programmierecke.radiodroid2.recording.AudioFrameTiming;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * A rolling on-disk capture of the live stream.
 *
 * <p>Two alternating files under the spool directory each hold half of the
 * configured window; the older one is deleted when the pair rotates, so the
 * disk holds at most the window itself. Every byte is indexed with
 * {@link AudioFrameTiming} while it is written, so a requested past span
 * starts on a frame boundary and the buffered amount is measured from the
 * frames, not guessed from the clock. The writer thread is the only one that
 * appends; readers only read ranges that were already written.</p>
 */
public final class TimeshiftSpool {

    public interface Listener {
        /** Called once the container is known and the spool is capturing. */
        void onSpoolStarted(AudioContainer container, String contentType);

        /** Called once when the capture thread ends. */
        void onSpoolStopped(String message);
    }

    public static final int DEFAULT_WINDOW_MINUTES = 5;
    public static final int MIN_WINDOW_MINUTES = 1;
    public static final int MAX_WINDOW_MINUTES = 30;

    /** A rewind steps this much into the past, as on Android. */
    public static final long REWIND_MILLIS = 15_000L;

    /** The rewind snapshot keeps this much runway after the jump-back point. */
    public static final long REWIND_RUNWAY_MILLIS = 60_000L;

    private static final int MAX_SNAPSHOT_BYTES = 64 * 1024 * 1024;

    /** One spool file and the index of the audio inside it. */
    private static final class Part {
        final File file;
        final AudioFrameTiming timing = new AudioFrameTiming();
        long bytes;

        Part(File file) {
            this.file = file;
        }

        long millis() {
            synchronized (timing) {
                if (timing.knowsTheTime()) {
                    return timing.getTotalMillis();
                }
            }
            // Without frames the byte rate of a radio stream is close enough
            // for the rotation decision: ~24 KiB per second at 192 kbit/s.
            synchronized (timing) {
                return bytes / 24;
            }
        }

        void add(byte[] buffer, int length) {
            synchronized (timing) {
                timing.add(buffer, 0, length);
            }
            bytes += length;
        }

        long offsetForMillis(long millis) {
            if (millis <= 0) return 0;
            synchronized (timing) {
                if (!timing.knowsTheTime() || bytes <= 0) return 0;
                return Math.min(timing.byteOffsetAtOrAfter(millis), bytes);
            }
        }
    }

    public static final class Handle {
        private final AtomicBoolean stopRequested = new AtomicBoolean(false);
        private final AtomicLong bytes = new AtomicLong(0L);
        private final File dir;
        private volatile Thread thread;
        private volatile okhttp3.Call call;
        private volatile boolean finished;
        private volatile boolean usable;
        private volatile AudioContainer container = AudioContainer.UNKNOWN;
        private volatile String contentType = "";
        private volatile Part current;
        private volatile Part previous;

        Handle(File dir) {
            this.dir = dir;
        }

        public void stop() {
            stopRequested.set(true);
            try {
                if (call != null) call.cancel();
            } catch (Throwable ignored) {
            }
        }

        public boolean isFinished() {
            return finished;
        }

        /** True once audio has actually been captured. */
        public boolean isUsable() {
            return usable;
        }

        public AudioContainer container() {
            return container;
        }

        public String contentType() {
            return contentType;
        }

        public long bytesWritten() {
            return bytes.get();
        }

        File directory() {
            return dir;
        }
    }

    /** A byte range to read from one spool file. */
    private static final class Span {
        final File file;
        final long start;
        final long end;

        Span(File file, long start, long end) {
            this.file = file;
            this.start = start;
            this.end = end;
        }
    }

    private TimeshiftSpool() {
    }

    public static Handle start(OkHttpClient baseClient, String streamUrl, File spoolDir,
                               int windowMinutes, Listener listener) {
        Handle handle = new Handle(spoolDir);
        Thread worker = new Thread(() -> run(baseClient, streamUrl, spoolDir, windowMinutes,
                listener, handle), "RadioDroidTimeshift");
        worker.setDaemon(true);
        handle.thread = worker;
        worker.start();
        return handle;
    }

    private static void run(OkHttpClient baseClient, String streamUrl, File spoolDir,
                            int windowMinutes, Listener listener, Handle handle) {
        boolean created = spoolDir.exists() || spoolDir.mkdirs();
        String message = "";
        Part current = null;
        Part previous = null;
        try {
            if (!created) {
                message = "The time-shift folder could not be created";
                return;
            }
            long windowMillis = windowMinutes * 60_000L;
            long halfWindowMillis = Math.max(20_000L, windowMillis / 2);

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
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null) {
                    message = "The stream returned HTTP " + response.code();
                    return;
                }
                handle.contentType = response.header("Content-Type", "");
                InputStream input = body.byteStream();

                byte[] head = new byte[AudioContainerSniffer.SNIFF_LENGTH];
                int headLength = 0;
                while (!handle.stopRequested.get() && headLength < head.length) {
                    int read = input.read(head, headLength, head.length - headLength);
                    if (read < 0) break;
                    headLength += read;
                    if (headLength >= 64) break;
                }
                AudioContainer container = AudioContainerSniffer.sniffFirstFrame(head, 0, headLength);
                if (!container.isKnown()) container = AudioContainer.fromMimeType(handle.contentType);
                if (!container.isKnown()) {
                    message = "The stream container could not be identified";
                    return;
                }
                handle.container = container;

                int rotation = 0;
                current = new Part(spoolFile(spoolDir, container, rotation % 2));
                handle.current = current;
                FileOutputStream output = new FileOutputStream(current.file, false);
                try {
                    if (headLength > 0) {
                        output.write(head, 0, headLength);
                        current.add(head, headLength);
                        handle.bytes.set(headLength);
                    }
                    handle.usable = true;
                    listener.onSpoolStarted(container, handle.contentType);

                    byte[] buffer = new byte[16 * 1024];
                    while (!handle.stopRequested.get()) {
                        int read = input.read(buffer);
                        if (read < 0) {
                            message = "The stream ended";
                            break;
                        }
                        output.write(buffer, 0, read);
                        current.add(buffer, read);
                        handle.bytes.addAndGet(read);
                        if (current.millis() >= halfWindowMillis) {
                            output.flush();
                            output.close();
                            if (previous != null) {
                                //noinspection ResultOfMethodCallIgnored
                                previous.file.delete();
                            }
                            previous = current;
                            handle.previous = previous;
                            rotation++;
                            current = new Part(spoolFile(spoolDir, container, rotation % 2));
                            handle.current = current;
                            output = new FileOutputStream(current.file, false);
                        }
                    }
                    output.flush();
                } finally {
                    try {
                        output.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        } catch (Throwable failure) {
            message = handle.stopRequested.get()
                    ? "Stopped"
                    : failure.getClass().getSimpleName()
                        + (failure.getMessage() == null ? "" : ": " + failure.getMessage());
        } finally {
            if (previous != null) {
                //noinspection ResultOfMethodCallIgnored
                previous.file.delete();
            }
            if (current != null) {
                //noinspection ResultOfMethodCallIgnored
                current.file.delete();
            }
            handle.usable = false;
            handle.finished = true;
            listener.onSpoolStopped(message.isEmpty() ? "Stopped" : message);
        }
    }

    private static File spoolFile(File dir, AudioContainer container, int slot) {
        return new File(dir, "timeshift-" + slot + "." + container.getExtension());
    }

    /**
     * How much audio the spool holds, measured from the frames of the files.
     */
    public static long bufferedMillis(Handle handle) {
        if (handle == null || !handle.usable) return 0L;
        long total = 0L;
        Part current = handle.current;
        Part previous = handle.previous;
        if (current != null) total += current.millis();
        if (previous != null) total += previous.millis();
        return total;
    }

    /**
     * Copies the last {@code millis} of the buffered audio into a new file
     * under {@code targetDir}. Returns null when the buffer holds less than
     * {@code millis}. The copy starts on a frame boundary, so a player never
     * begins in the middle of a frame.
     */
    public static File snapshot(Handle handle, long millis, File targetDir, String baseName) {
        if (handle == null || !handle.usable || millis <= 0L) return null;
        List<Span> spans = tailSpans(handle, millis);
        if (spans.isEmpty()) return null;
        File target = uniqueTarget(targetDir, baseName, handle.container.getExtension());
        File part = new File(target.getParentFile(), target.getName() + ".part");
        if (writeSpans(spans, part)) {
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            if (part.renameTo(target)) {
                return target;
            }
            try {
                java.nio.file.Files.move(part.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return target;
            } catch (IOException ignored) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
            }
        }
        return null;
    }

    /**
     * The last {@code millis} of the buffered audio as raw file bytes, or
     * null when the buffer holds less than that. Used by the pre-recording of
     * a recording.
     */
    public static byte[] tailBytes(Handle handle, long millis) {
        if (handle == null || !handle.usable || millis <= 0L) return null;
        List<Span> spans = tailSpans(handle, millis);
        if (spans.isEmpty()) return null;
        long total = 0L;
        for (Span span : spans) total += span.end - span.start;
        if (total <= 0L || total > MAX_SNAPSHOT_BYTES) return null;
        byte[] out = new byte[(int) total];
        int position = 0;
        for (Span span : spans) {
            try (RandomAccessFile reader = new RandomAccessFile(span.file, "r")) {
                reader.seek(span.start);
                while (position < out.length) {
                    int got = reader.read(out, position, out.length - position);
                    if (got < 0) break;
                    position += got;
                }
            } catch (IOException unavailable) {
                return null;
            }
        }
        return position == out.length ? out : null;
    }

    /**
     * The byte spans of the last {@code millis} of the buffered audio, oldest
     * first. A span may cross the rotation point of the two spool files.
     * Refuses (empty list) when the buffer holds less than {@code millis}; a
     * caller that wants everything passes {@link #bufferedMillis}.
     */
    private static List<Span> tailSpans(Handle handle, long millis) {
        List<Span> spans = new ArrayList<>();
        Part current = handle.current;
        Part previous = handle.previous;
        if (current == null) return spans;
        long currentMillis = current.millis();
        long previousMillis = previous == null ? 0L : previous.millis();
        long total = currentMillis + previousMillis;
        if (millis <= 0L || millis > total) return spans;

        long takeFromCurrent = Math.min(millis, currentMillis);
        long remaining = millis - takeFromCurrent;
        if (remaining > 0L && previous != null) {
            long takeFromPrevious = Math.min(remaining, previousMillis);
            long start = previous.offsetForMillis(previousMillis - takeFromPrevious);
            spans.add(new Span(previous.file, start, previous.bytes));
            remaining -= takeFromPrevious;
        }
        long startCurrent = current.offsetForMillis(currentMillis - takeFromCurrent);
        spans.add(new Span(current.file, startCurrent, current.bytes));
        // A window that slid past the rotation keeps what it found; the
        // caller asked for at most what the buffer holds.
        return spans;
    }

    private static boolean writeSpans(List<Span> spans, File target) {
        try (FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[16 * 1024];
            for (Span span : spans) {
                long length = span.end - span.start;
                if (length <= 0L || length > MAX_SNAPSHOT_BYTES) return false;
                try (RandomAccessFile reader = new RandomAccessFile(span.file, "r")) {
                    reader.seek(span.start);
                    long written = 0L;
                    while (written < length) {
                        int want = (int) Math.min(buffer.length, length - written);
                        int read = reader.read(buffer, 0, want);
                        if (read < 0) break;
                        output.write(buffer, 0, read);
                        written += read;
                    }
                    if (written <= 0L) return false;
                }
            }
            return true;
        } catch (IOException unavailable) {
            return false;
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
