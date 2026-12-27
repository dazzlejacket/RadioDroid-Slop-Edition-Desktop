package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Verifies Last.fm API signing and HTTP request encoding in {@link LfmApiClient}.
 */
class LfmApiClientTest {

    private static String md5(String text) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("MD5");
        byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder builder = new StringBuilder();
        for (byte b : bytes) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }

    private static String formValue(FormBody form, String name) {
        for (int i = 0; i < form.size(); i++) {
            if (name.equals(form.name(i))) {
                return form.value(i);
            }
        }
        return null;
    }

    @Test
    void signExcludesFormatAndCallbackParameters() throws Exception {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("api_key", "mykey");
        parameters.put("method", "auth.getMobileSession");
        parameters.put("username", "alice");
        parameters.put("password", "s3cr3t");
        parameters.put("format", "json");
        parameters.put("callback", "cb");

        String expected = md5("api_keymykeymethodauth.getMobileSessionpasswords3cr3tusernamealicesecret");
        assertEquals(expected, LfmApiClient.sign(parameters, "secret"));
    }

    @Test
    void getMobileSessionUsesPostFormBodyAndValidSignature() throws Exception {
        AtomicReference<Request> captured = new AtomicReference<>();
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    captured.set(chain.request());
                    return new Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(
                                    "{\"session\":{\"name\":\"alice\",\"key\":\"sk-123\"}}",
                                    MediaType.parse("application/json")))
                            .build();
                })
                .build();

        LfmApiClient client = new LfmApiClient(fake, "mykey", "secret");
        String sessionKey = client.getMobileSession("alice", "s3cr3t");

        assertEquals("sk-123", sessionKey);
        Request request = captured.get();
        assertEquals("POST", request.method());
        assertNull(request.url().query());
        assertTrue(request.body() instanceof FormBody);
        FormBody form = (FormBody) request.body();
        assertEquals("auth.getMobileSession", formValue(form, "method"));
        assertEquals("mykey", formValue(form, "api_key"));
        assertEquals("alice", formValue(form, "username"));
        assertEquals("s3cr3t", formValue(form, "password"));
        assertEquals("json", formValue(form, "format"));
        assertEquals(
                md5("api_keymykeymethodauth.getMobileSessionpasswords3cr3tusernamealicesecret"),
                formValue(form, "api_sig"));
    }

    @Test
    void scrobbleAndNowPlayingUsePostFormBody() throws Exception {
        AtomicReference<Request> captured = new AtomicReference<>();
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    captured.set(chain.request());
                    return new Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(
                                    "{\"nowplaying\":{},\"scrobbles\":{}}",
                                    MediaType.parse("application/json")))
                            .build();
                })
                .build();

        LfmApiClient client = new LfmApiClient(fake, "mykey", "secret");
        assertTrue(client.updateNowPlaying("sk-123", "Artist", "Track", null, 1700000000L, 0));
        assertEquals("POST", captured.get().method());
        assertTrue(captured.get().body() instanceof FormBody);
        FormBody npForm = (FormBody) captured.get().body();
        assertEquals("track.updateNowPlaying", formValue(npForm, "method"));
        assertEquals(
                md5("api_keymykeyartistArtistmethodtrack.updateNowPlayingsksk-123timestamp1700000000trackTracksecret"),
                formValue(npForm, "api_sig"));

        assertTrue(client.scrobble("sk-123", "Artist", "Track", "Album", 1700000000L, 180));
        assertEquals("POST", captured.get().method());
        assertTrue(captured.get().body() instanceof FormBody);
        FormBody scrobbleForm = (FormBody) captured.get().body();
        assertEquals("track.scrobble", formValue(scrobbleForm, "method"));
        assertEquals(
                md5("albumAlbumapi_keymykeyartistArtistduration180methodtrack.scrobblesksk-123timestamp1700000000trackTracksecret"),
                formValue(scrobbleForm, "api_sig"));
    }
}
