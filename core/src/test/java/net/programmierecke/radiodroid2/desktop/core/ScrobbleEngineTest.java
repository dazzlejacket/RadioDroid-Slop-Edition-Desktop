package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

import org.junit.jupiter.api.Test;

/**
 * Exercises the real desktop scrobble coordinator on top of the ported
 * RadioDroid policy and API clients, using a local OkHttp interceptor in place
 * of the Last.fm and ListenBrainz servers. No real user account is contacted.
 */
class ScrobbleEngineTest {

    @Test
    void sendsNowPlayingAndScrobbleAfterMinimumListeningTime() throws Exception {
        List<String> requests = Collections.synchronizedList(new ArrayList<>());
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    String body = "";
                    if (request.body() != null) {
                        Buffer buffer = new Buffer();
                        request.body().writeTo(buffer);
                        body = buffer.readUtf8();
                    }
                    requests.add(request.method() + " " + request.url() + " " + body);
                    String payload;
                    if (request.url().encodedPath().contains("validate-token")) {
                        payload = "{\"valid\":true,\"user_name\":\"lbuser\"}";
                    } else {
                        payload = "{\"nowplaying\":{},\"scrobbles\":{\"scrobble\":{}},\"status\":\"ok\"}";
                    }
                    return new Response.Builder()
                            .request(request)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(payload, MediaType.parse("application/json")))
                            .build();
                })
                .build();

        List<ScrobbleEngine.ScrobbleEvent> events = Collections.synchronizedList(new ArrayList<>());
        ScrobbleEngine engine = new ScrobbleEngine(fake, events::add);
        engine.configure(new ScrobbleEngine.Config(
                true, "api-key", "api-secret", "session-key", "lfmuser",
                true, "lb-token", "lbuser", 3));
        assertTrue(engine.isLastFmConfigured());
        assertTrue(engine.isListenBrainzConfigured());

        long t0 = 1_700_000_000_000L;
        engine.onTrackChanged("Artist", "Title", "Album", "station-uuid", t0, t0);
        engine.onPlaybackChanged(true, t0);
        engine.tick(t0 + 500);
        engine.tick(t0 + 4_000);
        engine.tick(t0 + 4_500);

        waitFor(() -> events.size() >= 4, 10_000);
        waitFor(() -> events.stream().filter(e -> e.status.equals("accepted")).count() >= 4, 10_000);

        assertEquals(4, events.stream().filter(e -> e.status.equals("accepted")).count());
        assertTrue(events.stream().anyMatch(e -> e.service.equals("Last.fm") && e.action.equals("Now playing")));
        assertTrue(events.stream().anyMatch(e -> e.service.equals("Last.fm") && e.action.equals("Scrobble")));
        assertTrue(events.stream().anyMatch(e -> e.service.equals("ListenBrainz") && e.action.equals("Now playing")));
        assertTrue(events.stream().anyMatch(e -> e.service.equals("ListenBrainz") && e.action.equals("Scrobble")));

        synchronized (requests) {
            assertTrue(requests.stream().anyMatch(r -> r.contains("ws.audioscrobbler.com")
                    && r.contains("method=track.updateNowPlaying")));
            assertTrue(requests.stream().anyMatch(r -> r.contains("ws.audioscrobbler.com")
                    && r.contains("method=track.scrobble")));
            assertTrue(requests.stream().anyMatch(r -> r.contains("api.listenbrainz.org")
                    && r.contains("\"listen_type\":\"playing_now\"")));
            assertTrue(requests.stream().anyMatch(r -> r.contains("api.listenbrainz.org")
                    && r.contains("\"listen_type\":\"single\"")));
            // Signed Last.fm requests must carry the signature and session key.
            assertTrue(requests.stream().anyMatch(r -> r.contains("api_sig=")));
            assertTrue(requests.stream().anyMatch(r -> r.contains("sk=session-key")));
        }
        engine.shutdown();
    }

    @Test
    void doesNotScrobbleBeforeTheMinimumAndResetsOnPause() throws Exception {
        List<ScrobbleEngine.ScrobbleEvent> events = Collections.synchronizedList(new ArrayList<>());
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ResponseBody.create("{\"nowplaying\":{},\"scrobbles\":{}}",
                                MediaType.parse("application/json")))
                        .build())
                .build();
        ScrobbleEngine engine = new ScrobbleEngine(fake, events::add);
        engine.configure(new ScrobbleEngine.Config(
                true, "key", "secret", "session", "user",
                false, "", "", 10));
        long t0 = 1_700_000_000_000L;
        engine.onTrackChanged("Artist", "Title", "", "station", t0, t0);
        engine.onPlaybackChanged(true, t0);
        engine.tick(t0 + 6_000);
        engine.onPlaybackChanged(false, t0 + 6_000);
        engine.tick(t0 + 15_000);
        Thread.sleep(300);
        assertTrue(events.stream().noneMatch(e -> e.action.equals("Scrobble")),
                "paused playback must not reach the scrobble threshold");
        engine.shutdown();
    }

    private static void waitFor(BooleanSupplier condition, long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(50);
        }
        assertTrue(condition.getAsBoolean(), "condition was not met before timeout");
    }
}
