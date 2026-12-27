/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/lastfm/LfmApiClient.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.UnsupportedEncodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.TreeMap;

import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * The Last.fm API.
 *
 * <p>The API needs a key and a secret, and every call has to be signed with
 * the MD5 sum of its parameters. The signing is a pure function, so it can be
 * checked in a unit test.</p>
 *
 * <p>The credentials are never written to the log and never leave the
 * device in a message that the user could see.</p>
 */
public class LfmApiClient {

    /** The endpoint of the Last.fm API. */
    public static final String API_BASE = "https://ws.audioscrobbler.com/2.0/";

    private final OkHttpClient httpClient;
    private final String apiKey;
    private final String apiSecret;
    private final String apiBase;

    public LfmApiClient(@NotNull OkHttpClient httpClient, @NotNull String apiKey, @NotNull String apiSecret) {
        this(httpClient, apiKey, apiSecret, API_BASE);
    }

    public LfmApiClient(@NotNull OkHttpClient httpClient, @NotNull String apiKey,
                        @NotNull String apiSecret, @NotNull String apiBase) {
        this.httpClient = httpClient;
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
        this.apiBase = apiBase;
    }

    /**
     * Signs the parameters of a call.
     *
     * <p>The parameters (excluding {@code format} and {@code callback}, per
     * the Last.fm API specification) are sorted by their name, concatenated
     * as {@code name + value}, and the secret is appended. The MD5 sum of
     * that string is the signature.</p>
     */
    @NotNull
    public static String sign(@NotNull Map<String, String> parameters, @NotNull String apiSecret) {
        TreeMap<String, String> sorted = new TreeMap<>(parameters);
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            String key = entry.getKey();
            if ("format".equals(key) || "callback".equals(key)) {
                continue;
            }
            builder.append(key).append(entry.getValue());
        }
        builder.append(apiSecret);

        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(builder.toString().getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException | UnsupportedEncodingException e) {
            throw new IllegalStateException("MD5 is not available", e);
        }
    }

    /**
     * Asks for a session token.
     *
     * @return the token, or {@code null} when the call failed.
     */
    @Nullable
    public String getToken() {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "auth.getToken");
        parameters.put("api_key", apiKey);
        parameters.put("format", "json");

        String result = call("GET", parameters, null);
        return readString(result, "token");
    }

    /**
     * Exchanges a token and the password of the user for a session key.
     *
     * @return the session key, or {@code null} when the call failed.
     */
    @Nullable
    public String getSession(@NotNull String token, @NotNull String username, @NotNull String password) {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "auth.getSession");
        parameters.put("api_key", apiKey);
        parameters.put("token", token);
        parameters.put("username", username);
        parameters.put("password", password);
        parameters.put("format", "json");

        String result = call("GET", parameters, null);
        return readString(result, "key");
    }

    /**
     * Exchanges the user name and the password of the user for a session key.
     *
     * <p>This is the {@code auth.getMobileSession} method, which is meant for
     * mobile applications that ask the user for their password. The password
     * is only used for this call and is never stored.</p>
     *
     * @return the session key, or {@code null} when the call failed.
     */
    @Nullable
    public String getMobileSession(@NotNull String username, @NotNull String password) {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "auth.getMobileSession");
        parameters.put("api_key", apiKey);
        parameters.put("username", username);
        parameters.put("password", password);
        parameters.put("format", "json");

        String result = call("POST", parameters, null);
        return readString(result, "key");
    }

    /**
     * Scrobbles a track.
     *
     * @param timestamp the time the track started, in seconds.
     * @param duration  the length of the track in seconds, or 0 when unknown.
     * @return true when the track was accepted.
     */
    public boolean scrobble(@NotNull String sessionKey, @NotNull String artist, @NotNull String track,
                            @Nullable String album, long timestamp, int duration) {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "track.scrobble");
        parameters.put("api_key", apiKey);
        parameters.put("sk", sessionKey);
        parameters.put("artist", artist);
        parameters.put("track", track);
        parameters.put("timestamp", String.valueOf(timestamp));
        parameters.put("format", "json");
        if (album != null && !album.trim().isEmpty()) {
            parameters.put("album", album);
        }
        if (duration > 0) {
            parameters.put("duration", String.valueOf(duration));
        }

        String result = call("POST", parameters, null);
        return result != null && result.contains("\"scrobbles\"");
    }

    /**
     * Tells Last.fm which track is playing right now.
     *
     * <p>This does not count towards the scrobbles of the user, it only
     * makes the track show up in the "now playing" list.</p>
     *
     * @return true when the track was accepted.
     */
    public boolean updateNowPlaying(@NotNull String sessionKey, @NotNull String artist, @NotNull String track,
                                    @Nullable String album, long timestamp, int duration) {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("method", "track.updateNowPlaying");
        parameters.put("api_key", apiKey);
        parameters.put("sk", sessionKey);
        parameters.put("artist", artist);
        parameters.put("track", track);
        parameters.put("timestamp", String.valueOf(timestamp));
        parameters.put("format", "json");
        if (album != null && !album.trim().isEmpty()) {
            parameters.put("album", album);
        }
        if (duration > 0) {
            parameters.put("duration", String.valueOf(duration));
        }

        String result = call("POST", parameters, null);
        return result != null && result.contains("\"nowplaying\"");
    }

    /**
     * Performs a call and returns the raw answer.
     *
     * @return the answer, or {@code null} when the call failed.
     */
    @Nullable
    private String call(@NotNull String method, @NotNull Map<String, String> parameters, @Nullable byte[] body) {
        String signature = sign(parameters, apiSecret);

        HttpUrl base = HttpUrl.parse(apiBase);
        if (base == null) {
            return null;
        }
        Request request;
        if ("POST".equals(method)) {
            if (body != null) {
                HttpUrl.Builder builder = base.newBuilder();
                for (Map.Entry<String, String> entry : parameters.entrySet()) {
                    builder.addQueryParameter(entry.getKey(), entry.getValue());
                }
                builder.addQueryParameter("api_sig", signature);
                request = new Request.Builder()
                        .url(builder.build())
                        .post(RequestBody.create(null, body))
                        .build();
            } else {
                FormBody.Builder form = new FormBody.Builder();
                for (Map.Entry<String, String> entry : parameters.entrySet()) {
                    form.add(entry.getKey(), entry.getValue());
                }
                form.add("api_sig", signature);
                request = new Request.Builder()
                        .url(base)
                        .post(form.build())
                        .build();
            }
        } else {
            HttpUrl.Builder builder = base.newBuilder();
            for (Map.Entry<String, String> entry : parameters.entrySet()) {
                builder.addQueryParameter(entry.getKey(), entry.getValue());
            }
            builder.addQueryParameter("api_sig", signature);
            request = new Request.Builder().url(builder.build()).get().build();
        }

        Response response = null;
        try {
            response = httpClient.newCall(request).execute();
            if (!response.isSuccessful() || response.body() == null) {
                // The status is logged, the answer is not - it can carry the
                // session key.
                return null;
            }
            return response.body().string();
        } catch (Exception e) {
            return null;
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    /**
     * Reads a string value out of a JSON answer.
     */
    @Nullable
    private static String readString(@Nullable String json, @NotNull String key) {
        if (json == null) {
            return null;
        }
        try {
            org.json.JSONObject object = new org.json.JSONObject(json);
            org.json.JSONObject session = object.optJSONObject("session");
            if (session != null) {
                String value = session.optString(key, "");
                return value.isEmpty() ? null : value;
            }
            String value = object.optString(key, "");
            return value.isEmpty() ? null : value;
        } catch (Exception e) {
            return null;
        }
    }
}
