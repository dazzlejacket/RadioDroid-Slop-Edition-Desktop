package net.programmierecke.radiodroid2.desktop.core;

import java.util.Calendar;
import java.util.TimeZone;

import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONObject;

/** A radio alarm: starts a station at a time of day (while the desktop app runs). */
public final class DesktopAlarm {
    public int id;
    public String stationKey = "";
    public String stationName = "";
    public String streamUrl = "";
    public int hour = 7;
    public int minute = 0;
    public boolean repeating = true;
    /** Bit mask of ScheduleOccurrence days; 0 with repeating means every day. */
    public int weekDays = ScheduleOccurrence.EVERY_DAY;
    public boolean enabled = true;
    public long lastFiredAt = 0L;

    public int minuteOfDay() {
        return Math.max(0, Math.min(23, hour)) * 60 + Math.max(0, Math.min(59, minute));
    }

    public long nextFireAt(long now, @NotNull TimeZone zone) {
        int minute = minuteOfDay();
        if (!repeating) {
            return ScheduleOccurrence.nextTimeOfDay(minute, now, zone);
        }
        int mask = weekDays == 0 ? ScheduleOccurrence.EVERY_DAY : weekDays;
        return ScheduleOccurrence.nextFireAt(ScheduleKind.WEEKLY, minute, mask, 0L, now, zone);
    }

    @NotNull
    public JSONObject toJson() {
        return new JSONObject()
                .put("id", id)
                .put("stationKey", safe(stationKey))
                .put("stationName", safe(stationName))
                .put("streamUrl", safe(streamUrl))
                .put("hour", hour)
                .put("minute", minute)
                .put("repeating", repeating)
                .put("weekDays", weekDays)
                .put("enabled", enabled)
                .put("lastFiredAt", lastFiredAt);
    }

    @NotNull
    public static DesktopAlarm fromJson(@Nullable JSONObject o) {
        DesktopAlarm a = new DesktopAlarm();
        if (o == null) return a;
        a.id = o.optInt("id", 0);
        a.stationKey = o.optString("stationKey", "");
        a.stationName = o.optString("stationName", "");
        a.streamUrl = o.optString("streamUrl", "");
        a.hour = Math.max(0, Math.min(23, o.optInt("hour", 7)));
        a.minute = Math.max(0, Math.min(59, o.optInt("minute", 0)));
        a.repeating = o.optBoolean("repeating", true);
        a.weekDays = o.optInt("weekDays", ScheduleOccurrence.EVERY_DAY);
        a.enabled = o.optBoolean("enabled", true);
        a.lastFiredAt = o.optLong("lastFiredAt", 0L);
        return a;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
