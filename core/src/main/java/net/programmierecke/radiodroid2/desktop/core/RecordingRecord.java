package net.programmierecke.radiodroid2.desktop.core;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONObject;

/** One recording entry persisted by the desktop app. */
public final class RecordingRecord {
    public String id = "";
    public String stationKey = "";
    public String stationName = "";
    public String streamUrl = "";
    public String title = "";
    public String fileName = "";
    public String sidecarName = "";
    public String container = "";
    public long startedAtMillis = 0L;
    public long endedAtMillis = 0L;
    public long sizeBytes = 0L;
    /** RECORDED, INCOMPLETE, FAILED, CANCELLED, RECORDING */
    public String status = "RECORDED";
    public String detail = "";

    public RecordingRecord() {
    }

    @NotNull
    public JSONObject toJson() {
        return new JSONObject()
                .put("id", safe(id))
                .put("stationKey", safe(stationKey))
                .put("stationName", safe(stationName))
                .put("streamUrl", safe(streamUrl))
                .put("title", safe(title))
                .put("fileName", safe(fileName))
                .put("sidecarName", safe(sidecarName))
                .put("container", safe(container))
                .put("startedAtMillis", startedAtMillis)
                .put("endedAtMillis", endedAtMillis)
                .put("sizeBytes", sizeBytes)
                .put("status", safe(status))
                .put("detail", safe(detail));
    }

    @NotNull
    public static RecordingRecord fromJson(@Nullable JSONObject o) {
        RecordingRecord r = new RecordingRecord();
        if (o == null) return r;
        r.id = o.optString("id", "");
        r.stationKey = o.optString("stationKey", "");
        r.stationName = o.optString("stationName", "");
        r.streamUrl = o.optString("streamUrl", "");
        r.title = o.optString("title", "");
        r.fileName = o.optString("fileName", "");
        r.sidecarName = o.optString("sidecarName", "");
        r.container = o.optString("container", "");
        r.startedAtMillis = o.optLong("startedAtMillis", 0L);
        r.endedAtMillis = o.optLong("endedAtMillis", 0L);
        r.sizeBytes = o.optLong("sizeBytes", 0L);
        r.status = o.optString("status", "RECORDED");
        r.detail = o.optString("detail", "");
        return r;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
