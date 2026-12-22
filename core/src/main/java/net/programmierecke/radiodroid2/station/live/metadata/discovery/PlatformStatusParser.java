/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/PlatformStatusParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** Platform records require a registry association or the API's exact listen URL. */
final class PlatformStatusParser {
    private PlatformStatusParser() { }

    static DiscoveryTrack parse(String kind, String body, HttpUrl stream, String identity,
                                long now) throws Exception {
        if (kind.equals("azuracast")) {
            Object root = new org.json.JSONTokener(body).nextValue();
            JSONArray rows = root instanceof JSONArray ? (JSONArray) root
                    : new JSONArray().put(root);
            JSONObject match = null;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i), station = row.getJSONObject("station");
                boolean matches = identity.isEmpty() ? exactMount(station, stream)
                        : identity.equals(station.getString("shortcode"));
                if (matches) {
                    if (match != null) return null;
                    match = row;
                }
            }
            if (match == null || !match.optBoolean("is_online", false)) return null;
            JSONObject playing = match.getJSONObject("now_playing");
            long stamp = playing.getLong("played_at") * 1000L;
            long elapsed = playing.getLong("elapsed");
            if (elapsed < 0 || Math.abs(now - stamp - elapsed * 1000L) > 30_000) return null;
            JSONObject song = playing.getJSONObject("song");
            long duration = playing.optLong("duration", 0);
            if (duration < 0 || duration > 1800 || (duration > 0 && elapsed > duration + 30)) return null;
            long deadline = duration == 0 ? 0 : Math.min(now + 60_000, stamp + duration * 1000L);
            return new DiscoveryTrack(DiscoveryParsers.text(song, "artist"),
                    DiscoveryParsers.text(song, "title"), stamp, false, deadline);
        }
        if (identity.isEmpty()) return null;
        // "kexp" is deliberately not handled here: the 5-play timeline and the
        // buffered-audio selection live in KexpPlayTimeline/KexpPlaySynchronizer,
        // and the backend routes the kexp connector through them.
        if (kind.equals("chirp") && identity.equals("chirp")) {
            JSONArray rows = new JSONObject(body).getJSONArray("docs");
            if (rows.length() != 1) return null;
            return timestampedSong(rows.getJSONObject(0), "artistName", "trackName",
                    "albumName", "albumArtUrl", "playedAt");
        }
        if (kind.equals("kcrw") && identity.equals("simulcast")) {
            JSONObject row = new JSONObject(body);
            if (!"Simulcast".equals(row.optString("channel"))) return null;
            return timestampedSong(row, "artist", "title", "album", "albumImageLarge", "datetime");
        }
        if (kind.equals("infomaniak")) {
            JSONArray rows = new JSONObject(body).getJSONArray("data");
            DiscoveryTrack latest = null;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                long stamp = (long) (row.getDouble("date") * 1000);
                if (latest == null || stamp > latest.stamp) {
                    latest = new DiscoveryTrack("", DiscoveryParsers.text(row, "title"), stamp);
                }
            }
            return latest;
        }
        return null;
    }

    private static DiscoveryTrack timestampedSong(JSONObject row, String artistKey, String titleKey,
                                                  String albumKey, String artworkKey, String stampKey) {
        String artist = DiscoveryParsers.text(row, artistKey);
        String title = DiscoveryParsers.text(row, titleKey);
        long stamp = DiscoveryParsers.timestamp(row.optString(stampKey));
        if (artist.trim().isEmpty() || title.trim().isEmpty() || stamp <= 0) return null;
        return new DiscoveryTrack(artist, title, stamp, true).withAlbum(
                DiscoveryParsers.text(row, albumKey), DiscoveryParsers.text(row, artworkKey));
    }

    private static boolean exactMount(JSONObject station, HttpUrl stream) {
        JSONArray mounts = station.optJSONArray("mounts");
        if (stream.equals(HttpUrl.parse(station.optString("hls_url")))) return true;
        if (mounts == null) return false;
        for (int i = 0; i < mounts.length(); i++) {
            JSONObject mount = mounts.optJSONObject(i);
            if (mount != null && stream.equals(HttpUrl.parse(mount.optString("url")))) return true;
        }
        return false;
    }
}
