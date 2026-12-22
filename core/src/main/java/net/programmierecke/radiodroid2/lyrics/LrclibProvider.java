/*
 * Ported from RadioDroid (radiodroid-modern) lyrics/LrclibProvider.java,
 * itself ported from xueshi86/RadioDroid (GPL-3.0).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the payload is read with org.json instead of Gson
 * (the JSON library of the desktop core); the endpoints, the strict
 * artist+title acceptance and the search scoring are unchanged.
 */
package net.programmierecke.radiodroid2.lyrics;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The LRCLIB lyrics provider.
 *
 * <p>LRCLIB is an open, key free lyrics API. The provider first asks for an
 * exact match and falls back to the search endpoint, but it only ever accepts
 * a candidate whose artist and title both match exactly - there is no fuzzy
 * fallback, because a wrong lyric is worse than no lyric.</p>
 */
public final class LrclibProvider {

    public static final String ID = "lrclib";
    public static final String DEFAULT_BASE_URL = "https://lrclib.net";

    private static final long MAX_BYTES = 2L * 1024 * 1024;

    private final OkHttpClient httpClient;
    private final String baseUrl;

    public LrclibProvider(@NotNull OkHttpClient httpClient, @Nullable String baseUrl) {
        this.httpClient = httpClient;
        this.baseUrl = (baseUrl == null || baseUrl.trim().isEmpty()) ? DEFAULT_BASE_URL : baseUrl.trim();
    }

    @NotNull
    public String getId() {
        return ID;
    }

    /**
     * Fetches the lyrics of one track.
     *
     * @throws IOException when the provider is unreachable or answers wrong
     */
    @Nullable
    public LyricsResult fetch(@NotNull String artist, @NotNull String track,
                              @Nullable Integer durationSeconds) throws IOException {
        String direct = requestBody(apiGetUrl(artist, track, durationSeconds), false);
        if (direct != null) {
            LrcLyrics lyrics = parseSingle(direct);
            if (hasContent(lyrics) && matches(lyrics, artist, track)) {
                return toResult(lyrics, artist, track);
            }
        }
        String search = requestBody(apiSearchUrl(artist, track), true);
        if (search == null) {
            return null;
        }
        List<LrcLyrics> candidates = parseList(search);
        LrcLyrics best = pickExact(candidates, artist, track, durationSeconds);
        return best == null ? null : toResult(best, artist, track);
    }

    /** A candidate is only accepted when artist and title both match. */
    private static boolean matches(@NotNull LrcLyrics lyrics, @NotNull String artist, @NotNull String track) {
        return LyricsMatcher.artistMatches(artist, lyrics.artistName)
                && LyricsMatcher.titleMatches(track, lyrics.trackName);
    }

    @Nullable
    private String requestBody(@Nullable HttpUrl url, boolean list) throws IOException {
        if (url == null) {
            return null;
        }
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (response.code() == 404) {
                return null;
            }
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("LRCLIB " + (list ? "search" : "get")
                        + " failed: HTTP " + response.code());
            }
            ResponseBody body = response.body();
            if (body.contentLength() > MAX_BYTES) {
                throw new IOException("LRCLIB payload too large");
            }
            return body.string();
        }
    }

    @Nullable
    private static LrcLyrics parseSingle(String body) {
        try {
            JSONObject object = new JSONObject(body);
            if (object.has("status") && object.has("message")) {
                // LRCLIB answers a failed get with {"status":404,...} - handled.
                return null;
            }
            return fromJson(object);
        } catch (Exception invalid) {
            return null;
        }
    }

    @NotNull
    private static List<LrcLyrics> parseList(String body) {
        List<LrcLyrics> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(body);
            for (int i = 0; i < array.length(); i++) {
                LrcLyrics parsed = fromJson(array.optJSONObject(i));
                if (parsed != null) {
                    result.add(parsed);
                }
            }
        } catch (Exception ignored) {
            // A broken search answer yields an empty list, not a crash.
        }
        return result;
    }

    @Nullable
    private static LrcLyrics fromJson(@Nullable JSONObject object) {
        if (object == null) {
            return null;
        }
        LrcLyrics lyrics = new LrcLyrics();
        lyrics.trackName = object.optString("trackName", "");
        lyrics.artistName = object.optString("artistName", "");
        lyrics.albumName = object.optString("albumName", "");
        lyrics.duration = object.has("duration") && !object.isNull("duration")
                ? object.optLong("duration") : null;
        lyrics.instrumental = object.optBoolean("instrumental", false);
        lyrics.plainLyrics = object.optString("plainLyrics", "");
        lyrics.syncedLyrics = object.optString("syncedLyrics", "");
        return lyrics;
    }

    private static final class LrcLyrics {
        String trackName;
        String artistName;
        String albumName;
        Long duration;
        boolean instrumental;
        String plainLyrics;
        String syncedLyrics;
    }

    @Nullable
    private HttpUrl apiGetUrl(@NotNull String artist, @NotNull String track,
                              @Nullable Integer durationSeconds) {
        HttpUrl base = baseHttpUrl();
        if (base == null) {
            return null;
        }
        HttpUrl.Builder builder = base.newBuilder()
                .addPathSegments("api/get")
                .addQueryParameter("artist_name", artist)
                .addQueryParameter("track_name", track);
        if (durationSeconds != null) {
            builder.addQueryParameter("duration", String.valueOf(durationSeconds));
        }
        return builder.build();
    }

    @Nullable
    private HttpUrl apiSearchUrl(@NotNull String artist, @NotNull String track) {
        HttpUrl base = baseHttpUrl();
        if (base == null) {
            return null;
        }
        HttpUrl.Builder builder = base.newBuilder()
                .addPathSegments("api/search")
                .addQueryParameter("track_name", track);
        if (!artist.trim().isEmpty()) {
            builder.addQueryParameter("artist_name", artist);
        }
        return builder.build();
    }

    @Nullable
    private HttpUrl baseHttpUrl() {
        String normalized = baseUrl;
        if (!normalized.contains("://")) {
            normalized = "https://" + normalized;
        }
        return HttpUrl.parse(normalized);
    }

    private static boolean hasContent(@Nullable LrcLyrics lyrics) {
        return lyrics != null && (lyrics.instrumental
                || !isEmpty(lyrics.plainLyrics)
                || !isEmpty(lyrics.syncedLyrics));
    }

    @Nullable
    private static LrcLyrics pickExact(@Nullable List<LrcLyrics> candidates, @NotNull String artist,
                                       @NotNull String track, @Nullable Integer durationSeconds) {
        if (candidates == null) {
            return null;
        }
        LrcLyrics best = null;
        long bestScore = Long.MIN_VALUE;
        for (LrcLyrics candidate : candidates) {
            if (candidate == null || !hasContent(candidate) || !matches(candidate, artist, track)) {
                // Anything that is not an exact match is discarded.
                continue;
            }
            long score = 0;
            if (!isEmpty(candidate.syncedLyrics)) {
                score += 100;
            }
            if (durationSeconds != null && candidate.duration != null) {
                long diff = Math.abs(candidate.duration - durationSeconds);
                score += Math.max(0, 50 - diff);
            }
            if (best == null || score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    @NotNull
    private static LyricsResult toResult(@NotNull LrcLyrics lyrics, @NotNull String requestedArtist,
                                         @NotNull String requestedTrack) {
        return new LyricsResult(
                isEmpty(lyrics.artistName) ? requestedArtist : lyrics.artistName,
                isEmpty(lyrics.trackName) ? requestedTrack : lyrics.trackName,
                isEmpty(lyrics.albumName) ? null : lyrics.albumName,
                isEmpty(lyrics.plainLyrics) ? null : lyrics.plainLyrics,
                isEmpty(lyrics.syncedLyrics) ? null : lyrics.syncedLyrics,
                lyrics.instrumental,
                ID);
    }

    private static boolean isEmpty(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
