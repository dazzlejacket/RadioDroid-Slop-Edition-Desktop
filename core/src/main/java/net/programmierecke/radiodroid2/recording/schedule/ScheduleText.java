/*
 * Ported from RadioDroid (radiodroid-modern) recording/schedule/ScheduleText.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording.schedule;

import org.jetbrains.annotations.NotNull;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The text of a schedule for the screen.
 *
 * <p>The class has no Android dependency, so the words of a schedule can be
 * checked in a unit test.</p>
 */
public final class ScheduleText {

    private ScheduleText() {
    }

    /**
     * The time of the day of a schedule, as the user reads it.
     *
     * @param minuteOfDay the time of the day, in minutes after midnight.
     * @param locale      the language of the user.
     * @return the time, for example "08:00".
     */
    @NotNull
    public static String timeOfDay(int minuteOfDay, @NotNull Locale locale) {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, (minuteOfDay / 60) % 24);
        calendar.set(Calendar.MINUTE, minuteOfDay % 60);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return new SimpleDateFormat("HH:mm", locale).format(calendar.getTime());
    }

    /**
     * The days of the week of a schedule, as the user reads them.
     *
     * @param daysOfWeek the bit mask of the days.
     * @param locale     the language of the user.
     * @return the names of the days, separated by a comma.
     */
    @NotNull
    public static String daysOfWeek(int daysOfWeek, @NotNull Locale locale) {
        final List<String> names = new ArrayList<>();
        final int[] bits = {
                ScheduleOccurrence.MONDAY, ScheduleOccurrence.TUESDAY,
                ScheduleOccurrence.WEDNESDAY, ScheduleOccurrence.THURSDAY,
                ScheduleOccurrence.FRIDAY, ScheduleOccurrence.SATURDAY,
                ScheduleOccurrence.SUNDAY};
        for (int bit : bits) {
            if ((daysOfWeek & bit) != 0) {
                names.add(dayName(bit, locale));
            }
        }
        if (names.isEmpty()) {
            return "";
        }
        final StringBuilder text = new StringBuilder();
        for (String name : names) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(name);
        }
        return text.toString();
    }

    /**
     * The name of a day of the week in the language of the user.
     *
     * @param bit    the bit of the day.
     * @param locale the language of the user.
     * @return the name of the day.
     */
    @NotNull
    public static String dayName(int bit, @NotNull Locale locale) {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.DAY_OF_WEEK, dayOfWeekOf(bit));
        return new SimpleDateFormat("EEEE", locale).format(calendar.getTime());
    }

    /**
     * The short name of a day of the week in the language of the user.
     *
     * <p>The short name is what fits on a button of the editor of a
     * schedule. It comes from the calendar of the phone, so that it is
     * written in the language of the user and not in the language of the
     * app.</p>
     *
     * @param bit    the bit of the day.
     * @param locale the language of the user.
     * @return the short name of the day, for example "Mon".
     */
    @NotNull
    public static String dayShortName(int bit, @NotNull Locale locale) {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.DAY_OF_WEEK, dayOfWeekOf(bit));
        return new SimpleDateFormat("EEE", locale).format(calendar.getTime());
    }

    /**
     * The number of the calendar for a bit of a day of the week.
     */
    private static int dayOfWeekOf(int bit) {
        switch (bit) {
            case ScheduleOccurrence.MONDAY:
                return Calendar.MONDAY;
            case ScheduleOccurrence.TUESDAY:
                return Calendar.TUESDAY;
            case ScheduleOccurrence.WEDNESDAY:
                return Calendar.WEDNESDAY;
            case ScheduleOccurrence.THURSDAY:
                return Calendar.THURSDAY;
            case ScheduleOccurrence.FRIDAY:
                return Calendar.FRIDAY;
            case ScheduleOccurrence.SATURDAY:
                return Calendar.SATURDAY;
            case ScheduleOccurrence.SUNDAY:
            default:
                return Calendar.SUNDAY;
        }
    }

    /**
     * The date of a moment, as the user reads it.
     *
     * @param millis the moment.
     * @param locale the language of the user.
     * @return the date, for example "04.11.2026".
     */
    @NotNull
    public static String date(long millis, @NotNull Locale locale) {
        return new SimpleDateFormat("dd.MM.yyyy", locale).format(new Date(millis));
    }

    /**
     * The date and the time of a moment, as the user reads it.
     *
     * @param millis the moment.
     * @param locale the language of the user.
     * @return the date and the time, for example "04.11.2026 08:00".
     */
    @NotNull
    public static String dateTime(long millis, @NotNull Locale locale) {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm", locale).format(new Date(millis));
    }

    /**
     * The moment of the next firing of a schedule, as the user reads it.
     *
     * @param schedule the schedule.
     * @param now      the moment of the question.
     * @param zone     the time zone of the user.
     * @return the moment, or 0 when the schedule has no next firing.
     */
    public static long nextFiring(@NotNull ScheduledRecording schedule, long now,
                                  @NotNull TimeZone zone) {
        return ScheduleOccurrence.nextFireAt(schedule.getKind(), schedule.startMinuteOfDay,
                schedule.daysOfWeek, schedule.oneTimeAt, now, zone);
    }
}
