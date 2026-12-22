/*
 * Ported from RadioDroid (radiodroid-modern) importing/XtreamClient and
 * XtreamCredentials (GPL-3.0). Desktop tests against a local mock server.
 */
package net.programmierecke.radiodroid2.importing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

class XtreamClientTest {

    private HttpServer server;
    private final AtomicInteger authCalls = new AtomicInteger();

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/player_api.php", (exchange) -> {
            String query = exchange.getRequestURI().getQuery();
            boolean accountOk = query.contains("username=alice") && query.contains("password=s3cret");
            String response;
            if (query.contains("action=get_live_categories")) {
                response = "[{\"category_id\":\"7\",\"category_name\":\"Radio\"}," +
                        "{\"category_id\":\"8\",\"category_name\":\"Music\"}]";
            } else if (query.contains("action=get_live_streams")) {
                response = "[" +
                        "{\"stream_id\":\"42\",\"name\":\"Station One\",\"category_id\":\"7\"," +
                        "\"category_name\":\"\",\"container_extension\":\"ts\",\"bitrate\":128}," +
                        "{\"stream_id\":\"43\",\"name\":\"Station Two\",\"category_id\":\"8\"," +
                        "\"category_name\":\"\",\"container_extension\":\"m3u8\"}," +
                        "{\"stream_id\":\"44\",\"name\":\"Station Direct\",\"category_id\":\"7\"," +
                        "\"direct_source\":\"https://cdn.example.invalid/direct.m3u8\"}," +
                        "{\"no_id\":true,\"name\":\"Broken\"}" +
                        "]";
            } else {
                authCalls.incrementAndGet();
                if (accountOk) {
                    response = "{\"user_info\":{\"auth\":1,\"status\":\"Active\"," +
                            "\"allowed_output_formats\":[\"ts\",\"m3u8\"]}}";
                } else {
                    response = "{\"user_info\":{\"auth\":0,\"status\":\"Banned\"}}";
                }
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void normalizesTheAddressIntoOneShape() {
        assertEquals("http://panel.example.com:8080",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com:8080/get.php"));
        assertEquals("http://panel.example.com:8080",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com:8080/player_api.php"));
        assertEquals("http://panel.example.com:8080",
                XtreamCredentials.normalizeBaseUrl("http://panel.example.com:8080/"));
        assertEquals("http://panel.example.com:8080",
                XtreamCredentials.normalizeBaseUrl("panel.example.com:8080"));
        // A userinfo address is never accepted.
        assertEquals("", XtreamCredentials.normalizeBaseUrl("http://alice:secret@panel.example.com:8080"));
        assertEquals("", XtreamCredentials.normalizeBaseUrl("ftp://panel.example.com"));
        assertEquals("", XtreamCredentials.normalizeBaseUrl(null));
    }

    @Test
    void buildsTheLiveStreamUrlWithEncodedSegments() {
        XtreamCredentials credentials = new XtreamCredentials(
                "http://panel.example.com:8080", "alice", "s3cret");
        assertEquals("http://panel.example.com:8080/player_api.php", credentials.getPlayerApiUrl());
        assertEquals("http://panel.example.com:8080/live/alice/s3cret/42.ts",
                credentials.getLiveStreamUrl("42", "ts"));
        assertEquals("http://panel.example.com:8080/live/alice/s3cret/42.ts",
                credentials.getLiveStreamUrl("42", null));
        XtreamCredentials spaced = new XtreamCredentials(
                "http://panel.example.com:8080", "a b", "p w");
        assertEquals("http://panel.example.com:8080/live/a%20b/p%20w/1.ts",
                spaced.getLiveStreamUrl("1", "ts"));
    }

    @Test
    void authenticatesAndReadsTheCatalogue() throws Exception {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        XtreamClient client = new XtreamClient(
                XtreamClient.withTimeouts(new OkHttpClient()),
                new XtreamCredentials(base + "/get.php", "alice", "s3cret"));
        assertTrue(client.authenticate(), "the account must be accepted");
        assertEquals(1, authCalls.get());

        List<XtreamClient.Category> categories = client.getCategories();
        assertEquals(2, categories.size());
        assertEquals("Radio", categories.get(0).name);

        List<ImportStation> catalog = client.getLiveCatalog();
        assertEquals(3, catalog.size(), "a channel without a stream id is skipped");
        ImportStation first = catalog.get(0);
        assertEquals("Station One", first.name);
        assertEquals("Radio", first.group, "the category id is resolved into the category name");
        assertEquals(base + "/live/alice/s3cret/42.ts", first.streamUrl);
        assertFalse(first.hls);
        assertNotNull(first.stationUuid);
        assertEquals(XtreamIdentity.uuid(base, "42"), first.stationUuid,
                "the identity is the provider and the stream id");

        ImportStation second = catalog.get(1);
        assertTrue(second.hls, "an m3u8 container is HLS");
        assertTrue(second.streamUrl.endsWith("/43.m3u8"));

        ImportStation direct = catalog.get(2);
        assertEquals("https://cdn.example.invalid/direct.m3u8", direct.streamUrl,
                "a direct_source address wins over the built one");
        assertTrue(direct.hls);
    }

    @Test
    void aWrongAccountIsRefused() throws Exception {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        XtreamClient client = new XtreamClient(
                XtreamClient.withTimeouts(new OkHttpClient()),
                new XtreamCredentials(base, "alice", "wrong"));
        assertFalse(client.authenticate(), "a refused account is not an exception but a no");
    }

    @Test
    void anUnreachableServerIsANetworkException() {
        XtreamClient client = new XtreamClient(
                XtreamClient.withTimeouts(new OkHttpClient()),
                new XtreamCredentials("http://127.0.0.1:1", "alice", "s3cret"));
        try {
            client.authenticate();
            throw new AssertionError("the unreachable server must throw");
        } catch (IOException expected) {
            XtreamException kind = (XtreamException) expected;
            assertEquals(XtreamException.Kind.NETWORK, kind.kind);
        }
    }
}
