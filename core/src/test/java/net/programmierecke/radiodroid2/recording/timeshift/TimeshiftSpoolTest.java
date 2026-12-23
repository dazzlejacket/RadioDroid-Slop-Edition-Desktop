package net.programmierecke.radiodroid2.recording.timeshift;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.programmierecke.radiodroid2.recording.AudioContainer;
import net.programmierecke.radiodroid2.recording.timeshift.TimeshiftSpool.Handle;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

class TimeshiftSpoolTest {

    private HttpServer server;
    private File spoolDir;
    private File clipDir;

    /** Serves a continuous MP3-shaped byte stream at whatever rate the test pushes. */
    private static final class StreamServer {
        final HttpServer server;
        private final Object lock = new Object();
        private OutputStream active;

        StreamServer(HttpServer server) {
            this.server = server;
        }

        void push(byte[] chunk) throws IOException {
            OutputStream out;
            synchronized (lock) {
                out = active;
            }
            if (out != null) {
                out.write(chunk);
                out.flush();
            }
        }

        boolean hasClient() {
            synchronized (lock) {
                return active != null;
            }
        }
    }

    private StreamServer stream;
    private final AtomicBoolean stopped = new AtomicBoolean(false);

    /**
     * A synthetic MP3 frame: 44.1 kHz, 128 kbit/s, layer III, 26 bytes of
     * payload -> 417-byte frames that AudioFrameTiming can index (a frame of
     * 128 kbit/s at 44.1 kHz lasts 1152/44100 s, the standard MP3 frame).
     */
    private static byte[] mp3Frame(int filler) {
        // MPEG-1 layer III, 44100 Hz, 128 kbit: header 0xFF 0xFB 0x90 0x00.
        int frameLength = 417; // 144 * 128000 / 44100 + padding
        byte[] frame = new byte[frameLength];
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xFB;
        frame[2] = (byte) 0x90;
        frame[3] = 0x00;
        for (int i = 4; i < frameLength; i++) {
            frame[i] = (byte) (filler + i);
        }
        return frame;
    }

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        spoolDir = Files.createTempDirectory("timeshift-spool-").toFile();
        clipDir = Files.createTempDirectory("timeshift-clips-").toFile();
        stream = new StreamServer(server);
        server.createContext("/live.mp3", (HttpExchange exchange) -> {
            exchange.getResponseHeaders().add("Content-Type", "audio/mpeg");
            exchange.sendResponseHeaders(200, 0);
            OutputStream body = exchange.getResponseBody();
            synchronized (stream.lock) {
                stream.active = body;
            }
            // The body stays open until the client disconnects; the test
            // pushes bytes through it.
            try {
                while (!stopped.get()) {
                    Thread.sleep(100);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        stopped.set(true);
        if (stream != null) {
            OutputStream out;
            synchronized (stream.lock) {
                out = stream.active;
                stream.active = null;
            }
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
        }
        server.stop(0);
        deleteRecursively(spoolDir);
        deleteRecursively(clipDir);
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        if (!file.delete()) file.deleteOnExit();
    }

    private static final class SpoolListener implements TimeshiftSpool.Listener {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch stoppedLatch = new CountDownLatch(1);
        final AtomicReference<AudioContainer> container = new AtomicReference<>(AudioContainer.UNKNOWN);
        volatile String stopMessage = "";

        @Override
        public void onSpoolStarted(AudioContainer container, String contentType) {
            this.container.set(container);
            started.countDown();
        }

        @Override
        public void onSpoolStopped(String message) {
            stopMessage = message;
            stoppedLatch.countDown();
        }
    }

    /** Pushes one second worth of MP3 frames (about 32 frames of 26.1 ms). */
    private static void pushOneSecond(StreamServer stream, int second) throws IOException {
        // 128 kbit/s = 16000 bytes per second; each frame is 417 bytes.
        int frames = 16000 / 417 + 1;
        for (int i = 0; i < frames; i++) {
            stream.push(mp3Frame(second * 100 + i));
        }
    }

    @Test
    void spoolsTheStreamAndSnapsAShortSnapshotToTheTail() throws Exception {
        SpoolListener listener = new SpoolListener();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/live.mp3";
        Handle handle = TimeshiftSpool.start(new OkHttpClient(), url, spoolDir, 5, listener);
        try {
            // Wait for the capture connection, then push three seconds.
            long deadline = System.currentTimeMillis() + 10_000;
            while (!stream.hasClient() && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            assertTrue(stream.hasClient(), "the spool must connect to the stream");
            pushOneSecond(stream, 1);
            pushOneSecond(stream, 2);
            pushOneSecond(stream, 3);
            assertTrue(listener.started.await(10, TimeUnit.SECONDS), "the spool must start");
            assertEquals(AudioContainer.MP3, listener.container.get());

            long deadline2 = System.currentTimeMillis() + 10_000;
            while (TimeshiftSpool.bufferedMillis(handle) < 2_500
                    && System.currentTimeMillis() < deadline2) {
                Thread.sleep(20);
            }
            long buffered = TimeshiftSpool.bufferedMillis(handle);
            assertTrue(buffered >= 2_500, "three seconds must be buffered, got " + buffered + "ms");

            // A rewind snapshot of the last second and a half.
            File snapshot = TimeshiftSpool.snapshot(handle, 1_500, clipDir, "Rewind clip");
            assertNotNull(snapshot, "the snapshot must be taken");
            byte[] bytes = Files.readAllBytes(snapshot.toPath());
            assertTrue(bytes.length > 4 * 400, "a 1.5 s MP3 snapshot holds several frames");
            // The first bytes must be a frame header, never a frame middle.
            assertEquals(0xFF, bytes[0] & 0xFF);
            assertEquals(0xFB, bytes[1] & 0xFF);

            // The tail bytes of the last two seconds exist for the pre-recording.
            byte[] tail = TimeshiftSpool.tailBytes(handle, 2_000);
            assertNotNull(tail);
            assertEquals(0xFF, tail[0] & 0xFF);

            // More than the buffer holds is refused, never half-copied.
            assertNull(TimeshiftSpool.snapshot(handle, buffered + 60_000, clipDir, "Too much"));
        } finally {
            handle.stop();
            assertTrue(listener.stoppedLatch.await(10, TimeUnit.SECONDS), "the spool must stop");
        }
        // The spool cleans its directory when it ends.
        long deadline3 = System.currentTimeMillis() + 2_000;
        while (spoolDir.listFiles() != null && spoolDir.listFiles().length > 0
                && System.currentTimeMillis() < deadline3) {
            Thread.sleep(20);
        }
        assertEquals(0, spoolDir.listFiles() == null ? 0 : spoolDir.listFiles().length,
                "the spool files must be removed");
    }

    @Test
    void preRecordingBytesStayBoundedAndFrameAligned() throws Exception {
        SpoolListener listener = new SpoolListener();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/live.mp3";
        Handle handle = TimeshiftSpool.start(new OkHttpClient(), url, spoolDir, 5, listener);
        try {
            long deadline = System.currentTimeMillis() + 10_000;
            while (!stream.hasClient() && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            for (int second = 1; second <= 3; second++) {
                pushOneSecond(stream, second);
            }
            assertTrue(listener.started.await(10, TimeUnit.SECONDS));
            long deadline2 = System.currentTimeMillis() + 10_000;
            while (TimeshiftSpool.bufferedMillis(handle) < 2_500
                    && System.currentTimeMillis() < deadline2) {
                Thread.sleep(20);
            }
            byte[] window = TimeshiftSpool.tailBytes(handle, 1_000);
            assertNotNull(window);
            assertEquals(0xFF, window[0] & 0xFF);
            // One second at 128 kbit/s is about 16 KiB; the window is bounded.
            assertTrue(window.length > 8_000 && window.length < 40_000,
                    "a one-second window is about 16 KiB, got " + window.length);
        } finally {
            handle.stop();
            assertTrue(listener.stoppedLatch.await(10, TimeUnit.SECONDS));
        }
    }
}
