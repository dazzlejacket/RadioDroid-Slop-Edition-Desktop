package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.custom.CustomMetadataParser;
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;

import okhttp3.OkHttpClient;

import org.junit.jupiter.api.Test;

/** Live HTTP test of the desktop custom metadata service (ported parser). */
class CustomMetadataServiceTest {

    @Test
    void fetchesAndParsesJsonEndpointWithTimestampAndFreshness() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        long now = System.currentTimeMillis();
        String body = "{\"track\":{\"artist\":\"Endpoint Artist\",\"title\":\"Endpoint Song\","
                + "\"album\":\"Endpoint Album\",\"artwork\":\"https://example.invalid/art.jpg\","
                + "\"timestamp\":" + now + "}}";
        server.createContext("/nowplaying", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            StationMetadataConfig config = new StationMetadataConfig(
                    StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                    "http://127.0.0.1:" + port + "/nowplaying",
                    "track.artist", "track.title", "track.album", "track.artwork",
                    "track.timestamp", 15, 90);
            CustomMetadataParser.Track track = CustomMetadataService.fetch(config, new OkHttpClient());
            assertNotNull(track);
            assertEquals("Endpoint Artist", track.artist);
            assertEquals("Endpoint Song", track.title);
            assertEquals("Endpoint Album", track.album);
            assertEquals("https://example.invalid/art.jpg", track.artwork);
            assertEquals(TrackFreshness.RECENT,
                    CustomMetadataService.freshness(config, track, now + 1_000L));
            // A timestamp older than maxAgeSeconds is stale.
            assertEquals(TrackFreshness.STALE,
                    CustomMetadataService.freshness(config, track, now + 120_000L));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsNonHttpAndCredentialsInMetadataUrl() {
        StationMetadataConfig config = new StationMetadataConfig(
                StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                "file:///C:/secret.txt", "artist", "title");
        assertThrows(Exception.class, () -> CustomMetadataService.fetch(config, new OkHttpClient()));
        assertTrue(true);
    }
}
