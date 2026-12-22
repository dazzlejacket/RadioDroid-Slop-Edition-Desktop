/*
 * Ported from RadioDroid (radiodroid-modern) recording/schedule/ScheduleResult.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording.schedule;

import org.jetbrains.annotations.NotNull;

/**
 * What happened the last time a scheduled recording fired.
 *
 * <p>The numbers are part of the database of the user, so they must not
 * change. A new result is put at the end of the list.</p>
 */
public enum ScheduleResult {

    /** The schedule has not fired yet. */
    NONE(0),

    /** The recording was made. */
    RECORDED(1),

    /** The alarm came too late and the recording was not made. */
    SKIPPED_TOO_LATE(2),

    /** Another recording was running and the schedule was put back. */
    DEFERRED(3),

    /** The recording began, but the stream failed and the file is a part. */
    INCOMPLETE(4),

    /** The recording could not be begun at all. */
    FAILED(5),

    /** The user stopped the recording with the button of the notification. */
    CANCELLED(6);

    private final int code;

    ScheduleResult(int code) {
        this.code = code;
    }

    /** The number that the result has in the database. */
    public int getCode() {
        return code;
    }

    /**
     * The result that a number of the database stands for.
     *
     * @param code the number of the database.
     * @return the result, or {@link #NONE} when the number is not known.
     */
    @NotNull
    public static ScheduleResult of(int code) {
        for (ScheduleResult result : values()) {
            if (result.code == code) {
                return result;
            }
        }
        return NONE;
    }
}
