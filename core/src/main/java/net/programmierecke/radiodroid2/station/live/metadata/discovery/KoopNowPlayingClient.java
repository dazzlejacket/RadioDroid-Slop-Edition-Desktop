package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.archives.koop.KoopArchiveJson;
import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;
import net.programmierecke.radiodroid2.station.live.metadata.ShowTitleGuard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Station-specific live metadata adapter for KOOP Radio (91.7 FM Austin).
 *
 * <p>KOOP's Icecast stream sends an empty {@code StreamTitle=''}. Authoritative
 * live tracks and live show/host schedules are published via KOOP's official
 * Dubbletrack embed API ({@code koop.org/archives/} ->
 * {@code dubbletrack.com/api/public/v1/launch} ->
 * {@code station-data.dubbletrack.com/api/public/v1/stations/{id}/tracks} and
 * {@code /airings?include=show}).</p>
 */
public final class KoopNowPlayingClient {

    static final String ARCHIVE_PAGE = "https://koop.org/archives/";
    static final String LAUNCH_URL = "https://dubbletrack.com/api/public/v1/launch";
    static final String STATION_API = "https://station-data.dubbletrack.com/api/public/v1";
    static final long TRACK_GRACE_MS = 90_000L;
    static final long DEFAULT_TRACK_LEASE_MS = 6 * 60 * 1000L;

    public static final class LiveState {
        @Nullable public final DiscoveryTrack track;
        @NotNull public final String showName;
        @NotNull public final String hostName;
        public final boolean authoritativeAirbreak;

        public LiveState(@Nullable DiscoveryTrack track,
                         @NotNull String showName,
                         @NotNull String hostName,
                         boolean authoritativeAirbreak) {
            this.track = track;
            this.showName = showName;
            this.hostName = hostName;
            this.authoritativeAirbreak = authoritativeAirbreak;
        }
    }

    private String publicKey;
    private String stationId;
    private String accessToken;
    private long tokenExpiresAtMs;

    public synchronized void reset() {
        accessToken = null;
        tokenExpiresAtMs = 0L;
    }

    @Nullable
    public LiveState fetchLive(@NotNull OkHttpClient client, long nowMs) {
        if (!ensureLaunched(client, nowMs)) {
            return null;
        }
        String tracksUrl = STATION_API + "/stations/" + encode(stationId)
                + "/tracks?page%5Bsize%5D=5&sort=-played_at";
        String airingsUrl = STATION_API + "/stations/" + encode(stationId)
                + "/airings?include=show&page%5Bsize%5D=3&sort=-starts_at";

        String tracksJson = getJson(client, tracksUrl, true);
        if (tracksJson == null) {
            // Token may have expired early; retry once after relaunch.
            reset();
            if (!ensureLaunched(client, nowMs)) {
                return null;
            }
            tracksJson = getJson(client, tracksUrl, true);
            if (tracksJson == null) {
                return null;
            }
        }
        String airingsJson = getJson(client, airingsUrl, true);
        return parseLiveState(tracksJson, airingsJson, nowMs);
    }

    /**
     * Pure-Java parser combining KOOP's Dubbletrack {@code /tracks} and
     * {@code /airings} JSON responses into a {@link LiveState}.
     */
    @NotNull
    public static LiveState parseLiveState(@Nullable String tracksJson,
                                           @Nullable String airingsJson,
                                           long nowMs) {
        String showName = "";
        String hostName = "";
        if (airingsJson != null && !airingsJson.trim().isEmpty()) {
            String[] showAndHost = parseActiveShow(airingsJson, nowMs);
            showName = showAndHost[0];
            hostName = showAndHost[1];
        }

        DiscoveryTrack track = parseCurrentTrack(tracksJson, showName, hostName, nowMs);
        boolean airbreak = track == null && (tracksJson != null && !tracksJson.trim().isEmpty());
        return new LiveState(track, showName, hostName, airbreak);
    }

    @NotNull
    static String[] parseActiveShow(@NotNull String airingsJson, long nowMs) {
        try {
            JSONObject root = new JSONObject(airingsJson);
            JSONArray data = root.optJSONArray("data");
            if (data == null) return new String[] {"", ""};
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                JSONObject attrs = item.optJSONObject("attributes");
                if (attrs == null) continue;
                long startsAt = DiscoveryParsers.timestamp(attrs.optString("starts_at", ""));
                long endsAt = DiscoveryParsers.timestamp(attrs.optString("ends_at", ""));
                if (startsAt > 0 && endsAt > 0 && (nowMs < startsAt - 120_000L || nowMs > endsAt + 120_000L)) {
                    continue;
                }
                String showTitle = attrs.optString("show_title", "").trim();
                String host = attrs.optString("host_line", "").trim();
                if (!showTitle.isEmpty()) {
                    if (host.isEmpty()) {
                        ShowTitleGuard.ShowInfo split = ShowTitleGuard.splitProgramTitle(showTitle);
                        return new String[] {split.showName, split.hostName};
                    }
                    return new String[] {showTitle, host};
                }
            }
        } catch (Exception ignored) {
        }
        return new String[] {"", ""};
    }

    @Nullable
    static DiscoveryTrack parseCurrentTrack(@Nullable String tracksJson,
                                            @NotNull String showName,
                                            @NotNull String hostName,
                                            long nowMs) {
        if (tracksJson == null || tracksJson.trim().isEmpty()) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(tracksJson);
            JSONArray data = root.optJSONArray("data");
            if (data == null) return null;

            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                JSONObject attrs = item.optJSONObject("attributes");
                if (attrs == null) continue;

                String title = ScrobbleTextCleaner.cleanTitle(attrs.optString("title", "")).trim();
                String artist = ScrobbleTextCleaner.cleanArtist(attrs.optString("artist_name", "")).trim();
                String album = ScrobbleTextCleaner.cleanAlbum(attrs.optString("release_name", "")).trim();
                String artwork = attrs.optString("cover_image_url", "").trim();
                if (title.isEmpty() || artist.isEmpty()) continue;
                if (ScrobbleTextCleaner.isNonMusicRecord(title, artist, album)) continue;
                if (ShowTitleGuard.isSameAsShowTitle(title, showName)) continue;

                long playedAt = DiscoveryParsers.timestamp(attrs.optString("played_at", ""));
                long stoppedAt = DiscoveryParsers.timestamp(attrs.optString("stopped_at", ""));
                long durationSec = attrs.optLong("duration", 0L);

                if (playedAt <= 0L || playedAt > nowMs + 60_000L) {
                    continue;
                }
                long deadline;
                if (stoppedAt > playedAt) {
                    deadline = stoppedAt + TRACK_GRACE_MS;
                } else if (durationSec > 0L) {
                    deadline = playedAt + (durationSec * 1000L) + TRACK_GRACE_MS;
                } else {
                    deadline = playedAt + DEFAULT_TRACK_LEASE_MS;
                }
                if (nowMs > deadline) {
                    // Most recent track already ended -> DJ chatter / underwriting / station break.
                    return null;
                }
                return new DiscoveryTrack(artist, title, playedAt, false, deadline)
                        .withAlbum(album, artwork)
                        .withShowInfo(showName, hostName)
                        .withAuthoritativeNowPlaying();
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private synchronized boolean ensureLaunched(@NotNull OkHttpClient client, long nowMs) {
        if (accessToken != null && stationId != null
                && (tokenExpiresAtMs <= 0L || nowMs + 300_000L < tokenExpiresAtMs)) {
            return true;
        }
        if (publicKey == null) {
            String page = getJson(client, ARCHIVE_PAGE, false);
            if (page == null) return false;
            publicKey = KoopArchiveJson.publicKeyFromPage(page);
            if (publicKey == null) return false;
        }
        String launchBody = getJson(client, LAUNCH_URL, true);
        if (launchBody == null) return false;
        KoopArchiveJson.Launch launch = KoopArchiveJson.parseLaunch(launchBody);
        if (launch == null) return false;
        stationId = launch.stationId;
        accessToken = launch.accessToken;
        tokenExpiresAtMs = launch.expiresAtMs;
        return true;
    }

    @Nullable
    private String getJson(@NotNull OkHttpClient client, @NotNull String url, boolean dubbletrackHeaders) {
        OkHttpClient bounded = client.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build();
        Request.Builder rb = new Request.Builder()
                .url(url)
                .header("User-Agent", "RadioDroid/1.0");
        if (dubbletrackHeaders) {
            rb.header("Accept", "application/vnd.api+json; charset=utf-8")
                    .header("Origin", "https://koop.org")
                    .header("Referer", ARCHIVE_PAGE);
            if (publicKey != null) rb.header("X-PUBLIC-KEY", publicKey);
            if (accessToken != null) rb.header("X-ACCESS-TOKEN", accessToken);
        }
        try (Response response = bounded.newCall(rb.build()).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) return null;
            return body.string();
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }
}
