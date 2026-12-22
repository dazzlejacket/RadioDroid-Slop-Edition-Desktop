/*
 * Ported from RadioDroid (radiodroid-modern) recording/schedule/ScheduleKind.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording.schedule;

/**
 * How a scheduled recording repeats itself.
 *
 * <p>The kind is stored in the database as a number, and the numbers are
 * part of the database of the user, so they must not change. A new kind is
 * put at the end of the list.</p>
 */
public enum ScheduleKind {

    /** The recording happens once, at the moment that the schedule names. */
    ONE_TIME(0),

    /** The recording happens every day, at the same time of the day. */
    DAILY(1),

    /** The recording happens on the days of the week that the schedule names. */
    WEEKLY(2);

    private final int code;

    ScheduleKind(int code) {
        this.code = code;
    }

    /** The number that the kind has in the database. */
    public int getCode() {
        return code;
    }

    /**
     * The kind that a number of the database stands for.
     *
     * @param code the number of the database.
     * @return the kind, or {@link #DAILY} when the number is not known. A
     *         schedule with an unknown kind is treated as a daily one, so
     *         that a schedule is never lost by a mistake in the database.
     */
    public static ScheduleKind of(int code) {
        for (ScheduleKind kind : values()) {
            if (kind.code == code) {
                return kind;
            }
        }
        return DAILY;
    }
}
