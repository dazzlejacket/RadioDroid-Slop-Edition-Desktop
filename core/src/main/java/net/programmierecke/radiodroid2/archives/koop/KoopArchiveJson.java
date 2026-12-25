package net.programmierecke.radiodroid2.archives.koop;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The JSON documents of the public Dubbletrack service used by KOOP.
 *
 * <p>KOOP publishes its two-week rewind archive through that service. The
 * parser keeps the distinction that the service itself makes: airings are the
 * broadcasts, tracks are the songs reported during them, and playback URLs are
 * present only when recording playback is available. Missing hosts, artwork,
 * descriptions or song times remain missing.</p>
 */
public final class KoopArchiveJson {

    private static final Pattern PUBLIC_KEY = Pattern.compile(
            "embed\\.js\\?[^\"'<>]*(?:publicKey|public_key)=([^&\"'<>]+)",
            Pattern.CASE_INSENSITIVE);

    private KoopArchiveJson() {
    }

    /** A launch answer: the station id and the short-lived playback access token. */
    public static final class Launch {
        public final String stationId;
        public final String accessToken;
        public final long expiresAtMs;

        Launch(String stationId, String accessToken, long expiresAtMs) {
            this.stationId = stationId;
            this.accessToken = accessToken;
            this.expiresAtMs = expiresAtMs;
        }
    }

    /** The public embed key named by the archive page of KOOP, or {@code null}. */
    public static String publicKeyFromPage(String html) {
        if (html == null) {
            return null;
        }
        Matcher matcher = PUBLIC_KEY.matcher(html.replace("&amp;", "&").replace("&#038;", "&"));
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Reads the launch document. */
    public static Launch parseLaunch(String json) {
        try {
            JSONObject data = new JSONObject(json).optJSONObject("data");
            if (data == null) {
                return null;
            }
            JSONObject attributes = data.optJSONObject("attributes");
            if (attributes == null) {
                return null;
            }
            String stationId = attributes.optString("station_id", data.optString("id", ""));
            String token = attributes.optString("token", "");
            if (stationId.isEmpty() || token.isEmpty()) {
                return null;
            }
            return new Launch(stationId, token, timeMs(attributes.optString("expires_at", "")));
        } catch (Exception e) {
            return null;
        }
    }

    /** Reads the recent airings and their included show records. */
    public static List<ArchiveEpisode> parseAirings(String json) {
        List<ArchiveEpisode> episodes = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(json);
            Map<String, JSONObject> shows = new HashMap<>();
            JSONArray included = root.optJSONArray("included");
            if (included != null) {
                for (int i = 0; i < included.length(); i++) {
                    JSONObject row = included.optJSONObject(i);
                    if (row != null && "shows".equals(row.optString("type"))) {
                        shows.put(row.optString("id"), row);
                    }
                }
            }
            JSONArray data = root.optJSONArray("data");
            if (data == null) {
                return episodes;
            }
            for (int i = 0; i < data.length(); i++) {
                JSONObject airing = data.optJSONObject(i);
                if (airing == null) {
                    continue;
                }
                JSONObject attributes = airing.optJSONObject("attributes");
                if (attributes == null) {
                    continue;
                }
                String playbackUrl = attributes.optString("playback_url", "").trim();
                if (playbackUrl.isEmpty()) {
                    continue;
                }
                JSONObject show = relatedShow(airing, shows);
                JSONObject showAttributes = show != null ? show.optJSONObject("attributes") : null;
                String title = firstNonEmpty(attributes.optString("title", ""),
                        attributes.optString("show_title", ""),
                        text(showAttributes, "title"),
                        airing.optString("id", "KOOP broadcast"));
                String host = emptyToNull(attributes.optString("host_line", ""));
                String description = firstNonEmpty(attributes.optString("description", ""),
                        text(showAttributes, "description"),
                        text(showAttributes, "short_description"));
                long startsAt = timeMs(attributes.optString("starts_at", ""));
                long endsAt = timeMs(attributes.optString("ends_at", ""));
                long actualStartsAt = timeMs(attributes.optString("actual_starts_at", ""));
                long actualEndsAt = timeMs(attributes.optString("actual_ends_at", ""));
                long duration = durationSeconds(startsAt, endsAt, actualStartsAt, actualEndsAt);
                long offset = startsAt > 0L && actualStartsAt > 0L && startsAt >= actualStartsAt
                        ? (startsAt - actualStartsAt) / 1000L : 0L;
                String artwork = showAttributes != null ? imageUrl(showAttributes.optJSONObject("image")) : null;
                String webUrl = showAttributes != null
                        ? emptyToNull(showAttributes.optString("station_show_url", "")) : null;
                episodes.add(new ArchiveEpisode(
                        airing.optString("id", playbackUrl), ArchiveSource.KOOP, "KOOP 91.7",
                        title, host, emptyToNull(description), playbackUrl, artwork,
                        duration, startsAt, offset, webUrl, true));
            }
        } catch (Exception ignored) {
            episodes.clear();
        }
        return episodes;
    }

    /** Reads the published songs of one airing and places them in the recording. */
    public static List<ArchiveTrack> parseTracks(String json, long audioStartMs) {
        List<ArchiveTrack> tracks = new ArrayList<>();
        try {
            JSONArray data = new JSONObject(json).optJSONArray("data");
            if (data == null) {
                return tracks;
            }
            for (int i = 0; i < data.length(); i++) {
                JSONObject row = data.optJSONObject(i);
                JSONObject attributes = row != null ? row.optJSONObject("attributes") : null;
                if (attributes == null || !"published".equals(attributes.optString("status", "published"))) {
                    continue;
                }
                String title = attributes.optString("title", "").trim();
                if (title.isEmpty()) {
                    continue;
                }
                long playedAt = timeMs(attributes.optString("played_at", ""));
                Long offset = null;
                if (playedAt > 0L && audioStartMs > 0L && playedAt >= audioStartMs) {
                    offset = (playedAt - audioStartMs) / 1000L;
                }
                String year = attributes.optString("release_year", "");
                tracks.add(new ArchiveTrack(offset,
                        attributes.optString("artist_name", ""),
                        title,
                        emptyToNull(attributes.optString("release_name", "")),
                        emptyToNull(attributes.optString("label_name", "")),
                        emptyToNull(year),
                        emptyToNull(attributes.optString("cover_image_url", ""))));
            }
        } catch (Exception ignored) {
            tracks.clear();
        }
        return tracks;
    }

    /** Adds the short-lived access token to a playback address without storing it. */
    public static String playbackUrlWithAccessToken(String playbackUrl, String accessToken) {
        if (playbackUrl == null || accessToken == null || accessToken.isEmpty()) {
            return playbackUrl;
        }
        try {
            String encoded = java.net.URLEncoder.encode(accessToken, "UTF-8");
            return playbackUrl + (playbackUrl.contains("?") ? "&" : "?") + "access_token=" + encoded;
        } catch (Exception e) {
            return playbackUrl;
        }
    }

    /**
     * Makes every media segment of a playlist absolute, so the playlist can be
     * handed to a player as a local file after the authorized read.
     */
    public static String absolutizePlaylist(String playlist, String playlistUrl) {
        if (playlist == null || playlistUrl == null) {
            return playlist;
        }
        StringBuilder out = new StringBuilder();
        String[] lines = playlist.split("\\n", -1);
        try {
            URL base = new URL(playlistUrl);
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")
                        && !trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                    line = new URL(base, trimmed).toString();
                }
                out.append(line);
                if (i + 1 < lines.length) {
                    out.append('\n');
                }
            }
        } catch (Exception e) {
            return playlist;
        }
        return out.toString();
    }

    /** Reads the ISO and UTC-ish moments used by the service. */
    static long timeMs(String text) {
        if (text == null) {
            return 0L;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty() || "null".equals(trimmed)) {
            return 0L;
        }
        String normalized = trimmed.replaceAll("\\.\\d+(?=[zZ]|[+-]\\d{2}:?\\d{2}$)", "");
        String pattern;
        String value = normalized;
        if (normalized.endsWith("UTC")) {
            pattern = "yyyy-MM-dd HH:mm:ss 'UTC'";
        } else if (normalized.endsWith("Z") || normalized.endsWith("z")) {
            pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'";
        } else {
            value = normalized.replaceAll("([+-]\\d{2}):(\\d{2})$", "$1$2");
            pattern = "yyyy-MM-dd'T'HH:mm:ssZ";
        }
        try {
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date date = parser.parse(value);
            return date != null ? date.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    private static JSONObject relatedShow(JSONObject airing, Map<String, JSONObject> shows) {
        JSONObject relationships = airing.optJSONObject("relationships");
        JSONObject show = relationships != null ? relationships.optJSONObject("show") : null;
        JSONObject data = show != null ? show.optJSONObject("data") : null;
        return data != null ? shows.get(data.optString("id", "")) : null;
    }

    private static long durationSeconds(long startsAt, long endsAt, long actualStartsAt, long actualEndsAt) {
        if (actualStartsAt > 0L && actualEndsAt > actualStartsAt) {
            return (actualEndsAt - actualStartsAt) / 1000L;
        }
        if (startsAt > 0L && endsAt > startsAt) {
            return (endsAt - startsAt) / 1000L;
        }
        return 0L;
    }

    private static String imageUrl(JSONObject image) {
        if (image == null) {
            return null;
        }
        String[] names = {"medium_square", "large_square", "small_square", "medium", "large", "small"};
        for (String name : names) {
            JSONObject row = image.optJSONObject(name);
            String url = row != null ? row.optString("url", "") : "";
            if (!url.isEmpty()) {
                return url;
            }
        }
        return null;
    }

    private static String text(JSONObject object, String key) {
        return object != null ? object.optString(key, "") : "";
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty() && !"null".equals(value)) {
                return value.trim();
            }
        }
        return "";
    }

    private static String emptyToNull(String text) {
        return text == null || text.trim().isEmpty() || "null".equals(text.trim()) ? null : text.trim();
    }
}
