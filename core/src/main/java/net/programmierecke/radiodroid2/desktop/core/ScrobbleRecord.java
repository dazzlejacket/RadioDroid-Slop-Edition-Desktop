package net.programmierecke.radiodroid2.desktop.core;

import org.json.JSONObject;

/** One Now Playing or Scrobble attempt sent to an external service. */
public final class ScrobbleRecord {
    public final long timestampMillis;
    public final String service;
    public final String action;
    public final String artist;
    public final String title;
    public final String status;
    public final String detail;

    public ScrobbleRecord(long timestampMillis, String service, String action,
                          String artist, String title, String status, String detail) {
        this.timestampMillis = timestampMillis;
        this.service = safe(service);
        this.action = safe(action);
        this.artist = safe(artist);
        this.title = safe(title);
        this.status = safe(status);
        this.detail = safe(detail);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public JSONObject toJson() {
        return new JSONObject()
                .put("timestampMillis", timestampMillis)
                .put("service", service)
                .put("action", action)
                .put("artist", artist)
                .put("title", title)
                .put("status", status)
                .put("detail", detail);
    }

    public static ScrobbleRecord fromJson(JSONObject o) {
        return new ScrobbleRecord(o.optLong("timestampMillis", 0), o.optString("service"),
                o.optString("action"), o.optString("artist"), o.optString("title"),
                o.optString("status"), o.optString("detail"));
    }
}
