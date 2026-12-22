/*
 * Ported from RadioDroid (radiodroid-modern) recording/schedule/ScheduledRecording.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Room entity annotations replaced by a plain JSON model
 * persisted by the desktop AppStore; schedule semantics are unchanged.
 */
package net.programmierecke.radiodroid2.recording.schedule;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONObject;

/** A recording that the app makes by itself, at a time that the user names. */
public class ScheduledRecording {

    public int uid;
    public String stationUuid = "";
    public String stationName = "";
    public String streamUrl = "";
    public String title = "";
    /** The number of a {@link ScheduleKind}. */
    public int kind = ScheduleKind.DAILY.getCode();
    public int startMinuteOfDay = 0;
    public int durationMinutes = 60;
    public int daysOfWeek = ScheduleOccurrence.EVERY_DAY;
    public long oneTimeAt = 0L;
    public boolean enabled = true;
    public int paddingBeforeSeconds = 0;
    public int paddingAfterSeconds = 0;
    public long createdAt = 0L;
    public int lastResult = ScheduleResult.NONE.getCode();
    public long lastStartedAt = 0L;
    public String lastRecordingName = "";
    public boolean inProgress = false;

    @NotNull
    public ScheduleKind getKind() {
        return ScheduleKind.of(kind);
    }

    public void setKind(@NotNull ScheduleKind value) {
        this.kind = value.getCode();
    }

    @NotNull
    public ScheduleResult getLastResult() {
        return ScheduleResult.of(lastResult);
    }

    public void setLastResult(@NotNull ScheduleResult value) {
        this.lastResult = value.getCode();
    }

    /** Whether the schedule can fire at all. */
    public boolean isUsable() {
        if (streamUrl == null || streamUrl.isEmpty()) return false;
        if (durationMinutes <= 0) return false;
        if (getKind() == ScheduleKind.WEEKLY && daysOfWeek == 0) return false;
        if (getKind() == ScheduleKind.ONE_TIME && oneTimeAt <= 0L) return false;
        return true;
    }

    @NotNull
    public JSONObject toJson() {
        return new JSONObject()
                .put("uid", uid)
                .put("stationUuid", safe(stationUuid))
                .put("stationName", safe(stationName))
                .put("streamUrl", safe(streamUrl))
                .put("title", safe(title))
                .put("kind", kind)
                .put("startMinuteOfDay", startMinuteOfDay)
                .put("durationMinutes", durationMinutes)
                .put("daysOfWeek", daysOfWeek)
                .put("oneTimeAt", oneTimeAt)
                .put("enabled", enabled)
                .put("paddingBeforeSeconds", paddingBeforeSeconds)
                .put("paddingAfterSeconds", paddingAfterSeconds)
                .put("createdAt", createdAt)
                .put("lastResult", lastResult)
                .put("lastStartedAt", lastStartedAt)
                .put("lastRecordingName", safe(lastRecordingName))
                .put("inProgress", inProgress);
    }

    @NotNull
    public static ScheduledRecording fromJson(@Nullable JSONObject o) {
        ScheduledRecording s = new ScheduledRecording();
        if (o == null) return s;
        s.uid = o.optInt("uid", 0);
        s.stationUuid = o.optString("stationUuid", "");
        s.stationName = o.optString("stationName", "");
        s.streamUrl = o.optString("streamUrl", "");
        s.title = o.optString("title", "");
        s.kind = o.optInt("kind", ScheduleKind.DAILY.getCode());
        s.startMinuteOfDay = Math.max(0, Math.min(ScheduleOccurrence.MINUTES_OF_DAY - 1,
                o.optInt("startMinuteOfDay", 0)));
        s.durationMinutes = Math.max(1, Math.min(24 * 60, o.optInt("durationMinutes", 60)));
        s.daysOfWeek = o.optInt("daysOfWeek", ScheduleOccurrence.EVERY_DAY);
        s.oneTimeAt = o.optLong("oneTimeAt", 0L);
        s.enabled = o.optBoolean("enabled", true);
        s.paddingBeforeSeconds = Math.max(0, Math.min(600, o.optInt("paddingBeforeSeconds", 0)));
        s.paddingAfterSeconds = Math.max(0, Math.min(600, o.optInt("paddingAfterSeconds", 0)));
        s.createdAt = o.optLong("createdAt", 0L);
        s.lastResult = o.optInt("lastResult", ScheduleResult.NONE.getCode());
        s.lastStartedAt = o.optLong("lastStartedAt", 0L);
        s.lastRecordingName = o.optString("lastRecordingName", "");
        s.inProgress = o.optBoolean("inProgress", false);
        return s;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
