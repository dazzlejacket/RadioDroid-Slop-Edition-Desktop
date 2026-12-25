package net.programmierecke.radiodroid2.archives.koop;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveHttp;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import okhttp3.OkHttpClient;

/**
 * Reads the public two-week rewind archive of KOOP.
 *
 * <p>The archive page of the station names its public Dubbletrack embed key;
 * the service then issues a short-lived access token for this reader. Neither
 * value is stored by the app. The token is sent only to the archive service,
 * and the saved broadcast rows keep the stable airing id and playback path,
 * never the token.</p>
 */
public final class KoopArchiveClient {

    /** The archive keeps about fourteen days of broadcast audio. */
    public static final long ARCHIVE_SPAN_MS = 14L * 24L * 60L * 60L * 1000L;

    private static final String ARCHIVE_PAGE = "https://koop.org/archives/";
    private static final String LAUNCH_URL = "https://dubbletrack.com/api/public/v1/launch";
    private static final String STATION_API = "https://station-data.dubbletrack.com/api/public/v1";
    private static final long MAX_BODY_BYTES = 3L * 1024L * 1024L;

    private final OkHttpClient httpClient;
    private String publicKey;
    private String stationId;
    private String accessToken;
    private long accessTokenExpiresAtMs;
    private String launchError;

    public KoopArchiveClient(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** The recent broadcasts of the station, newest first as the service returns them. */
    public ArchiveHttp.Outcome<List<ArchiveEpisode>> recentEpisodes() {
        if (!ensureLaunched()) {
            return ArchiveHttp.failure(launchError != null ? launchError : "The archive of KOOP could not be opened.");
        }
        long now = System.currentTimeMillis();
        String address = STATION_API + "/stations/" + encode(stationId)
                + "/airings?include=show"
                + "&filter%5Bstarts_at%5D%5Blt%5D=" + encode(utc(now + 60_000L))
                + "&filter%5Bends_at%5D%5Blt%5D=" + encode(utc(now))
                + "&filter%5Bstarts_at%5D%5Bgte%5D=" + encode(utc(now - ARCHIVE_SPAN_MS))
                + "&page%5Bsize%5D=40";
        return ArchiveHttp.getText(httpClient, address, archiveHeaders(), MAX_BODY_BYTES, body -> {
            List<ArchiveEpisode> episodes = KoopArchiveJson.parseAirings(body);
            return episodes.isEmpty()
                    ? ArchiveHttp.<List<ArchiveEpisode>>failure("The archive of KOOP has no playable broadcasts right now.")
                    : ArchiveHttp.ok(episodes);
        });
    }

    /** The songs published during one broadcast. */
    public ArchiveHttp.Outcome<List<ArchiveTrack>> tracks(String airingId, long audioStartMs) {
        if (!ensureLaunched()) {
            return ArchiveHttp.failure(launchError != null ? launchError : "The archive of KOOP could not be opened.");
        }
        String address = STATION_API + "/stations/" + encode(stationId)
                + "/tracks?filter%5Bairing_id%5D=" + encode(airingId)
                + "&page%5Bsize%5D=100&sort=played_at";
        return ArchiveHttp.getText(httpClient, address, archiveHeaders(), MAX_BODY_BYTES, body ->
                ArchiveHttp.ok(KoopArchiveJson.parseTracks(body, audioStartMs)));
    }

    /**
     * The authorized HLS playlist of one broadcast. The playlist itself is not
     * a secret, but reading it requires the short-lived access token.
     */
    public ArchiveHttp.Outcome<String> playbackPlaylist(String playbackUrl) {
        if (!ensureLaunched()) {
            return ArchiveHttp.failure(launchError != null ? launchError : "The archive of KOOP could not be opened.");
        }
        return ArchiveHttp.getText(httpClient, playbackUrl, archiveHeaders(), MAX_BODY_BYTES, body -> {
            if (!body.startsWith("#EXTM3U")) {
                return ArchiveHttp.failure("That broadcast is not playable right now.");
            }
            return ArchiveHttp.ok(KoopArchiveJson.absolutizePlaylist(body, playbackUrl));
        });
    }

    /**
     * The playback address for the player, carrying the short-lived session
     * token in the form that the archive service accepts. The address is for
     * immediate playback only: it is never written into a saved episode.
     */
    public ArchiveHttp.Outcome<String> authorizedPlaybackUrl(String playbackUrl) {
        if (!ensureLaunched()) {
            return ArchiveHttp.failure(launchError != null ? launchError : "The archive of KOOP could not be opened.");
        }
        return ArchiveHttp.ok(KoopArchiveJson.playbackUrlWithAccessToken(playbackUrl, accessToken));
    }

    /** Reads the public embed key of the station and exchanges it for a session token. */
    private boolean ensureLaunched() {
        long now = System.currentTimeMillis();
        if (accessToken != null && stationId != null
                && (accessTokenExpiresAtMs <= 0L || now + 300_000L < accessTokenExpiresAtMs)) {
            return true;
        }
        if (publicKey == null) {
            ArchiveHttp.Outcome<String> page = ArchiveHttp.getText(httpClient, ARCHIVE_PAGE,
                    Collections.<String, String>emptyMap(), MAX_BODY_BYTES, body -> {
                        String key = KoopArchiveJson.publicKeyFromPage(body);
                        return key == null
                                ? ArchiveHttp.<String>failure("The archive of KOOP could not be opened.")
                                : ArchiveHttp.ok(key);
                    });
            if (!page.successful || page.value == null) {
                launchError = page.errorMessage;
                return false;
            }
            publicKey = page.value;
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/vnd.api+json; charset=utf-8");
        headers.put("Origin", "https://koop.org");
        headers.put("Referer", ARCHIVE_PAGE);
        headers.put("X-PUBLIC-KEY", publicKey);
        ArchiveHttp.Outcome<KoopArchiveJson.Launch> launch = ArchiveHttp.getText(httpClient,
                LAUNCH_URL, headers, MAX_BODY_BYTES, body -> {
                    KoopArchiveJson.Launch parsed = KoopArchiveJson.parseLaunch(body);
                    return parsed == null
                            ? ArchiveHttp.<KoopArchiveJson.Launch>failure("The archive of KOOP could not be opened.")
                            : ArchiveHttp.ok(parsed);
                });
        if (!launch.successful || launch.value == null) {
            launchError = launch.errorMessage;
            return false;
        }
        stationId = launch.value.stationId;
        accessToken = launch.value.accessToken;
        accessTokenExpiresAtMs = launch.value.expiresAtMs;
        launchError = null;
        return true;
    }

    /** The headers that the public embed uses when it talks to the archive service. */
    private Map<String, String> archiveHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/vnd.api+json; charset=utf-8");
        headers.put("Origin", "https://koop.org");
        headers.put("Referer", ARCHIVE_PAGE);
        if (publicKey != null) {
            headers.put("X-PUBLIC-KEY", publicKey);
        }
        if (accessToken != null) {
            headers.put("X-ACCESS-TOKEN", accessToken);
        }
        return headers;
    }

    private static String utc(long timestampMs) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(timestampMs));
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }
}
