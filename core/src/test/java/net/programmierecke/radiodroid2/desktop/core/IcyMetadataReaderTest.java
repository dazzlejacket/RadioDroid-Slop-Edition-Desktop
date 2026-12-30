package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class IcyMetadataReaderTest {

    @Test
    void readsInBandIcyMetadataFromALiveHttpStream() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/stream", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "audio/mpeg");
            exchange.getResponseHeaders().add("icy-name", "Local Test Radio");
            exchange.getResponseHeaders().add("icy-br", "128");
            exchange.getResponseHeaders().add("icy-metaint", "8");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
                String metadata = "StreamTitle='Artist - Song';StreamUrl='https://example.invalid/song';";
                int blocks = (metadata.length() + 15) / 16;
                byte[] padded = new byte[blocks * 16];
                byte[] raw = metadata.getBytes(StandardCharsets.UTF_8);
                System.arraycopy(raw, 0, padded, 0, raw.length);
                out.write(blocks);
                out.write(padded);
                out.flush();
                Thread.sleep(300);
            } catch (Exception ignored) {
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            IcyMetadataReader reader = new IcyMetadataReader();
            CountDownLatch titleLatch = new CountDownLatch(1);
            AtomicReference<String> title = new AtomicReference<>("");
            AtomicReference<String> streamUrl = new AtomicReference<>("");
            AtomicReference<String> name = new AtomicReference<>("");
            reader.start("http://127.0.0.1:" + port + "/stream", new IcyMetadataReader.Listener() {
                @Override
                public void onConnected() {
                }

                @Override
                public void onStreamInfo(String icyName, String icyBitrate) {
                    name.set(icyName + "/" + icyBitrate);
                }

                @Override
                public void onStreamTitle(String streamTitle, String url) {
                    title.set(streamTitle);
                    streamUrl.set(url);
                    titleLatch.countDown();
                }

                @Override
                public void onEnded() {
                }

                @Override
                public void onError(String message) {
                }
            });
            assertTrue(titleLatch.await(5, TimeUnit.SECONDS), "ICY title should arrive");
            reader.stop();
            assertEquals("Artist - Song", title.get());
            assertEquals("https://example.invalid/song", streamUrl.get());
            // The title is fed through the ported normalizer like the backend does.
            MetadataPipeline pipeline = new MetadataPipeline();
            MetadataPipeline.Result result = pipeline.process(
                    "uuid", "Local Test Radio", title.get(), "", "",
                    net.programmierecke.radiodroid2.station.live.metadata.MetadataSource.STREAM,
                    1000L, 0L,
                    net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness.VERIFIED);
            assertEquals("Song", result.metadata.getSongTitle());
            assertEquals("Artist", result.metadata.getSongArtist());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void interactiveStopDoesNotWaitForAStuckMetadataSocket() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        CountDownLatch requestStarted = new CountDownLatch(1);
        server.createContext("/stuck", exchange -> {
            requestStarted.countDown();
            try {
                Thread.sleep(10_000L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            IcyMetadataReader reader = new IcyMetadataReader();
            reader.start("http://127.0.0.1:" + port + "/stuck", new IcyMetadataReader.Listener() {
                @Override public void onConnected() { }
                @Override public void onStreamInfo(String icyName, String icyBitrate) { }
                @Override public void onStreamTitle(String streamTitle, String streamUrl) { }
                @Override public void onEnded() { }
                @Override public void onError(String message) { }
            });
            assertTrue(requestStarted.await(3, TimeUnit.SECONDS), "the reader should reach the stuck stream");

            long began = System.nanoTime();
            reader.stopAsync();
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began);
            assertTrue(elapsedMillis < 500L,
                    "interactive playback control must not wait for the metadata socket: " + elapsedMillis + " ms");
        } finally {
            server.stop(0);
        }
    }
}
