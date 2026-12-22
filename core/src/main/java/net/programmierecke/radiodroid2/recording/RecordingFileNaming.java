/*
 * Ported from RadioDroid (radiodroid-modern) recording/RecordingFileNaming.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The name of a recording file.
 *
 * <p>A recording that only carries the name of the station is hard to find
 * later. When the station reports the artist and the title of the track, the
 * name of the file carries them, so that the recording can be found again
 * with the name of the song.</p>
 *
 * <p>The class is pure, so the rules of the file names can be checked in a
 * unit test.</p>
 */
public final class RecordingFileNaming {

    /** The characters that are not allowed in the name of a file. */
    private static final String ILLEGAL_CHARACTERS = "/\\:*?\"<>|";

    /** The longest name that is used, so that the file system accepts it. */
    public static final int MAX_NAME_LENGTH = 120;

    /**
     * The longest name in bytes, so that the file system accepts it.
     *
     * <p>The limit of the file system counts the bytes and not the characters.
     * A name of Chinese, Japanese or Korean characters is three bytes per
     * character, so a name of 120 characters can be 360 bytes long. Such a name
     * is refused by the file system, and the recording is lost.</p>
     *
     * <p>The room that is left is for the extension of the file, which is added
     * after the name.</p>
     */
    public static final int MAX_NAME_BYTES = 240;

    private RecordingFileNaming() {
    }

    /**
     * Builds the name of a recording file.
     *
     * @param stationName  the name of the station.
     * @param artist       the artist of the track, or {@code null}.
     * @param track        the title of the track, or {@code null}.
     * @param timestamp    the time of the recording.
     * @return the name of the file, without a file extension.
     */
    @NotNull
    public static String buildName(@Nullable String stationName, @Nullable String artist,
                                   @Nullable String track, long timestamp) {
        String artistPart = clean(artist);
        String trackPart = clean(track);
        String stationPart = clean(stationName);

        StringBuilder builder = new StringBuilder();
        if (!artistPart.isEmpty()) {
            builder.append(artistPart);
            if (!trackPart.isEmpty()) {
                builder.append(" - ");
            }
        }
        if (!trackPart.isEmpty()) {
            builder.append(trackPart);
        } else if (!stationPart.isEmpty()) {
            builder.append(stationPart);
        }

        if (builder.length() == 0) {
            builder.append("RadioDroid");
        }

        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date(timestamp));
        String name = builder + " (" + stamp + ")";
        return trimToLimit(name);
    }

    /**
     * Builds the name of a recording file of a programme that the user named.
     *
     * <p>The name of the programme comes first, so that the file of a show
     * can be found again by the name of the show. The artist and the track
     * are added when the station reported them.</p>
     *
     * @param programName  the name of the programme that the user gave.
     * @param artist       the artist of the track, or {@code null}.
     * @param track        the title of the track, or {@code null}.
     * @param timestamp    the time of the recording.
     * @return the name of the file, without a file extension.
     */
    @NotNull
    public static String buildNameOfAProgram(@Nullable String programName, @Nullable String artist,
                                             @Nullable String track, long timestamp) {
        final String programPart = clean(programName);
        final String artistPart = clean(artist);
        final String trackPart = clean(track);

        StringBuilder builder = new StringBuilder();
        if (!programPart.isEmpty()) {
            builder.append(programPart);
        }
        if (!artistPart.isEmpty()) {
            appendPart(builder, artistPart);
        }
        if (!trackPart.isEmpty()) {
            appendPart(builder, trackPart);
        }
        if (builder.length() == 0) {
            builder.append("RadioDroid");
        }

        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date(timestamp));
        return trimToLimit(builder + " (" + stamp + ")");
    }

    /**
     * Adds a part to a name, with the sign that separates the parts.
     */
    private static void appendPart(@NotNull StringBuilder builder, @NotNull String part) {
        if (builder.length() > 0) {
            builder.append(" - ");
        }
        builder.append(part);
    }

    /**
     * The name formats that the settings offer, with the exact stored values of
     * RadioDroid so a backup keeps the user's choice.
     */
    public static final String NAME_FORMAT_STATION_ARTIST_TRACK_DATE_TIME =
            "${station}_${artist}_${track}_${date}_${time}";
    public static final String NAME_FORMAT_STATION_ARTIST_TRACK = "${station}_${artist}_${track}";
    public static final String NAME_FORMAT_STATION_DATE_TIME = "${station}_${date}_${time}";
    public static final String NAME_FORMAT_INDEX_STATION_DATE = "${index}_${station}_${date}";

    /**
     * Builds the name of a recording file from the format of the settings.
     *
     * <p>RadioDroid uses this format when the station reports no artist and no
     * track; the tokens take the values as they are, an empty artist or track
     * leaves the place empty, exactly as RadioDroid's named-args formatter
     * does. The result is cleaned of the characters that a file name must not
     * carry and shortened to the limits of the file system.</p>
     *
     * @param template   one of the {@code NAME_FORMAT_*} values.
     * @param stationName the name of the station.
     * @param artist      the artist of the track, or {@code null}.
     * @param track       the title of the track, or {@code null}.
     * @param timestamp   the time of the recording.
     * @param index       the running number of the recording.
     * @return the name of the file, without a file extension.
     */
    @NotNull
    public static String buildNameFromTemplate(@Nullable String template, @Nullable String stationName,
                                               @Nullable String artist, @Nullable String track,
                                               long timestamp, int index) {
        String chosen = template == null || template.trim().isEmpty()
                ? NAME_FORMAT_STATION_ARTIST_TRACK_DATE_TIME : template.trim();
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(timestamp));
        String time = new SimpleDateFormat("HH-mm", Locale.US).format(new Date(timestamp));
        String name = chosen
                .replace("${station}", stationName == null ? "" : stationName)
                .replace("${artist}", artist == null ? "" : artist)
                .replace("${track}", track == null ? "" : track)
                .replace("${date}", date)
                .replace("${time}", time)
                .replace("${index}", Integer.toString(Math.max(0, index)));
        if (name.trim().isEmpty()) {
            return buildName(stationName, artist, track, timestamp);
        }
        return trimToLimit(clean(name));
    }

    /**
     * Builds the name of a saved part of the stream (the time shift clip).
     *
     * <p>RadioDroid names a clip after the station, the moment and the length,
     * so a saved part can be found again later.</p>
     *
     * @param stationName the name of the station.
     * @param lengthMillis how much audio the clip holds.
     * @param timestamp    the time the clip was saved.
     * @return the name of the file, without a file extension.
     */
    @NotNull
    public static String buildClipName(@Nullable String stationName, long lengthMillis,
                                       long timestamp) {
        String stationPart = clean(stationName);
        if (stationPart.isEmpty()) {
            stationPart = "RadioDroid";
        }
        String stamp = new SimpleDateFormat("yyyy-MM-dd - HH-mm", Locale.US)
                .format(new Date(timestamp));
        String raw = stationPart + " - " + stamp + " - " + formatClipLength(lengthMillis);
        // The length carries a colon in RadioDroid's "M:SS" shape, which the
        // file system of the desktop refuses; clean() takes it out.
        return trimToLimit(clean(raw));
    }

    /**
     * The length of a clip the way RadioDroid writes it: whole minutes as
     * "N min", anything else as "M:SS".
     */
    @NotNull
    public static String formatClipLength(long lengthMillis) {
        long seconds = Math.max(0L, lengthMillis) / 1000L;
        long minutes = seconds / 60L;
        if (minutes > 0L && seconds % 60L == 0L) {
            return minutes + " min";
        }
        return minutes + "." + String.format(Locale.US, "%02d", seconds % 60L);
    }

    /**
     * Removes the characters that a file name must not carry.
     */
    @NotNull
    public static String clean(@Nullable String value) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (ILLEGAL_CHARACTERS.indexOf(c) >= 0 || Character.isISOControl(c)) {
                builder.append('_');
            } else {
                builder.append(c);
            }
        }
        return builder.toString().trim();
    }

    /**
     * Shortens a name so that it stays inside the limit.
     *
     * <p>The name is shortened by characters and by bytes, because the file
     * system counts the bytes of a name.</p>
     */
    @NotNull
    private static String trimToLimit(@NotNull String name) {
        String shortened = (name.length() <= MAX_NAME_LENGTH)
                ? name
                : cutAtCharacter(name, MAX_NAME_LENGTH);
        return trimToByteLimit(shortened, MAX_NAME_BYTES);
    }

    /**
     * Cuts a name at the given place.
     *
     * <p>A character that is written with two characters belongs together, so
     * it is never cut in half. The name would carry a broken character
     * otherwise, and the file system would not take it.</p>
     */
    @NotNull
    private static String cutAtCharacter(@NotNull String name, int maxChars) {
        int end = Math.min(name.length(), maxChars);
        if (end > 0 && end < name.length() && Character.isHighSurrogate(name.charAt(end - 1))) {
            // The character behind the cut belongs to the one before it, so
            // the one before it is dropped.
            end--;
        }
        return name.substring(0, end);
    }

    /**
     * Shortens a name so that it stays inside the limit of the bytes.
     *
     * <p>A character is never cut in half, so that the name stays readable and
     * the file system still accepts it.</p>
     */
    @NotNull
    private static String trimToByteLimit(@NotNull String name, int maxBytes) {
        if (name.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return name;
        }
        int end = name.length();
        while (end > 0) {
            end--;
            if (name.substring(0, end).getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
                break;
            }
        }
        return cutAtCharacter(name, end);
    }
}
