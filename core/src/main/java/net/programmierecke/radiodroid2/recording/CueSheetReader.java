/*
 * Ported from RadioDroid (radiodroid-modern) recording/CueSheetReader.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Reads the list of the songs of a recording out of a cue sheet.
 *
 * <p>A cue sheet is the way that a player that knows the songs of a file is
 * told about them: the file itself stays the same, and the songs are in a
 * file next to it. The app writes the cue sheet of a recording, and it reads
 * it again, so that the songs of a recording can be shown in the app
 * itself.</p>
 *
 * <p>The class has no Android dependency, so that the rules can be checked in
 * a unit test.</p>
 */
public final class CueSheetReader {

    /** The number of the frames of a cue sheet in a second. */
    private static final long FRAMES_IN_A_SECOND = 75L;

    private CueSheetReader() {
        // A class of decisions, not of things.
    }

    /**
     * Reads the songs of a recording out of a cue sheet.
     *
     * <p>A cue sheet that is broken is not a reason to lose the songs that
     * can be read: the rows that cannot be understood are left out, and the
     * rows that can be understood are kept.</p>
     *
     * @param cueSheet the text of the cue sheet, may be null.
     * @return the songs of the recording. The list is empty when the cue
     *         sheet holds no song that can be read.
     */
    @NotNull
    public static RecordingTimeline read(@Nullable String cueSheet) {
        final RecordingTimeline timeline = new RecordingTimeline();
        if (cueSheet == null || cueSheet.isEmpty()) {
            return timeline;
        }

        String title = "";
        String artist = "";
        long offsetMillis = -1L;
        boolean inATrack = false;

        for (String rawLine : cueSheet.split("\\r?\\n")) {
            final String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.regionMatches(true, 0, "TRACK", 0, 5)) {
                // A new song begins. The one before it is put in the list.
                if (inATrack && offsetMillis >= 0L && !title.isEmpty()) {
                    timeline.add(offsetMillis, artist, title);
                }
                title = "";
                artist = "";
                offsetMillis = -1L;
                inATrack = true;
                continue;
            }
            if (!inATrack) {
                continue;
            }
            if (line.regionMatches(true, 0, "TITLE", 0, 5)) {
                title = theTextOf(line, 5);
            } else if (line.regionMatches(true, 0, "PERFORMER", 0, 9)) {
                artist = theTextOf(line, 9);
            } else if (line.regionMatches(true, 0, "INDEX", 0, 5)) {
                final long millis = theMomentOf(line);
                if (millis >= 0L) {
                    offsetMillis = millis;
                }
            }
        }

        if (inATrack && offsetMillis >= 0L && !title.isEmpty()) {
            timeline.add(offsetMillis, artist, title);
        }

        return timeline;
    }

    /**
     * The text of a line of a cue sheet, without the name of the field and
     * without the quotes.
     */
    @NotNull
    private static String theTextOf(@NotNull String line, int nameLength) {
        String value = line.substring(Math.min(nameLength, line.length())).trim();
        if (value.startsWith("\"")) {
            value = value.substring(1);
        }
        if (value.endsWith("\"")) {
            value = value.substring(0, value.length() - 1);
        }
        return value.trim();
    }

    /**
     * The moment of a line of a cue sheet that says where a song begins.
     *
     * <p>The moment is written as the hours, the minutes and the seconds and
     * the frames inside of the second. A cue sheet counts seventy-five frames
     * in a second.</p>
     *
     * @return the moment in milliseconds, or -1 when the line does not say.
     */
    private static long theMomentOf(@NotNull String line) {
        // The line looks like "INDEX 01 03:00:00": minutes, seconds, frames.
        final String[] words = line.trim().split("\\s+");
        if (words.length == 0) {
            return -1L;
        }
        final String[] parts = words[words.length - 1].split(":");
        if (parts.length != 3) {
            return -1L;
        }
        try {
            final long minutes = Long.parseLong(parts[0].trim());
            final long seconds = Long.parseLong(parts[1].trim());
            final long frames = Long.parseLong(parts[2].trim());
            if (minutes < 0 || seconds < 0 || seconds >= 60 || frames < 0
                    || frames >= FRAMES_IN_A_SECOND) {
                return -1L;
            }
            final long millis = ((minutes * 60L) + seconds) * 1000L
                    + ((frames * 1000L) / FRAMES_IN_A_SECOND);
            return Math.max(0L, millis);
        } catch (NumberFormatException notANumber) {
            return -1L;
        }
    }

    /**
     * The name of the kind of the file of a recording, for the log.
     */
    @NotNull
    public static String theNameOfTheFile(@Nullable String cueSheet) {
        if (cueSheet == null) {
            return "";
        }
        for (String rawLine : cueSheet.split("\\r?\\n")) {
            final String line = rawLine.trim();
            if (line.regionMatches(true, 0, "FILE", 0, 4)) {
                // The line looks like "FILE "Show.mp3" WAVE". The name of the
                // file is the text between the two quotes.
                final int first = line.indexOf('"');
                final int last = line.lastIndexOf('"');
                if (first >= 0 && last > first) {
                    return line.substring(first + 1, last).trim();
                }
                return theTextOf(line, 4);
            }
        }
        return "";
    }

    /**
     * The moment as the minutes and the seconds of it.
     */
    @NotNull
    public static String formatTheTime(long millis) {
        return RecordingTimeline.formatTheTime(millis);
    }

    /**
     * The name of the kind of the file, for the log.
     */
    @NotNull
    public static String describe(@Nullable RecordingTimeline timeline) {
        if (timeline == null) {
            return "";
        }
        return String.format(Locale.US, "%d songs", timeline.size());
    }
}
