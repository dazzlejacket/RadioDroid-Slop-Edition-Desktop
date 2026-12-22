/*
 * Ported from RadioDroid (radiodroid-modern) recording/schedule/ScheduleOccurrence.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording.schedule;

import org.jetbrains.annotations.NotNull;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * The moment at which a scheduled recording happens next.
 *
 * <p>The rules are plain Java without any Android dependency, so that they
 * can be checked in a unit test instead of being discovered on a phone at
 * half past two in the morning.</p>
 *
 * <p>The time of a schedule is the time of the wall clock of the user: a
 * show that begins at eight in the evening begins at eight in the evening
 * in summer as well. The calendar of the Java takes the daylight saving
 * time and the time zone into account, so a schedule that lies in the hour
 * that is skipped or repeated is put at the moment that the clock of the
 * user sees.</p>
 */
public final class ScheduleOccurrence {

    /** There is no next moment: the schedule happened once and is over. */
    public static final long NONE = -1L;

    /** The number of the minutes of a day. */
    public static final int MINUTES_OF_DAY = 24 * 60;

    /** The bit of a day of the week: Monday. */
    public static final int MONDAY = 1;

    /** The bit of a day of the week: Tuesday. */
    public static final int TUESDAY = 1 << 1;

    /** The bit of a day of the week: Wednesday. */
    public static final int WEDNESDAY = 1 << 2;

    /** The bit of a day of the week: Thursday. */
    public static final int THURSDAY = 1 << 3;

    /** The bit of a day of the week: Friday. */
    public static final int FRIDAY = 1 << 4;

    /** The bit of a day of the week: Saturday. */
    public static final int SATURDAY = 1 << 5;

    /** The bit of a day of the week: Sunday. */
    public static final int SUNDAY = 1 << 6;

    /** Every day of the week. */
    public static final int EVERY_DAY = MONDAY | TUESDAY | WEDNESDAY | THURSDAY
            | FRIDAY | SATURDAY | SUNDAY;

    private ScheduleOccurrence() {
    }

    /**
     * The next moment at which the schedule fires.
     *
     * @param kind            how the schedule repeats itself.
     * @param startMinuteOfDay the time of the day, in minutes after midnight.
     * @param daysOfWeek      the days of the week of a weekly schedule, as a
     *                         bit mask of the constants of this class.
     * @param oneTimeAt       the moment of a schedule that happens once.
     * @param now             the moment that the question is asked about.
     * @param zone            the time zone of the user.
     * @return the moment of the next firing, or {@link #NONE} when the
     *         schedule has no next firing.
     */
    public static long nextFireAt(@NotNull ScheduleKind kind,
                                   int startMinuteOfDay,
                                   int daysOfWeek,
                                   long oneTimeAt,
                                   long now,
                                   @NotNull TimeZone zone) {
        switch (kind) {
            case ONE_TIME:
                return (oneTimeAt > now) ? oneTimeAt : NONE;
            case WEEKLY:
                return nextWeekly(startMinuteOfDay, daysOfWeek, now, zone);
            case DAILY:
            default:
                return nextDaily(startMinuteOfDay, now, zone);
        }
    }

    /**
     * The next moment of a time of the day.
     *
     * <p>It is the moment of the next time of the day that is still ahead -
     * today, when the time of the day has not passed yet, and tomorrow when
     * it has. A recording that happens only once is planned with it.</p>
     *
     * @param startMinuteOfDay the time of the day, in minutes after midnight.
     * @param now              the moment of the question.
     * @param zone             the time zone of the user.
     * @return the moment of the next time of the day.
     */
    public static long nextTimeOfDay(int startMinuteOfDay, long now, @NotNull TimeZone zone) {
        return nextDaily(startMinuteOfDay, now, zone);
    }

    /**
     * The next moment of a schedule that happens every day.
     */
    private static long nextDaily(int startMinuteOfDay, long now, @NotNull TimeZone zone) {
        final Calendar calendar = atStartOfDay(now, startMinuteOfDay, zone);
        if (calendar.getTimeInMillis() <= now) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        return calendar.getTimeInMillis();
    }

    /**
     * The next moment of a schedule that happens on the days of the week.
     *
     * <p>The search walks the days forward, so that a schedule on Monday and
     * Wednesday is put at the next Monday and not at the next Wednesday in
     * a fortnight.</p>
     */
    private static long nextWeekly(int startMinuteOfDay, int daysOfWeek, long now,
                                   @NotNull TimeZone zone) {
        if (daysOfWeek == 0) {
            // A schedule without a day cannot fire. It is not an error, the
            // user may have switched every day off.
            return NONE;
        }
        final Calendar calendar = atStartOfDay(now, startMinuteOfDay, zone);
        for (int day = 0; day < 8; day++) {
            if (calendar.getTimeInMillis() > now && isSelected(calendar, daysOfWeek)) {
                return calendar.getTimeInMillis();
            }
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        return NONE;
    }

    /**
     * The calendar of today at the time of the day of a schedule.
     */
    @NotNull
    private static Calendar atStartOfDay(long now, int startMinuteOfDay,
                                         @NotNull TimeZone zone) {
        final int minuteOfDay = Math.max(0, Math.min(MINUTES_OF_DAY - 1, startMinuteOfDay));
        final Calendar calendar = Calendar.getInstance(zone);
        calendar.setTimeInMillis(now);
        calendar.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        calendar.set(Calendar.MINUTE, minuteOfDay % 60);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar;
    }

    /**
     * Whether the day of the calendar is one of the days of the schedule.
     */
    public static boolean isSelected(@NotNull Calendar calendar, int daysOfWeek) {
        return (daysOfWeek & bitOf(calendar)) != 0;
    }

    /**
     * The bit of the day of the week of a calendar.
     *
     * <p>Monday is the first bit and Sunday is the last one, so that a
     * schedule can be written down the way the week is read.</p>
     */
    public static int bitOf(@NotNull Calendar calendar) {
        final int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
        if (dayOfWeek == Calendar.SUNDAY) {
            return SUNDAY;
        }
        return 1 << (dayOfWeek - Calendar.MONDAY);
    }

    /**
     * The name of a day of the week, for the log and for the screen.
     *
     * @param bit the bit of the day.
     * @return the name of the day.
     */
    @NotNull
    public static String nameOfDay(int bit) {
        switch (bit) {
            case MONDAY:
                return "Monday";
            case TUESDAY:
                return "Tuesday";
            case WEDNESDAY:
                return "Wednesday";
            case THURSDAY:
                return "Thursday";
            case FRIDAY:
                return "Friday";
            case SATURDAY:
                return "Saturday";
            case SUNDAY:
                return "Sunday";
            default:
                return "";
        }
    }
}
