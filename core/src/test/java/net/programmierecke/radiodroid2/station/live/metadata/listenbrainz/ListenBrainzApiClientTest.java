package net.programmierecke.radiodroid2.station.live.metadata.listenbrainz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

class ListenBrainzApiClientTest {

    @Test
    void validateTokenStripsOptionalTokenPrefixAndReturnsUsername() {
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
                                    "{\"code\":200,\"message\":\"Token valid.\",\"user_name\":\"alice\",\"valid\":true}",
                                    MediaType.parse("application/json")))
                            .build();
                })
                .build();

        ListenBrainzApiClient client = new ListenBrainzApiClient(fake, "Token my-uuid-token");
        ListenBrainzApiClient.ValidationResult result = client.validateTokenDetailed();

        assertTrue(result.valid);
        assertEquals("alice", result.username);
        assertEquals("Token my-uuid-token", captured.get().header("Authorization"));
        assertTrue(captured.get().header("User-Agent").startsWith("RadioDroid"));
    }

    @Test
    void validateTokenReturnsFailureReasonWhenRejected() {
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ResponseBody.create(
                                "{\"code\":200,\"message\":\"Token invalid.\",\"valid\":false}",
                                MediaType.parse("application/json")))
                        .build())
                .build();

        ListenBrainzApiClient client = new ListenBrainzApiClient(fake, "bad-token");
        ListenBrainzApiClient.ValidationResult result = client.validateTokenDetailed();

        assertFalse(result.valid);
        assertEquals("Token invalid.", result.errorMessage);
    }
}
