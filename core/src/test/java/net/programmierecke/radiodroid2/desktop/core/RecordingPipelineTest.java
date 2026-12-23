package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import net.programmierecke.radiodroid2.recording.AudioContainer;
import net.programmierecke.radiodroid2.recording.CueSheetReader;
import net.programmierecke.radiodroid2.recording.RecordingFileNaming;
import net.programmierecke.radiodroid2.recording.RecordingSideCar;
import net.programmierecke.radiodroid2.recording.RecordingTimeline;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecordingPipelineTest {

    @TempDir
    Path tempDir;

    @Test
    void namingTimelineAndCueSheetRoundTrip() {
        String name = RecordingFileNaming.buildName("Radio: One", "Artist/Name", "Title?*", 1700000000000L);
        assertFalse(name.contains(":"));
        assertFalse(name.contains("/"));
        assertFalse(name.contains("?"));
        assertTrue(name.contains("Artist_Name - Title__"));
        assertTrue(name.contains("(2023-11-14_"));
        String program = RecordingFileNaming.buildNameOfAProgram("Morning Show", "Artist", "Song", 1700000000000L);
        assertTrue(program.startsWith("Morning Show - Artist - Song ("));

        RecordingTimeline timeline = new RecordingTimeline();
        assertTrue(timeline.add(0L, "Artist A", "Song A"));
        assertFalse(timeline.add(30_000L, "Artist A", "Song A"), "repeated metadata is not a new song");
        assertFalse(timeline.add(40_000L, "Artist A", ""), "title is required");
        assertTrue(timeline.add(180_000L, "Artist B", "Song B"));
        assertEquals(2, timeline.size());
        assertEquals("Song A", timeline.entryAt(20_000L).title);
        assertEquals("Artist B", timeline.entryAt(200_000L).artist);
        String cue = timeline.toCueSheet("show.mp3");
        assertTrue(cue.contains("FILE \"show.mp3\" WAVE"));
        assertTrue(cue.contains("TRACK 01 AUDIO"));
        assertTrue(cue.contains("TITLE \"Song A\""));
        assertTrue(cue.contains("PERFORMER \"Artist A\""));
        assertTrue(cue.contains("INDEX 01 00:00:00"));
        assertTrue(cue.contains("INDEX 01 03:00:00"));
        assertEquals("show.mp3", CueSheetReader.theNameOfTheFile(cue));

        RecordingTimeline read = CueSheetReader.read(cue);
        assertEquals(2, read.size());
        assertEquals("Song A", read.getEntries().get(0).title);
        assertEquals("Artist B", read.getEntries().get(1).artist);
        assertEquals(180_000L, read.getEntries().get(1).offsetMillis);
        assertEquals("show.mp3.cue.txt", RecordingSideCar.fileNameFor("show.mp3"));
    }

    @Test
    void downloadsRealAudioBytesAndDetectsContainerFromLocalStream() throws Exception {
        byte[] frame = new byte[417];
        for (int i = 0; i < frame.length; i++) frame[i] = (byte) (i % 7);
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xFB;
        frame[2] = (byte) 0x90;
        frame[3] = (byte) 0x64;
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(
                new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/stream", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "audio/mpeg");
            exchange.sendResponseHeaders(200, 0);
            try (var out = exchange.getResponseBody()) {
                for (int i = 0; i < 12; i++) {
                    out.write(frame);
                    out.flush();
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
        });
        server.start();
        try {
            File dir = tempDir.resolve("recordings").toFile();
            CountDownLatch finished = new CountDownLatch(1);
            AtomicReference<File> target = new AtomicReference<>();
            AtomicReference<AudioContainer> container = new AtomicReference<>();
            AtomicBoolean complete = new AtomicBoolean(false);
            AtomicReference<Long> bytes = new AtomicReference<>(0L);
            StreamRecorder.Listener listener = new StreamRecorder.Listener() {
                @Override
                public void onTarget(File audioFile, AudioContainer c, String contentType) {
                    target.set(audioFile);
                    container.set(c);
                }

                @Override
                public void onProgress(long bytesWritten) {
                }

                @Override
                public void onFinished(boolean c, long total, String message) {
                    complete.set(c);
                    bytes.set(total);
                    finished.countDown();
                }
            };
            String base = RecordingFileNaming.buildName("Unit Test FM", "Artist", "Track", System.currentTimeMillis());
            StreamRecorder.start(new OkHttpClient(), "http://127.0.0.1:" + server.getAddress().getPort() + "/stream",
                    dir, base, "MP3", listener);
            assertTrue(finished.await(10, TimeUnit.SECONDS), "recorder should finish");
            assertNotNull(target.get());
            assertEquals("mp3", container.get().getExtension());
            assertTrue(target.get().getName().endsWith(".mp3"));
            assertTrue(complete.get());
            assertTrue(bytes.get() > 4000L);
            assertEquals(bytes.get().longValue(), target.get().length());
            byte[] saved = Files.readAllBytes(target.get().toPath());
            assertEquals((byte) 0xFF, saved[0]);
            assertEquals((byte) 0xFB, saved[1]);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void stopKeepsPartialFileAsIncomplete() throws Exception {
        byte[] frame = new byte[417];
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xF1;
        frame[2] = (byte) 0x50;
        AtomicBoolean serverStopped = new AtomicBoolean(false);
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(
                new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/endless", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "audio/aac");
            exchange.sendResponseHeaders(200, 0);
            try (var out = exchange.getResponseBody()) {
                while (!serverStopped.get() && !Thread.currentThread().isInterrupted()) {
                    out.write(frame);
                    out.flush();
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
        });
        server.start();
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build();
        try {
            File dir = tempDir.resolve("rec2").toFile();
            CountDownLatch targetReady = new CountDownLatch(1);
            CountDownLatch finished = new CountDownLatch(1);
            AtomicReference<File> target = new AtomicReference<>();
            AtomicReference<AudioContainer> container = new AtomicReference<>();
            AtomicBoolean complete = new AtomicBoolean(true);
            AtomicReference<String> message = new AtomicReference<>("");
            StreamRecorder.Listener listener = new StreamRecorder.Listener() {
                @Override
                public void onTarget(File audioFile, AudioContainer c, String contentType) {
                    target.set(audioFile);
                    container.set(c);
                    targetReady.countDown();
                }

                @Override
                public void onProgress(long bytesWritten) {
                }

                @Override
                public void onFinished(boolean c, long total, String m) {
                    complete.set(c);
                    message.set(m);
                    finished.countDown();
                }
            };
            StreamRecorder.Handle handle = StreamRecorder.start(client,
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/endless",
                    dir, "Partial Test", "AAC", listener);
            assertTrue(targetReady.await(5, TimeUnit.SECONDS));
            Thread.sleep(150);
            handle.stop();
            assertTrue(finished.await(5, TimeUnit.SECONDS));
            assertEquals("aac", container.get().getExtension());
            assertTrue(complete.get(), "a user stop keeps the saved recording");
            assertTrue(target.get().isFile());
            assertTrue(target.get().length() > 0);
            assertTrue(message.get().contains("Stopped"));
        } finally {
            serverStopped.set(true);
            server.stop(0);
            client.dispatcher().executorService().shutdown();
            client.connectionPool().evictAll();
        }
    }
}
