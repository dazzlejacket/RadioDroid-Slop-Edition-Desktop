package net.programmierecke.radiodroid2.desktop.core;

import org.json.JSONObject;

/** One normalized track seen while listening (persisted locally). */
public final class HistoryEntry {
    public final String stationId;
    public final String stationName;
    public final String artist;
    public final String title;
    public final String album;
    public final String source;
    public final String rule;
    public final long startedAtMillis;

    public HistoryEntry(String stationId, String stationName, String artist, String title,
                        String album, String source, String rule, long startedAtMillis) {
        this.stationId = safe(stationId);
        this.stationName = safe(stationName);
        this.artist = safe(artist);
        this.title = safe(title);
        this.album = safe(album);
        this.source = safe(source);
        this.rule = safe(rule);
        this.startedAtMillis = startedAtMillis;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public JSONObject toJson() {
        return new JSONObject()
                .put("stationId", stationId)
                .put("stationName", stationName)
                .put("artist", artist)
                .put("title", title)
                .put("album", album)
                .put("source", source)
                .put("rule", rule)
                .put("startedAtMillis", startedAtMillis);
    }

    public static HistoryEntry fromJson(JSONObject o) {
        return new HistoryEntry(o.optString("stationId"), o.optString("stationName"),
                o.optString("artist"), o.optString("title"), o.optString("album"),
                o.optString("source"), o.optString("rule"), o.optLong("startedAtMillis", 0));
    }
}
