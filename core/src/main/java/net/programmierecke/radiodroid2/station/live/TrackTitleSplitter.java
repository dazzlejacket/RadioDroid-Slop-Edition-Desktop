/*
 * Ported from RadioDroid (radiodroid-modern) station/live/TrackTitleSplitter.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Splits the title of the currently played track into the artist and the
 * track name.
 *
 * <p>Internet radio stations send the current track in the ICY metadata, the
 * ID3 tags of the stream or in the HLS playlist. The most common format is
 * {@code "Artist - Track"}, but the separator differs between stations, so it
 * is configurable.</p>
 *
 * <p>The class deliberately does not guess: when the title does not contain a
 * known separator, the whole title is the track name and the artist stays
 * empty. Reporting the title as the artist would show "Title - Title" in the
 * notification and would scrobble the title as the artist.</p>
 *
 * <p>Many stations put their own name in front of the title - "BBC Radio 4 -
 * Song". That name is not the artist of the track, so it is removed before
 * the title is split.</p>
 *
 * <p>No Android dependency, so the logic can be unit tested.
 */
public final class TrackTitleSplitter {

    /**
     * The separator that is used when nothing else is configured.
     */
    public static final String DEFAULT_SEPARATOR = " - ";

    /**
     * Separators in the preference are separated by this character, so a
     * separator itself can contain a comma.
     */
    public static final String SEPARATOR_LIST_DELIMITER = ";";

    /**
     * The separators that are tried when the user did not configure any.
     *
     * <p>They are the formats that the stations of the different countries
     * use: the hyphen, the en dash, the em dash, the pipe, the double colon
     * and the underscore. The spaces belong to the separator, so that a word
     * like "Jazz-Soul" is not mistaken for an artist and a track.</p>
     */
    public static final List<String> DEFAULT_SEPARATORS =
            Collections.unmodifiableList(Arrays.asList(
                    " - ",
                    " – ",
                    " — ",
                    " | ",
                    " :: ",
                    " _ "));

    private TrackTitleSplitter() {
    }

    /**
     * The result of a split.
     */
    public static final class Result {
        private final String artist;
        private final String track;
        private final boolean hasArtist;

        Result(String artist, String track, boolean hasArtist) {
            this.artist = artist;
            this.track = track;
            this.hasArtist = hasArtist;
        }

        /**
         * @return the artist, empty when the title did not contain a separator
         */
        public String getArtist() {
            return artist;
        }

        /**
         * @return the track name; the whole title when no artist was found
         */
        public String getTrack() {
            return track;
        }

        /**
         * @return true when an artist could be determined
         */
        public boolean hasArtist() {
            return hasArtist;
        }
    }

    /**
     * Reads the separators from the value of the preference.
     *
     * <p>The value is a list of separators separated by a semicolon, for
     * example {@code " - ; |"}. The separators are used as they are written,
     * so that the spaces around them count - a separator with spaces does not
     * split "Jazz-Soul". An empty or missing value falls back to the default
     * separators.</p>
     */
    public static List<String> parseSeparators(@Nullable String preferenceValue) {
        List<String> separators = new ArrayList<>();

        if (preferenceValue != null) {
            for (String part : preferenceValue.split(SEPARATOR_LIST_DELIMITER)) {
                // A part that has nothing but spaces in it is no separator.
                if (!part.trim().isEmpty() && !separators.contains(part)) {
                    separators.add(part);
                }
            }
        }

        if (separators.isEmpty()) {
            separators.addAll(DEFAULT_SEPARATORS);
        }

        return separators;
    }

    /**
     * Removes the characters that the stations pad the metadata with and
     * collapses repeated whitespace.
     */
    public static String normalize(@Nullable String rawText) {
        if (rawText == null) {
            return "";
        }

        String text = rawText.replace("\0", "").trim();

        // Collapse repeated whitespace, but keep the text readable.
        StringBuilder builder = new StringBuilder(text.length());
        boolean previousWasSpace = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isSpace = Character.isWhitespace(c);
            if (isSpace) {
                if (!previousWasSpace && builder.length() > 0) {
                    builder.append(' ');
                }
            } else {
                builder.append(c);
            }
            previousWasSpace = isSpace;
        }

        return builder.toString().trim();
    }

    /**
     * Splits the title into artist and track.
     *
     * @param rawTitle   the title as it was sent by the station
     * @param separators the separators to try, in order
     */
    public static Result split(@Nullable String rawTitle, @Nullable List<String> separators) {
        String title = normalize(rawTitle);
        if (title.isEmpty()) {
            return new Result("", "", false);
        }
        return splitNormalized(title, separators);
    }

    /**
     * Splits the title into artist and track, and knows the name of the
     * station.
     *
     * <p>A station that puts its own name in front of the title does not
     * report an artist with it. The name is removed first, so that it is
     * not shown as the artist of the track.</p>
     *
     * @param rawTitle    the title as it was sent by the station
     * @param separators  the separators to try, in order
     * @param stationName the name of the station, may be empty
     */
    public static Result split(@Nullable String rawTitle,
                               @Nullable List<String> separators,
                               @Nullable String stationName) {
        String title = normalize(rawTitle);
        if (title.isEmpty()) {
            return new Result("", "", false);
        }
        title = removeStationName(title, stationName, separators);
        if (title.isEmpty()) {
            return new Result("", "", false);
        }
        return splitNormalized(title, separators);
    }

    /**
     * Splits the title with the default separators.
     */
    public static Result split(@Nullable String rawTitle) {
        return split(rawTitle, DEFAULT_SEPARATORS);
    }

    /**
     * Removes the name of the station from the front of the title.
     *
     * <p>The name is only removed when a separator follows it, so that a
     * title that merely starts the same way is left alone.</p>
     */
    @NotNull
    private static String removeStationName(@NotNull String title,
                                            @Nullable String stationName,
                                            @Nullable List<String> separators) {
        if (stationName == null || separators == null) {
            return title;
        }
        String name = normalize(stationName);
        if (name.isEmpty() || name.length() >= title.length()) {
            return title;
        }
        if (!title.regionMatches(true, 0, name, 0, name.length())) {
            return title;
        }

        String rest = title.substring(name.length());
        for (String separator : separators) {
            if (separator == null || separator.isEmpty()) {
                continue;
            }
            if (rest.startsWith(separator)) {
                return normalize(rest.substring(separator.length()));
            }
        }
        return title;
    }

    /**
     * Splits a title that is already normalized.
     */
    private static Result splitNormalized(@NotNull String title, @Nullable List<String> separators) {
        if (separators != null) {
            for (String separator : separators) {
                if (separator == null || separator.isEmpty()) {
                    continue;
                }
                int index = title.indexOf(separator);
                if (index < 0) {
                    continue;
                }

                String artist = normalize(title.substring(0, index));
                String track = normalize(title.substring(index + separator.length()));

                if (artist.isEmpty() || track.isEmpty()) {
                    // The separator is at the start or at the end of the title,
                    // so it does not separate an artist from a track.
                    continue;
                }

                if (!looksLikeArtist(artist)) {
                    // Something like "12. Song" would produce the artist
                    // "12.", which is a guess and not an artist.
                    continue;
                }

                return new Result(artist, track, true);
            }
        }

        // No usable separator was found: the whole title is the track and the
        // artist stays unknown.
        return new Result("", title, false);
    }

    /**
     * Builds the text that is shown as the title of the notification and of
     * the media session: "Track - Artist".
     *
     * @param track  the track name
     * @param artist the artist, may be empty
     */
    public static String formatTrackAndArtist(@Nullable String track, @Nullable String artist) {
        String normalizedTrack = normalize(track);
        String normalizedArtist = normalize(artist);

        if (normalizedArtist.isEmpty()) {
            return normalizedTrack;
        }
        if (normalizedTrack.isEmpty()) {
            return normalizedArtist;
        }
        return normalizedTrack + DEFAULT_SEPARATOR + normalizedArtist;
    }

    /**
     * A very rough check whether the part in front of the separator can be an
     * artist name. It only rejects values that cannot be an artist at all, so
     * that no wrong guess is made.
     */
    public static boolean looksLikeArtist(String artist) {
        boolean hasLetter = false;
        for (int i = 0; i < artist.length(); i++) {
            if (Character.isLetterOrDigit(artist.charAt(i))) {
                hasLetter = true;
                break;
            }
        }
        if (!hasLetter) {
            // Something like "***" or "..." is not an artist.
            return false;
        }

        // A value that only consists of digits and punctuation is most likely
        // a track number and not an artist.
        boolean onlyDigitsAndPunctuation = true;
        for (int i = 0; i < artist.length(); i++) {
            char c = artist.charAt(i);
            if (!Character.isDigit(c) && !Character.isWhitespace(c) && !isPunctuation(c)) {
                onlyDigitsAndPunctuation = false;
                break;
            }
        }
        return !onlyDigitsAndPunctuation;
    }

    private static boolean isPunctuation(char c) {
        return c == '.' || c == ',' || c == '-' || c == '_' || c == ':' || c == ';'
                || c == ')' || c == '(' || c == '/' || c == '\\' || c == '\'' || c == '"'
                || c == '!' || c == '?' || c == '#' || c == '*';
    }
}
