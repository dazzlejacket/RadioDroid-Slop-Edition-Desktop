/*
 * Ported from RadioDroid (radiodroid-modern) recording/RecordingTimeline.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.recording;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The songs of a recording, and the moment at which each of them begins.
 *
 * <p>A recording of a radio show is a long file, and the file itself says
 * nothing about the songs that are in it. The station sends the name of the
 * song with the stream, and the capture of the recording reads it; this
 * class holds the list of the songs and the moment at which each of them
 * begins, measured from the beginning of the recording.</p>
 *
 * <p>The station sends the name of the song again and again, in every block
 * of the metadata. Only the change of the name is a new song, and this
 * class keeps one row per song.</p>
 *
 * <p>The class holds the list and the writing of it, and nothing that
 * belongs to Android, so that it can be checked in a unit test.</p>
 */
public final class RecordingTimeline {

    /**
     * The station repeats the name of the current song every few seconds.
     * A consecutive row with the same text is therefore the same song for a
     * long while; only after several minutes can it be a new play of the
     * same song.
     */
    private static final long THE_SAME_SONG = 5L * 60L * 1000L;

    /**
     * The place of a song in the file, when the place is not known.
     */
    public static final long NO_BYTE_OFFSET = -1L;

    /**
     * One song of a recording.
     */
    public static final class Entry {

        /** The moment at which the song begins, from the start of the recording. */
        public final long offsetMillis;

        /**
         * The place in the file of the recording at which the song begins.
         *
         * <p>The place is the truth: the time of the clock counts the seconds
         * that a stream that broke is missing from the file, and the place
         * does not. A place of -1 means that the place is not known.</p>
         */
        public final long byteOffset;

        /** The artist of the song, or an empty string. */
        public final String artist;

        /** The title of the song. */
        public final String title;

        Entry(long offsetMillis, long byteOffset, @NotNull String artist, @NotNull String title) {
            this.offsetMillis = offsetMillis;
            this.byteOffset = byteOffset;
            this.artist = artist;
            this.title = title;
        }

        /**
         * How long the song lasts.
         *
         * @param untilMillis the moment at which the next song begins, or the
         *                     end of the recording for the last song.
         * @return the length of the song in milliseconds.
         */
        public long getDurationMillis(long untilMillis) {
            final long length = untilMillis - offsetMillis;
            return (length > 0L) ? length : 0L;
        }

        @NotNull
        @Override
        public String toString() {
            return (artist.isEmpty() ? title : artist + " - " + title)
                    + " at " + formatTheTime(offsetMillis);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    /**
     * Adds a song to the timeline.
     *
     * <p>A song without a title is ignored: the station sends the name of
     * the artist and the name of the title in two fields, and a station that
     * sends only the artist has not said which song is playing.</p>
     *
     * <p>A song that is the same as the song before it is ignored as well:
     * the station repeats the name of the song in every block of the
     * metadata, and every repetition would be a new row.</p>
     *
     * @param offsetMillis the moment at which the song begins, from the
     *                     start of the recording.
     * @param artist       the artist of the song, or {@code null}.
     * @param title        the title of the song, or {@code null}.
     * @return true when the song was added.
     */
    public boolean add(long offsetMillis, @Nullable String artist, @Nullable String title) {
        return add(offsetMillis, NO_BYTE_OFFSET, artist, title);
    }

    /**
     * Adds a song to the timeline, with the place in the file at which it
     * begins.
     *
     * <p>The place is the place in the file of the recording, counted from
     * the beginning of the file. The time of the clock is kept as well, for
     * the case that the frames of the file are not known.</p>
     *
     * @param offsetMillis the moment at which the song begins, from the
     *                     start of the recording.
     * @param byteOffset   the place in the file at which the song begins, or
     *                     {@link #NO_BYTE_OFFSET} when it is not known.
     * @param artist       the artist of the song, or {@code null}.
     * @param title        the title of the song, or {@code null}.
     * @return true when the song was added.
     */
    public boolean add(long offsetMillis, long byteOffset,
                       @Nullable String artist, @Nullable String title) {
        final String cleanTitle = (title == null) ? "" : title.trim();
        if (cleanTitle.isEmpty()) {
            return false;
        }
        final String cleanArtist = (artist == null) ? "" : artist.trim();
        // The first song begins at the beginning of the recording, even when
        // the station says its name a little later: the audio of the first
        // seconds is that song.
        final long offset = entries.isEmpty() ? 0L : ((offsetMillis > 0L) ? offsetMillis : 0L);

        if (!entries.isEmpty()) {
            final Entry last = entries.get(entries.size() - 1);
            final boolean sameSong = last.title.equalsIgnoreCase(cleanTitle)
                    && last.artist.equalsIgnoreCase(cleanArtist);
            if (sameSong && (offset - last.offsetMillis) < THE_SAME_SONG) {
                return false;
            }
        }

        entries.add(new Entry(offset, byteOffset, cleanArtist, cleanTitle));
        return true;
    }

    /**
     * The timeline with the times of the audio.
     *
     * <p>The songs of a recording are found in the metadata of the stream,
     * and the metadata sits in the stream at a known place. The time of the
     * clock is not the time of the audio: a stream that broke and was opened
     * again loses seconds that the clock counts and the file does not have.
     * The time of every song is therefore taken from the frames of the file,
     * so that the time of a song is the moment at which the song is really
     * heard in the recording.</p>
     *
     * <p>When the frames of the file are not known, the time of the clock is
     * kept. A time that is not known is better than a time that is wrong.</p>
     *
     * @param timing       the time of the places of the file.
     * @param bytesBeforeTheAudio the number of the bytes that stand in front
     *                     of the audio in the file: the bytes of the tag that
     *                     names the recording and the bytes that were left
     *                     out at the beginning.
     * @return the timeline with the times of the audio.
     */
    @NotNull
    public RecordingTimeline withTheTimesOfTheAudio(@NotNull AudioFrameTiming timing,
                                                     long bytesBeforeTheAudio) {
        if (!timing.knowsTheTime()) {
            return this;
        }
        final RecordingTimeline aligned = new RecordingTimeline();
        for (Entry entry : entries) {
            if (entry.byteOffset < 0L) {
                aligned.add(entry.offsetMillis, entry.artist, entry.title);
                continue;
            }
            final long placeInTheFile = entry.byteOffset + bytesBeforeTheAudio;
            final long millis = timing.millisAt(Math.max(0L, placeInTheFile));
            aligned.add(millis, entry.byteOffset, entry.artist, entry.title);
        }
        return aligned;
    }

    /**
     * The number of the songs of the recording.
     */
    public int size() {
        return entries.size();
    }

    /**
     * Whether the recording has no song at all.
     */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * The songs of the recording, in the order in which they play.
     */
    @NotNull
    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    /**
     * Returns the song active at {@code positionMillis} during playback, or {@code null}
     * if the timeline is empty or {@code positionMillis} precedes the first entry.
     */
    @Nullable
    public static Entry entryAt(@NotNull List<Entry> entries, long positionMillis) {
        if (entries.isEmpty() || positionMillis < 0L) {
            return null;
        }
        Entry active = null;
        for (Entry entry : entries) {
            if (entry.offsetMillis <= positionMillis) {
                active = entry;
            } else {
                break;
            }
        }
        return active;
    }

    /**
     * Returns the song active at {@code positionMillis} during playback, or {@code null}.
     */
    @Nullable
    public Entry entryAt(long positionMillis) {
        return entryAt(entries, positionMillis);
    }

    /**
     * The moment at which the recording ends.
     *
     * @param lengthMillis the length of the recording.
     * @return the length, or the moment of the last song when the recording
     *         is longer than that.
     */
    public long getEndMillis(long lengthMillis) {
        if (entries.isEmpty()) {
            return lengthMillis;
        }
        final long last = entries.get(entries.size() - 1).offsetMillis;
        return (lengthMillis > last) ? lengthMillis : last;
    }

    /**
     * The list of the songs, written for a person to read.
     *
     * @return the list, one song per line.
     */
    @NotNull
    public String toPlainText() {
        final StringBuilder builder = new StringBuilder();
        final long end = getEndMillis(0L);
        for (int index = 0; index < entries.size(); index++) {
            final Entry entry = entries.get(index);
            final long until = (index + 1 < entries.size())
                    ? entries.get(index + 1).offsetMillis : end;
            builder.append(formatTheTime(entry.offsetMillis));
            builder.append("  ");
            builder.append(entry.artist.isEmpty() ? entry.title
                    : entry.artist + " - " + entry.title);
            builder.append("  (");
            builder.append(formatTheTime(entry.getDurationMillis(until)));
            builder.append(")");
            builder.append('\n');
        }
        return builder.toString();
    }

    /**
     * The list of the songs, written as a cue sheet.
     *
     * <p>A cue sheet is the way that a player that knows the songs of a
     * file is told about them: the file itself stays the same, and the
     * songs are in a file next to it. Every player that knows a cue sheet
     * can show the songs of a recording of a radio show.</p>
     *
     * @param audioFileName the name of the file of the recording.
     * @return the cue sheet.
     */
    @NotNull
    public String toCueSheet(@Nullable String audioFileName) {
        final StringBuilder builder = new StringBuilder();
        builder.append("REM GENRE RadioDroid\n");
        builder.append("REM COMMENT the songs of a recording of RadioDroid\n");
        builder.append("FILE \"").append(cleanForACueSheet(
                (audioFileName == null) ? "recording.mp3" : audioFileName)).append("\" WAVE\n");

        final long end = getEndMillis(0L);
        for (int index = 0; index < entries.size(); index++) {
            final Entry entry = entries.get(index);
            builder.append("  TRACK ");
            builder.append(String.format(Locale.US, "%02d", index + 1));
            builder.append(" AUDIO\n");
            builder.append("    TITLE \"")
                    .append(cleanForACueSheet(entry.title)).append("\"\n");
            if (!entry.artist.isEmpty()) {
                builder.append("    PERFORMER \"")
                        .append(cleanForACueSheet(entry.artist)).append("\"\n");
            }
            builder.append("    INDEX 01 ")
                    .append(formatForACueSheet(entry.offsetMillis)).append('\n');
            final long until = (index + 1 < entries.size())
                    ? entries.get(index + 1).offsetMillis : end;
            final long length = entry.getDurationMillis(until);
            if (length > 0L) {
                builder.append("    DURATION ")
                        .append(String.format(Locale.US, "%d", length / 1000L)).append('\n');
            }
        }
        return builder.toString();
    }

    /**
     * A moment as the minutes and the seconds of it, with the hours when
     * the recording is longer than an hour.
     */
    @NotNull
    public static String formatTheTime(long millis) {
        final long seconds = millis / 1000L;
        final long hours = seconds / 3600L;
        final long minutes = (seconds % 3600L) / 60L;
        final long rest = seconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, rest);
    }

    /**
     * A moment as the minutes, the seconds and the frames of a cue sheet.
     *
     * <p>A cue sheet counts seventy-five frames in a second and writes
     * {@code MM:SS:FF}.</p>
     */
    @NotNull
    public static String formatForACueSheet(long millis) {
        final long totalSeconds = Math.max(0L, millis) / 1000L;
        final long frames = (Math.max(0L, millis) % 1000L) * 75L / 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d",
                totalSeconds / 60L, totalSeconds % 60L, frames);
    }

    /**
     * Removes the characters that would break a cue sheet.
     */
    @NotNull
    private static String cleanForACueSheet(@NotNull String value) {
        return value.replace("\"", "'").replace("\r", " ").replace("\n", " ").trim();
    }
}
