/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/listenbrainz/ListenBrainzApiClient.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.listenbrainz;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.BuildConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The ListenBrainz submit-listens API.
 *
 * <p>A scrobble carries the moment the track started in {@code listened_at}
 * (Unix seconds), which is the timestamp ListenBrainz stores. The "now
 * playing" call is separate and does not count as a listen. The response is
 * read to distinguish an accepted listen from an error, and the token is never
 * logged.</p>
 */
public class ListenBrainzApiClient {
    public static final String DEFAULT_BASE = ListenBrainzSettings.DEFAULT_API_BASE;

    private final OkHttpClient httpClient;
    private final String token;
    private final String baseUrl;

    public ListenBrainzApiClient(@NotNull OkHttpClient httpClient, @NotNull String token) {
        this(httpClient, token, DEFAULT_BASE);
    }

    public ListenBrainzApiClient(@NotNull OkHttpClient httpClient, @NotNull String token,
                                 @NotNull String baseUrl) {
        this.httpClient = httpClient;
        this.token = token == null ? "" : token.trim();
        String normalized = baseUrl == null ? DEFAULT_BASE : baseUrl.trim();
        this.baseUrl = normalized.endsWith("/") ? normalized : normalized + "/";
    }

    /**
     * The JSON body of one submitted listen.
     */
    @NotNull
    public static JSONObject singlePayload(@NotNull String artist, @NotNull String title,
                                           @Nullable String album, long listenedAtSeconds)
            throws Exception {
        JSONObject metadata = trackMetadata(artist, title, album);
        JSONObject listen = new JSONObject().put("listened_at", listenedAtSeconds)
                .put("track_metadata", metadata);
        return new JSONObject().put("listen_type", "single")
                .put("payload", new JSONArray().put(listen));
    }

    /**
     * The JSON body of a "playing now" notification.
     */
    @NotNull
    public static JSONObject playingNowPayload(@NotNull String artist, @NotNull String title,
                                               @Nullable String album) throws Exception {
        JSONObject listen = new JSONObject().put("track_metadata", trackMetadata(artist, title, album));
        return new JSONObject().put("listen_type", "playing_now")
                .put("payload", new JSONArray().put(listen));
    }

    private static JSONObject trackMetadata(String artist, String title, @Nullable String album)
            throws Exception {
        JSONObject metadata = new JSONObject()
                .put("artist_name", artist == null ? "" : artist.trim())
                .put("track_name", title == null ? "" : title.trim());
        if (album != null && !album.trim().isEmpty()) {
            metadata.put("release_name", album.trim());
        }
        JSONObject additional = new JSONObject()
                .put("submission_client", "RadioDroid")
                .put("media_player", "RadioDroid");
        if (BuildConfig.VERSION_NAME != null && !BuildConfig.VERSION_NAME.isEmpty()) {
            additional.put("submission_client_version", BuildConfig.VERSION_NAME);
        }
        metadata.put("additional_info", additional);
        return metadata;
    }

    /** Submits one finished listen. Returns true only when ListenBrainz accepted it. */
    public boolean submitSingle(@NotNull String artist, @NotNull String title,
                                @Nullable String album, long listenedAtSeconds) {
        if (token.isEmpty() || artist.trim().isEmpty() || title.trim().isEmpty()
                || listenedAtSeconds <= 0) {
            return false;
        }
        try {
            return post("submit-listens", singlePayload(artist, title, album, listenedAtSeconds));
        } catch (Exception failure) {
            return false;
        }
    }

    /** Sends the "playing now" state. */
    public boolean submitPlayingNow(@NotNull String artist, @NotNull String title,
                                    @Nullable String album) {
        if (token.isEmpty() || artist.trim().isEmpty() || title.trim().isEmpty()) {
            return false;
        }
        try {
            return post("submit-listens", playingNowPayload(artist, title, album));
        } catch (Exception failure) {
            return false;
        }
    }

    /** Behind the scenes the endpoint uses the token of the user; this validates it. */
    public boolean validateToken() {
        if (token.isEmpty()) {
            return false;
        }
        HttpUrl url = HttpUrl.parse(baseUrl + "validate-token");
        if (url == null || !"https".equalsIgnoreCase(url.scheme())
                && !"http".equalsIgnoreCase(url.scheme())) {
            return false;
        }
        Request request = new Request.Builder().url(url)
                .header("Authorization", "Token " + token)
                .header("Accept", "application/json")
                .get().build();
        Response response = null;
        try {
            response = httpClient.newCall(request).execute();
            if (!response.isSuccessful() || response.body() == null) {
                return false;
            }
            JSONObject answer = new JSONObject(response.peekBody(64 * 1024).string());
            return answer.optBoolean("valid", false) && answer.optBoolean("user_name", true);
        } catch (Exception failure) {
            return false;
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    private boolean post(String path, JSONObject payload) {
        HttpUrl url = HttpUrl.parse(baseUrl + path);
        boolean localTest = BuildConfig.DEBUG && ("http".equalsIgnoreCase(url == null ? "" : url.scheme()));
        if (url == null || (!"https".equalsIgnoreCase(url.scheme()) && !localTest)) {
            return false;
        }
        Request request = new Request.Builder().url(url)
                .header("Authorization", "Token " + token)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(RequestBody.create(payload.toString(),
                        MediaType.parse("application/json; charset=utf-8")))
                .build();
        Response response = null;
        try {
            response = httpClient.newCall(request).execute();
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return false;
            }
            String answer = body.string();
            if (answer.trim().isEmpty()) {
                return false;
            }
            JSONObject object = new JSONObject(answer);
            return "ok".equalsIgnoreCase(object.optString("status", ""));
        } catch (Exception failure) {
            return false;
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }
}
