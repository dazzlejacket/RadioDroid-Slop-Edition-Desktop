/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/InstantAudioSource.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.json.JSONArray;
import org.json.JSONObject;

/** Exact MelodÃ­a endpoint observed in workspace research and explicitly authorized by the owner.
 * No other endpoint, station id, or stream association is inferred from this undocumented API.
 */
final class InstantAudioSource {
    private InstantAudioSource() { }

    static DiscoveryTrack parse(String body, String identity) throws Exception {
        if (!"11/melodia".equals(identity)) return null;
        JSONObject root = new JSONObject(body);
        if (!Boolean.TRUE.equals(root.opt("success"))) return null;
        JSONArray rows = root.getJSONArray("result");
        if (rows.length() > 20) return null;
        DiscoveryTrack newest = null;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            long stamp = row.getLong("track_played") * 1000L;
            String artist = DiscoveryParsers.text(row, "track_artist");
            String title = DiscoveryParsers.text(row, "track_title");
            if (newest != null && newest.stamp == stamp
                    && (!newest.title.equals(title) || !newest.artist.equals(artist))) return null;
            if (newest == null || stamp > newest.stamp) newest = new DiscoveryTrack(artist, title, stamp);
        }
        if (newest == null || newest.artist.equalsIgnoreCase(newest.title)
                || newest.artist.equalsIgnoreCase("MX47")) return null;
        // The fingerprint feed sometimes calls a programme slot an artist. Never publish that guess.
        String artist = newest.artist;
        if (artist.toLowerCase(java.util.Locale.ROOT).matches(
                ".*\\b(lunes|martes|mi[eÃ©]rcoles|jueves|viernes|s[aÃ¡]bado|domingo)\\b.*")) artist = "";
        return new DiscoveryTrack(artist, newest.title, newest.stamp);
    }
}
