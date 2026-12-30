/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/ConcertInfo.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The concert information that some SiriusXM stations put into the field of
 * the artist.
 *
 * <p>A station of an artist plays the songs of that artist, and the stations
 * of SiriusXM announce the concert of the artist in the field of the artist,
 * for example {@code 10.22.03 Seattle, WA}. The text is a date, optionally
 * followed by the venue and the place of the concert.</p>
 *
 * <p>The detection is strict on purpose. A text that does not start with a
 * date that really exists is not concert information, so that the artists
 * with a number in their name, such as {@code Blink 182}, are not touched.
 * A year on its own is not a date either, because a lonely {@code 1990} does
 * not say anything about a concert and the band {@code The 1975} would be
 * read as one.</p>
 */
public final class ConcertInfo {

    /**
     * A date of the form {@code YYYY-MM-DD}, {@code YYYY.MM.DD} or
     * {@code YYYY/MM/DD}.
     */
    private static final Pattern DATE_YEAR_FIRST =
            Pattern.compile("^(\\d{4})[./-](\\d{1,2})[./-](\\d{1,2})(?![\\d./-])");

    /**
     * A date of the form {@code MM.DD.YY}, {@code MM/DD/YYYY} or
     * {@code MM-DD-YY}. The two numbers may also be the day and the month,
     * because the station does not say in which order they stand.
     */
    private static final Pattern DATE_SEPARATED =
            Pattern.compile("^(\\d{1,2})[./-](\\d{1,2})[./-](\\d{2,4})(?![\\d./-])");

    /**
     * The name of a month, with the letters that may follow it, so that
     * {@code Oct} and {@code October} are both a month.
     */
    private static final String MONTH_NAME =
            "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*";

    /**
     * A date that names the month, for example {@code Oct 22 2003}. The
     * groups are the month, the day and the year.
     */
    private static final Pattern DATE_MONTH_NAME_FIRST = Pattern.compile(
            "^(" + MONTH_NAME + ")\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:\\s*,)?\\s+(\\d{4})\\b",
            Pattern.CASE_INSENSITIVE);

    /**
     * A date that names the month, for example {@code 22 Oct 2003}. The
     * groups are the day, the month and the year.
     */
    private static final Pattern DATE_DAY_MONTH_NAME = Pattern.compile(
            "^(\\d{1,2})(?:st|nd|rd|th)?\\s+(" + MONTH_NAME + ")\\.?,?\\s+(\\d{4})\\b",
            Pattern.CASE_INSENSITIVE);

    /**
     * A date that names the month and puts the year in front, for example
     * {@code 2003 Oct 22}. The groups are the year, the month and the day.
     */
    private static final Pattern DATE_YEAR_MONTH_NAME = Pattern.compile(
            "^((?:19|20)\\d{2})\\s+(" + MONTH_NAME + ")\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b",
            Pattern.CASE_INSENSITIVE);

    /**
     * A date that names the month and puts the year in front, for example
     * {@code 2003 22 Oct}. The groups are the year, the day and the month.
     */
    private static final Pattern DATE_YEAR_DAY_MONTH_NAME = Pattern.compile(
            "^((?:19|20)\\d{2})\\s+(\\d{1,2})(?:st|nd|rd|th)?\\s+(" + MONTH_NAME + ")\\.?\\b",
            Pattern.CASE_INSENSITIVE);

    /**
     * A year at the beginning of the text with something behind it, for
     * example {@code 1990 Honolulu}. A lonely year is no date, because it
     * does not say that a concert is announced.
     */
    private static final Pattern LEADING_YEAR =
            Pattern.compile("^((?:19|20)\\d{2})\\s+\\S");

    /**
     * The length of the date at the beginning of the text.
     *
     * <p>Some streams of the SiriusXM channels write the concert of the
     * artist in front of the name of the song, for example
     * {@code 1992-12-16 Not Fade Away}. The text behind the date is then the
     * name of the song and not the venue of the concert, so the date has to
     * be found on its own.</p>
     *
     * @param text the text of the station
     * @return the number of characters of the date, 0 when the text does not
     *         begin with a date that really exists
     */
    public static int datePrefixLength(@Nullable String text) {
        if (text == null) {
            return 0;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }

        DateMatch match = readDate(trimmed);
        return match == null ? 0 : match.dateText.length();
    }

    private final String dateText;
    private final String venueText;

    private ConcertInfo(@NotNull String dateText, @NotNull String venueText) {
        this.dateText = dateText;
        this.venueText = venueText;
    }

    /**
     * Reads the concert information out of the field of the artist.
     *
     * @param artistField the text that the station sent as the artist
     * @return the concert information, or {@code null} when the text is not
     *         concert information
     */
    @Nullable
    public static ConcertInfo parse(@Nullable String artistField) {
        if (artistField == null) {
            return null;
        }
        String text = artistField.trim();
        if (text.isEmpty()) {
            return null;
        }

        DateMatch match = readDate(text);
        if (match == null) {
            return null;
        }
        return new ConcertInfo(match.dateText, match.venueText);
    }

    /**
     * Reads concert information of the form {@code venue, place date}, the
     * shape used by some artist-owned internet radio streams. The date is
     * still validated by the same rules as a date at the start; the words in
     * front of it are kept as the venue rather than being cut or guessed.
     */
    @Nullable
    public static ConcertInfo parseVenueThenDate(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int index = trimmed.lastIndexOf(' ');
        while (index > 0) {
            String tail = trimmed.substring(index + 1).trim();
            DateMatch match = tail.isEmpty() ? null : readDate(tail);
            if (match != null && match.venueText.isEmpty()) {
                String venue = trimmed.substring(0, index).trim();
                if (!venue.isEmpty()) {
                    return new ConcertInfo(match.dateText, venue);
                }
            }
            index = trimmed.lastIndexOf(' ', index - 1);
        }
        return null;
    }

    /**
     * The date of the concert, for example {@code 10.22.03}.
     */
    @NotNull
    public String getDateText() {
        return dateText;
    }

    /**
     * The venue and the place of the concert, for example
     * {@code Seattle, WA}. Empty when the station did not name a place.
     */
    @NotNull
    public String getVenueText() {
        return venueText;
    }

    /**
     * The complete text of the concert, the date and the venue together. This
     * is the text that is put into the title of the song.
     */
    @NotNull
    public String getFullText() {
        return venueText.isEmpty() ? dateText : dateText + " " + venueText;
    }

    /**
     * The date at the beginning of a text and the text behind it.
     *
     * <p>Every form of a date is read here, so that the reading of the
     * concert and the finding of the length of the date cannot go apart.</p>
     */
    private static final class DateMatch {

        private final String dateText;
        private final String venueText;

        DateMatch(@NotNull String dateText, @NotNull String venueText) {
            this.dateText = dateText;
            this.venueText = venueText;
        }
    }

    /**
     * Reads the date at the beginning of a text.
     *
     * <p>The forms are tried in the order that they are written down. A form
     * whose numbers do not make a date that exists ends the search, so that
     * a text like {@code 13.45.99} is not read as another form.</p>
     *
     * @param text the text of the station
     * @return the date and the venue, or {@code null} when the text does not
     *         begin with a date that really exists
     */
    @Nullable
    private static DateMatch readDate(@NotNull String text) {
        Matcher separated = DATE_SEPARATED.matcher(text);
        if (separated.find()) {
            int first = Integer.parseInt(separated.group(1));
            int second = Integer.parseInt(separated.group(2));
            int year = parseYear(separated.group(3));
            // The station does not say in which order the two numbers stand,
            // so both orders are allowed. A date that cannot exist in either
            // order is no date at all.
            if (isValidDate(year, first, second) || isValidDate(year, second, first)) {
                return new DateMatch(separated.group(), text.substring(separated.end()).trim());
            }
            return null;
        }

        Matcher yearFirst = DATE_YEAR_FIRST.matcher(text);
        if (yearFirst.find()) {
            int year = Integer.parseInt(yearFirst.group(1));
            int month = Integer.parseInt(yearFirst.group(2));
            int day = Integer.parseInt(yearFirst.group(3));
            if (isValidDate(year, month, day)) {
                return new DateMatch(yearFirst.group(), text.substring(yearFirst.end()).trim());
            }
            return null;
        }

        Matcher monthFirst = DATE_MONTH_NAME_FIRST.matcher(text);
        if (monthFirst.find()) {
            int month = monthNumber(monthFirst.group(1));
            int day = Integer.parseInt(monthFirst.group(2));
            int year = Integer.parseInt(monthFirst.group(3));
            if (isValidDate(year, month, day)) {
                return new DateMatch(monthFirst.group(), text.substring(monthFirst.end()).trim());
            }
            return null;
        }

        Matcher dayFirst = DATE_DAY_MONTH_NAME.matcher(text);
        if (dayFirst.find()) {
            int day = Integer.parseInt(dayFirst.group(1));
            int month = monthNumber(dayFirst.group(2));
            int year = Integer.parseInt(dayFirst.group(3));
            if (isValidDate(year, month, day)) {
                return new DateMatch(dayFirst.group(), text.substring(dayFirst.end()).trim());
            }
            return null;
        }

        Matcher yearMonthName = DATE_YEAR_MONTH_NAME.matcher(text);
        if (yearMonthName.find()) {
            int year = Integer.parseInt(yearMonthName.group(1));
            int month = monthNumber(yearMonthName.group(2));
            int day = Integer.parseInt(yearMonthName.group(3));
            if (isValidDate(year, month, day)) {
                return new DateMatch(yearMonthName.group(),
                        text.substring(yearMonthName.end()).trim());
            }
            return null;
        }

        Matcher yearDayMonthName = DATE_YEAR_DAY_MONTH_NAME.matcher(text);
        if (yearDayMonthName.find()) {
            int year = Integer.parseInt(yearDayMonthName.group(1));
            int day = Integer.parseInt(yearDayMonthName.group(2));
            int month = monthNumber(yearDayMonthName.group(3));
            if (isValidDate(year, month, day)) {
                return new DateMatch(yearDayMonthName.group(),
                        text.substring(yearDayMonthName.end()).trim());
            }
            return null;
        }

        Matcher leadingYear = LEADING_YEAR.matcher(text);
        if (leadingYear.find()) {
            // The venue begins behind the year, not behind the first letter
            // of the venue.
            return new DateMatch(leadingYear.group(1),
                    text.substring(leadingYear.end(1)).trim());
        }

        return null;
    }

    /**
     * The number of the month that a name of a month stands for.
     */
    private static int monthNumber(@NotNull String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        StringBuilder letters = new StringBuilder(3);
        for (int i = 0; i < lower.length() && letters.length() < 3; i++) {
            char c = lower.charAt(i);
            if (c >= 'a' && c <= 'z') {
                letters.append(c);
            }
        }
        switch (letters.toString()) {
            case "jan":
                return 1;
            case "feb":
                return 2;
            case "mar":
                return 3;
            case "apr":
                return 4;
            case "may":
                return 5;
            case "jun":
                return 6;
            case "jul":
                return 7;
            case "aug":
                return 8;
            case "sep":
                return 9;
            case "oct":
                return 10;
            case "nov":
                return 11;
            case "dec":
                return 12;
            default:
                return 0;
        }
    }

    /**
     * A year of two digits is a year of the past century or of this one. The
     * concerts of the stations are in the past, so a year of 70 or more is in
     * the last century.
     */
    private static int parseYear(@NotNull String text) {
        int value = Integer.parseInt(text);
        if (text.length() == 2) {
            return value >= 70 ? 1900 + value : 2000 + value;
        }
        return value;
    }

    private static boolean isValidDate(int year, int month, int day) {
        if (year < 1900 || year > 2099) {
            return false;
        }
        if (month < 1 || month > 12) {
            return false;
        }
        if (day < 1) {
            return false;
        }
        return day <= daysInMonth(year, month);
    }

    private static int daysInMonth(int year, int month) {
        switch (month) {
            case 2:
                return isLeapYear(year) ? 29 : 28;
            case 4:
            case 6:
            case 9:
            case 11:
                return 30;
            default:
                return 31;
        }
    }

    private static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }
}
