package net.programmierecke.radiodroid2.recording.hls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.programmierecke.radiodroid2.recording.AudioContainer;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

class HlsStreamRecorderTest {

    private HttpServer server;
    private File recordingsDir;
    private final List<String> servedPaths = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        recordingsDir = Files.createTempDirectory("hls-recordings-").toFile();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        deleteRecursively(recordingsDir);
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        if (!file.delete()) file.deleteOnExit();
    }

    private void serve(String path, byte[] body, String contentType) {
        server.createContext(path, (HttpExchange exchange) -> {
            servedPaths.add(exchange.getRequestURI().getPath());
            exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    private void servePlaylist(String path, String playlist) {
        serve(path, playlist.getBytes(StandardCharsets.UTF_8), "application/vnd.apple.mpegurl");
    }

    /** A synthetic MPEG-TS segment: N packets of 188 bytes with the 0x47 sync byte. */
    private static byte[] tsSegment(int packets, int filler) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(packets * 188);
        for (int packet = 0; packet < packets; packet++) {
            out.write(0x47);
            for (int i = 1; i < 188; i++) {
                out.write((filler + packet + i) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    private static byte[] readAll(File file) throws IOException {
        return Files.readAllBytes(file.toPath());
    }

    private static int fileCount(File dir, boolean excludePart) {
        File[] files = dir.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (File file : files) {
            if (excludePart && file.getName().endsWith(".part")) continue;
            count++;
        }
        return count;
    }

    private static final class RecordingListener implements HlsStreamRecorder.Listener {
        File target;
        AudioContainer container;
        String contentType;
        volatile long lastBytes;
        boolean complete;
        long bytes;
        String message;
        final CountDownLatch finished = new CountDownLatch(1);

        @Override
        public void onTarget(File audioFile, AudioContainer container, String contentType) {
            this.target = audioFile;
            this.container = container;
            this.contentType = contentType;
        }

        @Override
        public void onProgress(long bytesWritten) {
            lastBytes = bytesWritten;
        }

        @Override
        public void onFinished(boolean complete, long bytes, String message) {
            this.complete = complete;
            this.bytes = bytes;
            this.message = message;
            finished.countDown();
        }
    }

    @Test
    void recordsEndedTsPlaylistIntoOneFile() throws Exception {
        byte[] a = tsSegment(4, 1);
        byte[] b = tsSegment(4, 2);
        byte[] c = tsSegment(4, 3);
        servePlaylist("/media.m3u8",
            "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:10\n#EXT-X-MEDIA-SEQUENCE:5\n" +
            "#EXTINF:9.0,\n/seg-a.ts\n#EXTINF:9.0,\n/seg-b.ts\n#EXTINF:9.0,\n/seg-c.ts\n#EXT-X-ENDLIST\n");
        serve("/seg-a.ts", a, "video/mp2ts");
        serve("/seg-b.ts", b, "video/mp2ts");
        serve("/seg-c.ts", c, "video/mp2ts");

        RecordingListener listener = new RecordingListener();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/media.m3u8";
        HlsStreamRecorder.start(new OkHttpClient(), url, recordingsDir, "Hls Show", listener);
        assertTrue(listener.finished.await(20, TimeUnit.SECONDS), "recorder must finish");
        assertTrue(listener.complete, "ended playlist records completely: " + listener.message);
        assertEquals(AudioContainer.MPEG_TS, listener.container);
        assertEquals(1, fileCount(recordingsDir, true));
        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        expected.write(a);
        expected.write(b);
        expected.write(c);
        assertEquals(expected.size(), readAll(listener.target).length);
        assertEquals(expected.size(), listener.bytes);

        // An ended playlist is downloaded in one pass and finishes cleanly.
        long playlistFetches = 0;
        synchronized (servedPaths) {
            for (String path : servedPaths) {
                if (path.equals("/media.m3u8")) playlistFetches++;
            }
        }
        assertTrue(playlistFetches >= 1, "playlist must have been fetched, got " + playlistFetches);
    }

    @Test
    void resolvesMasterPlaylistAndRecordsFmp4WithInitSegment() throws Exception {
        byte[] init = "ftypisom".getBytes(StandardCharsets.US_ASCII);
        byte[] f1 = "moofone".getBytes(StandardCharsets.US_ASCII);
        byte[] f2 = "mooftwo".getBytes(StandardCharsets.US_ASCII);
        servePlaylist("/master.m3u8",
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=128000,CODECS=\"mp4a.40.2\"\n/variant/lo.m3u8\n" +
            "#EXT-X-STREAM-INF:BANDWIDTH=320000\n/variant/hi.m3u8\n");
        servePlaylist("/variant/hi.m3u8",
            "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:100\n" +
            "#EXT-X-MAP:URI=\"/init.mp4\"\n" +
            "#EXTINF:5.5,\n/f1.mp4\n#EXTINF:5.5,\n/f2.mp4\n#EXT-X-ENDLIST\n");
        serve("/init.mp4", init, "video/mp4");
        serve("/f1.mp4", f1, "video/mp4");
        serve("/f2.mp4", f2, "video/mp4");

        RecordingListener listener = new RecordingListener();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/master.m3u8";
        HlsStreamRecorder.start(new OkHttpClient(), url, recordingsDir, "Hls Fmp4", listener);
        assertTrue(listener.finished.await(20, TimeUnit.SECONDS), "recorder must finish");
        assertTrue(listener.complete, "ended fMP4 playlist records completely: " + listener.message);
        synchronized (servedPaths) {
            assertFalse(servedPaths.contains("/variant/lo.m3u8"));
            assertTrue(servedPaths.contains("/variant/hi.m3u8"));
            assertTrue(servedPaths.contains("/init.mp4"), "init segment must have been requested");
            assertTrue(servedPaths.contains("/f1.mp4"));
            assertTrue(servedPaths.contains("/f2.mp4"));
        }
        assertEquals(AudioContainer.MP4, listener.container);
        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        expected.write(init);
        expected.write(f1);
        expected.write(f2);
        byte[] wanted = expected.toByteArray();
        byte[] recordedBytes = readAll(listener.target);
        assertEquals(wanted.length, recordedBytes.length, "file length: expected init+f1+f2");
        int firstDiff = -1;
        for (int i = 0; i < Math.min(wanted.length, recordedBytes.length); i++) {
            if (wanted[i] != recordedBytes[i]) { firstDiff = i; break; }
        }
        assertTrue(firstDiff < 0, "recorded bytes differ at index " + firstDiff);
        assertTrue(listener.target.getName().endsWith(".m4a"));
    }

    @Test
    void followsLivePlaylistFromTheLiveEdge() throws Exception {
        byte[] a = tsSegment(2, 10);
        byte[] b = tsSegment(2, 20);
        byte[] c = tsSegment(2, 30);
        serve("/live-a.ts", a, "video/mp2ts");
        serve("/live-b.ts", b, "video/mp2ts");
        serve("/live-c.ts", c, "video/mp2ts");

        // The playlist grows by one segment per poll; the window slides with
        // a rising MEDIA-SEQUENCE exactly like a live CDN playlist.
        AtomicLong polls = new AtomicLong(0);
        server.createContext("/live.m3u8", (HttpExchange exchange) -> {
            long poll = polls.incrementAndGet();
            StringBuilder body = new StringBuilder();
            if (poll == 1L) {
                body.append("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:50\n");
                body.append("#EXTINF:2.0,\n/live-a.ts\n#EXTINF:2.0,\n/live-b.ts\n");
            } else if (poll == 2L) {
                body.append("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:51\n");
                body.append("#EXTINF:2.0,\n/live-b.ts\n#EXTINF:2.0,\n/live-c.ts\n");
            } else {
                body.append("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:52\n");
                body.append("#EXTINF:2.0,\n/live-c.ts\n#EXT-X-ENDLIST\n");
            }
            servedPaths.add(exchange.getRequestURI().getPath());
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/vnd.apple.mpegurl");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        RecordingListener listener = new RecordingListener();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/live.m3u8";
        HlsStreamRecorder.start(new OkHttpClient(), url, recordingsDir, "Hls Live", listener);
        assertTrue(listener.finished.await(30, TimeUnit.SECONDS), "recorder must finish");
        assertTrue(listener.complete, "live playlist ends cleanly: " + listener.message);
        assertEquals(AudioContainer.MPEG_TS, listener.container);
        byte[] recorded = readAll(listener.target);
        // The recording starts at the live edge (the newest listed segment, b)
        // and then follows every new segment; it never restarts a or b twice.
        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        expected.write(b);
        expected.write(c);
        byte[] wanted = expected.toByteArray();
        if (wanted.length != recorded.length) {
            assertEquals(wanted.length, recorded.length, "recorded length differs from b+c");
        }
        int firstDiff = -1;
        for (int i = 0; i < Math.min(wanted.length, recorded.length); i++) {
            if (wanted[i] != recorded[i]) { firstDiff = i; break; }
        }
        assertTrue(firstDiff < 0, "recorded bytes differ from b+c at index " + firstDiff
                + "; recorded=" + recorded.length + "B, expected=" + wanted.length + "B");
    }

    @Test
    void refusesEncryptedPlaylistWithoutWritingAFile() throws Exception {
        servePlaylist("/enc.m3u8",
            "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n" +
            "#EXTINF:9.0,\n/enc-a.ts\n#EXT-X-ENDLIST\n");
        RecordingListener listener = new RecordingListener();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/enc.m3u8";
        HlsStreamRecorder.start(new OkHttpClient(), url, recordingsDir, "Hls Enc", listener);
        assertTrue(listener.finished.await(20, TimeUnit.SECONDS), "recorder must finish");
        assertFalse(listener.complete);
        assertNull(listener.target);
        assertEquals(0L, listener.bytes);
        assertEquals(0, fileCount(recordingsDir, false), "no file may be left behind");
        assertTrue(listener.message.contains("encrypted"), "message: " + listener.message);
    }

    @Test
    void parserReadsMediaSequencesDiscontinuitiesAndRelativeUris() {
        HttpUrl base = HttpUrl.get("https://cdn.example.invalid/live/segments.m3u8");
        HlsPlaylist media = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:11\n" +
            "#EXT-X-MEDIA-SEQUENCE:1317674\n#EXT-X-DISCONTINUITY-SEQUENCE:139\n" +
            "#EXTINF:9.985,\nhttps://c90.example.invalid/cdn/?seg=1\n" +
            "#EXT-X-DISCONTINUITY\n#EXTINF:10.031,\ncdn/seg2.ts\n" +
            "#EXT-X-BYTERANGE:1234@0\n#EXTINF:9.985,\n/seg3.ts\n", base);
        assertFalse(media.master);
        assertFalse(media.encrypted);
        assertFalse(media.ended);
        assertEquals(11, media.targetDurationSeconds);
        assertEquals(1317674L, media.mediaSequence);
        assertEquals(3, media.segments.size());
        assertEquals(1317674L, media.segments.get(0).sequence);
        assertEquals(9.985, media.segments.get(0).durationSeconds, 0.0001);
        assertEquals("https://c90.example.invalid/cdn/?seg=1", media.segments.get(0).uri.toString());
        assertTrue(media.segments.get(1).afterDiscontinuity);
        assertEquals("https://cdn.example.invalid/live/cdn/seg2.ts", media.segments.get(1).uri.toString());
        assertEquals("https://cdn.example.invalid/seg3.ts", media.segments.get(2).uri.toString());
        assertEquals(1317676L, media.segments.get(2).sequence);

        HlsPlaylist master = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=128000,CODECS=\"mp4a.40.2\"\nlo.m3u8\n" +
            "#EXT-X-STREAM-INF:BANDWIDTH=320000,RESOLUTION=1280x720\nhi.m3u8\n", base);
        assertTrue(master.master);
        assertEquals(2, master.variants.size());
        assertEquals("https://cdn.example.invalid/live/lo.m3u8", master.variants.get(0).uri.toString());
        assertEquals(128000L, master.variants.get(0).bandwidthBitsPerSecond);
        assertEquals(320000L, master.variants.get(1).bandwidthBitsPerSecond);
        assertEquals("https://cdn.example.invalid/live/hi.m3u8", master.preferredVariantUri().toString());

        HlsPlaylist encrypted = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"https://key.example.invalid/k\"\n" +
            "#EXTINF:9.0,\n/x.ts\n", base);
        assertTrue(encrypted.encrypted);
        HlsPlaylist clear = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-KEY:METHOD=NONE\n#EXTINF:9.0,\n/x.ts\n#EXT-X-ENDLIST\n", base);
        assertFalse(clear.encrypted);
        assertTrue(clear.ended);

        // Quoted attribute values (EXT-X-MAP, CODECS) keep their inner content.
        HlsPlaylist withMap = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-MAP:URI=\"init/seg.mp4\",BYTERANGE=\"720@0\"\n#EXTINF:9.0,\n/x.ts\n", base);
        assertEquals("https://cdn.example.invalid/live/init/seg.mp4", withMap.initSegmentUri.toString());
        HlsPlaylist codecs = HlsPlaylist.parse(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=128000,CODECS=\"mp4a.40.2\"\nlo.m3u8\n", base);
        assertEquals(1, codecs.variants.size());
        assertEquals("https://cdn.example.invalid/live/lo.m3u8", codecs.variants.get(0).uri.toString());
    }
}
