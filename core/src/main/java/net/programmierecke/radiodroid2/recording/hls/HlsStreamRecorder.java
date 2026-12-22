/*
 * Desktop HLS support for RadioDroid Desktop.
 * GPL-3.0. See LICENCE.
 */
package net.programmierecke.radiodroid2.recording.hls;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import net.programmierecke.radiodroid2.recording.AudioContainer;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Records an HLS (HTTP Live Streaming) radio stream by following its media
 * playlist and concatenating the media segments into one file, the same way
 * the progressive recorder writes the bytes of a stream.
 *
 * <ul>
 *   <li>Master playlists are resolved to the broadcaster's first listed
 *       variant.</li>
 *   <li>MPEG-TS segments are concatenated into a {@code .ts} file, fMP4
 *       segments (with {@code #EXT-X-MAP}) into an {@code .m4a} file and ADTS
 *       AAC segments into an {@code .aac} file; the container is decided from
 *       the first segment's bytes, never from the playlist.</li>
 *   <li>A live playlist is polled at its target duration and new segments are
 *       appended in order; a sliding playlist window never re-downloads a
 *       segment. An ended playlist ({@code #EXT-X-ENDLIST}) is downloaded
 *       completely and the recording finishes.</li>
 *   <li>Encrypted playlists ({@code #EXT-X-KEY} other than NONE) are refused
 *       with a message instead of writing an unusable file.</li>
 *   <li>A failed segment is retried once and then skipped; a playlist that
 *       stays unreachable ends the recording as incomplete.</li>
 * </ul>
 */
public final class HlsStreamRecorder {

    public interface Listener {
        /** Called once the container is known and the target file is chosen. */
        void onTarget(File audioFile, AudioContainer container, String contentType);

        void onProgress(long bytesWritten);

        /**
         * Called once when the recorder thread ends.
         *
         * @param complete true when the recording ended cleanly (user stop or
         *                 an ended playlist fully downloaded) with bytes saved
         * @param bytes    total bytes saved (0 when nothing was saved)
         */
        void onFinished(boolean complete, long bytes, String message);
    }

    public static final class Handle {
        private final AtomicBoolean stopRequested = new AtomicBoolean(false);
        private final AtomicLong bytes = new AtomicLong(0L);
        private volatile File targetFile;
        private volatile AudioContainer container = AudioContainer.UNKNOWN;
        private volatile String contentType = "";
        private volatile Thread thread;
        private volatile boolean finished;

        public void stop() {
            stopRequested.set(true);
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

    private static final long MAX_PLAYLIST_BYTES = 512L * 1024L;
    private static final int MAX_FIRST_SEGMENT_BYTES = 4 * 1024 * 1024;
    private static final int MAX_CONSECUTIVE_FAILURES = 6;

    private HlsStreamRecorder() {
    }

    public static Handle start(OkHttpClient baseClient, String streamUrl, File recordingsDir,
                               String baseNameWithoutExtension, Listener listener) {
        Handle handle = new Handle();
        Thread worker = new Thread(() -> run(baseClient, streamUrl, recordingsDir,
                baseNameWithoutExtension, listener, handle), "RadioDroidHlsRecorder");
        worker.setDaemon(true);
        handle.thread = worker;
        worker.start();
        return handle;
    }

    private static void run(OkHttpClient baseClient, String streamUrl, File recordingsDir,
                            String baseName, Listener listener, Handle handle) {
        OkHttpClient client = baseClient.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(true)
                .build();
        File partFile = null;
        long saved = 0L;
        boolean clean = false;
        String message = "";
        try {
            if (recordingsDir.exists() || recordingsDir.mkdirs()) {
                // Resolve the (possibly master) playlist to a media playlist.
                HlsPlaylist media = null;
                HttpUrl mediaUrl = HttpUrl.parse(streamUrl.trim());
                if (mediaUrl == null) {
                    message = "The stream address could not be read";
                    handle.finished = true;
                    listener.onFinished(false, 0L, message);
                    return;
                }
                for (int hop = 0; hop < 2 && media == null; hop++) {
                    Fetched fetched = fetchBody(client, mediaUrl);
                    if (fetched == null) {
                        message = "The HLS playlist could not be read";
                        break;
                    }
                    HlsPlaylist parsed;
                    try {
                        parsed = HlsPlaylist.parse(fetched.body, fetched.url);
                    } catch (RuntimeException invalid) {
                        parsed = null;
                    }
                    if (parsed == null) {
                        message = "The HLS playlist could not be parsed";
                        break;
                    }
                    if (parsed.encrypted) {
                        message = "This HLS stream is encrypted; recording it is not supported";
                        break;
                    }
                    if (parsed.master) {
                        HttpUrl variant = parsed.preferredVariantUri();
                        if (variant == null) {
                            message = "The HLS master playlist has no variant stream";
                            break;
                        }
                        mediaUrl = variant;
                        continue;
                    }
                    media = parsed;
                }
                if (media == null) {
                    if (message.isEmpty()) message = "No HLS media playlist was found";
                    handle.finished = true;
                    listener.onFinished(false, 0L, message);
                    return;
                }

                FileOutputStream output = null;
                try {
                    // Choose the starting segment: the live edge for a live
                    // playlist, the oldest for an ended one.
                    long nextSequence;
                    if (media.ended && !media.segments.isEmpty()) {
                        nextSequence = media.segments.get(0).sequence;
                    } else if (!media.segments.isEmpty()) {
                        nextSequence = media.segments.get(media.segments.size() - 1).sequence;
                    } else {
                        message = "The HLS playlist holds no segment";
                        handle.finished = true;
                        listener.onFinished(false, 0L, message);
                        return;
                    }

                    // Fetch + sniff the first segment before the file is named.
                    HlsPlaylist.Segment first = segmentAt(media, nextSequence);
                    if (first == null) {
                        message = "The starting HLS segment is not listed";
                        handle.finished = true;
                        listener.onFinished(false, 0L, message);
                        return;
                    }
                    SegmentBytes head = fetchSegment(client, first, MAX_FIRST_SEGMENT_BYTES);
                    if (head == null || head.data.length == 0) {
                        message = "The first HLS segment could not be read";
                        handle.finished = true;
                        listener.onFinished(false, 0L, message);
                        return;
                    }
                    AudioContainer container = sniffContainer(head.data, media.initSegmentUri != null);
                    if (!container.isKnown()) {
                        message = "The HLS segments are of an unknown format";
                        handle.finished = true;
                        listener.onFinished(false, 0L, message);
                        return;
                    }
                    handle.container = container;
                    handle.contentType = head.contentType;
                    File target = uniqueTarget(recordingsDir, baseName, container.getExtension());
                    partFile = new File(recordingsDir, target.getName() + ".part");
                    handle.targetFile = target;
                    listener.onTarget(target, container, head.contentType);
                    output = new FileOutputStream(partFile);

                    if (media.initSegmentUri != null) {
                        SegmentBytes init = fetchSegment(client,
                                new HlsPlaylist.Segment(media.initSegmentUri, 0.0, -1L, false),
                                MAX_FIRST_SEGMENT_BYTES);
                        if (init == null || init.data.length == 0) {
                            message = "The fMP4 initialization segment could not be read";
                            handle.finished = true;
                            listener.onFinished(false, 0L, message);
                            return;
                        }
                        output.write(init.data);
                        saved += init.data.length;
                        handle.bytes.set(saved);
                    }
                    output.write(head.data);
                    saved += head.data.length;
                    handle.bytes.set(saved);
                    listener.onProgress(saved);
                    nextSequence++;

                    int consecutiveFailures = 0;
                    long lastReport = System.currentTimeMillis();
                    while (!handle.stopRequested.get()) {
                        // Download everything that is already listed.
                        boolean downloadedAny = false;
                        while (!handle.stopRequested.get()) {
                            HlsPlaylist.Segment segment = segmentAt(media, nextSequence);
                            if (segment == null) break;
                            SegmentBytes bytes = fetchSegment(client, segment, Integer.MAX_VALUE);
                            if (bytes == null) {
                                bytes = fetchSegmentAfterWait(client, segment);
                            }
                            if (bytes == null) {
                                // Skip the segment; the recording keeps a gap.
                                nextSequence++;
                                consecutiveFailures++;
                                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) break;
                                continue;
                            }
                            consecutiveFailures = 0;
                            output.write(bytes.data);
                            saved += bytes.data.length;
                            handle.bytes.set(saved);
                            downloadedAny = true;
                            nextSequence++;
                            long now = System.currentTimeMillis();
                            if (now - lastReport >= 1000L) {
                                lastReport = now;
                                listener.onProgress(saved);
                            }
                        }
                        if (media.ended && segmentAt(media, nextSequence) == null) {
                            clean = true;
                            message = "The HLS playlist ended";
                            break;
                        }
                        if (handle.stopRequested.get()) {
                            clean = saved > 0L;
                            message = "Stopped by user";
                            break;
                        }
                        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                            message = "The HLS stream stayed unreachable";
                            break;
                        }
                        if (!media.ended && !downloadedAny) {
                            // Wait for the next segment at the playlist's pace.
                            long pauseMillis = pollPauseMillis(media);
                            long deadline = System.currentTimeMillis() + pauseMillis;
                            while (!handle.stopRequested.get() && System.currentTimeMillis() < deadline) {
                                Thread.sleep(200L);
                            }
                            if (handle.stopRequested.get()) {
                                clean = saved > 0L;
                                message = "Stopped by user";
                                break;
                            }
                        }
                        Fetched refreshed = fetchBody(client, mediaUrl);
                        if (refreshed == null) {
                            consecutiveFailures++;
                            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                                message = "The HLS playlist stayed unreachable";
                                break;
                            }
                            Thread.sleep(Math.min(30_000L, 2000L << consecutiveFailures));
                            continue;
                        }
                        consecutiveFailures = 0;
                        try {
                            media = HlsPlaylist.parse(refreshed.body, refreshed.url);
                        } catch (RuntimeException invalid) {
                            consecutiveFailures++;
                            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                                message = "The HLS playlist could not be parsed";
                                break;
                            }
                            Thread.sleep(2000L);
                            continue;
                        }
                        if (!media.segments.isEmpty()
                                && media.segments.get(0).sequence > nextSequence) {
                            // The window slid past the segment we were waiting
                            // for; continue from the oldest listed segment.
                            nextSequence = media.segments.get(0).sequence;
                        }
                    }
                    output.flush();
                    if (System.getenv("HLS_DEBUG") != null) {
                        System.out.println("hls flush: saved=" + saved
                                + " part=" + partFile.length() + "B container=" + handle.container);
                    }
                } finally {
                    if (output != null) {
                        try {
                            output.close();
                        } catch (IOException ignored) {
                        }
                    }
                }
            } else {
                message = "Recordings folder could not be created";
            }
        } catch (Throwable failure) {
            if (handle.stopRequested.get()) {
                clean = saved > 0L;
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

    private static long pollPauseMillis(HlsPlaylist media) {
        long seconds = media.targetDurationSeconds > 0 ? media.targetDurationSeconds : 6L;
        seconds = Math.max(2L, Math.min(seconds, 15L));
        return seconds * 1000L;
    }

    private static HlsPlaylist.Segment segmentAt(HlsPlaylist media, long sequence) {
        for (HlsPlaylist.Segment segment : media.segments) {
            if (segment.sequence == sequence) return segment;
        }
        return null;
    }

    private static SegmentBytes fetchSegmentAfterWait(OkHttpClient client, HlsPlaylist.Segment segment)
            throws InterruptedException {
        Thread.sleep(2000L);
        return fetchSegment(client, segment, Integer.MAX_VALUE);
    }

    private static final class SegmentBytes {
        final byte[] data;
        final String contentType;

        SegmentBytes(byte[] data, String contentType) {
            this.data = data;
            this.contentType = contentType;
        }
    }

    private static SegmentBytes fetchSegment(OkHttpClient client, HlsPlaylist.Segment segment, int limit) {
        Request request = new Request.Builder()
                .url(segment.uri)
                .header("User-Agent", "RadioDroidDesktop/1.0")
                .header("Accept", "*/*")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                if (System.getenv("HLS_DEBUG") != null) {
                    System.out.println("segment fetch unsuccessful: " + segment.uri + " -> HTTP " + response.code());
                }
                return null;
            }
            ResponseBody body = response.body();
            InputStream input = body.byteStream();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(64 * 1024);
            byte[] chunk = new byte[16 * 1024];
            int total = 0;
            int read;
            while ((read = input.read(chunk)) >= 0) {
                if (limit != Integer.MAX_VALUE && total + read > limit) {
                    return null;
                }
                buffer.write(chunk, 0, read);
                total += read;
                if (limit == Integer.MAX_VALUE && total > 512L * 1024L * 1024L) {
                    return null;
                }
            }
            String type = response.header("Content-Type", "");
            if (System.getenv("HLS_DEBUG") != null) {
                System.out.println("segment fetched: " + segment.uri + " -> " + buffer.size() + "B");
            }
            return new SegmentBytes(buffer.toByteArray(), type == null ? "" : type);
        } catch (Throwable unavailable) {
            if (System.getenv("HLS_DEBUG") != null) {
                System.out.println("segment fetch failed: " + segment.uri
                        + " -> " + unavailable.getClass().getSimpleName() + ": " + unavailable.getMessage());
            }
            return null;
        }
    }

    private static final class Fetched {
        final String body;
        final HttpUrl url;

        Fetched(String body, HttpUrl url) {
            this.body = body;
            this.url = url;
        }
    }

    private static Fetched fetchBody(OkHttpClient client, HttpUrl url) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "RadioDroidDesktop/1.0")
                .header("Accept", "application/vnd.apple.mpegurl,application/x-mpegurl,audio/mpegurl,*/*")
                .header("Cache-Control", "no-cache")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            ResponseBody body = response.body();
            if (body.contentLength() > MAX_PLAYLIST_BYTES) return null;
            if (body.source().request((int) MAX_PLAYLIST_BYTES + 1)) return null;
            String text = body.string();
            if (!text.contains("#EXTM3U")) return null;
            HttpUrl finalUrl = response.request().url();
            return new Fetched(text, finalUrl);
        } catch (Throwable unavailable) {
            return null;
        }
    }

    /** Decides the container from the first bytes of a media segment. */
    static AudioContainer sniffContainer(byte[] head, boolean fmp4MapPresent) {
        if (head == null || head.length < 4) return AudioContainer.UNKNOWN;
        if (fmp4MapPresent) {
            // With an fMP4 init segment the media segments are raw MP4 frags.
            return AudioContainer.MP4;
        }
        if ((head[0] & 0xFF) == 0x47 && (head.length < 189 || (head[188] & 0xFF) == 0x47)) {
            return AudioContainer.MPEG_TS;
        }
        if (head.length >= 8 && head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') {
            return AudioContainer.MP4;
        }
        if ((head[0] & 0xFF) == 0xFF && (head[1] & 0xF0) == 0xF0) {
            return AudioContainer.AAC;
        }
        return AudioContainer.UNKNOWN;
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
