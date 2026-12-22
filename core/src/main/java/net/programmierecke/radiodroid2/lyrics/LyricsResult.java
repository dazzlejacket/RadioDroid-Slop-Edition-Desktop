/*
 * Desktop lyrics result for RadioDroid Desktop.
 *
 * Ported from RadioDroid (radiodroid-modern) lyrics/LyricsResult.java
 * (itself from xueshi86/RadioDroid, GPL-3.0).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 */
package net.programmierecke.radiodroid2.lyrics;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The lyrics of one track, as one provider answered.
 *
 * <p>Plain lyrics are preferred for display; when only synced (LRC) lyrics
 * exist, the time codes are removed, because they are meaningless without a
 * player that follows them - exactly as the Android sheet does.</p>
 */
public final class LyricsResult {

    @NotNull public final String artist;
    @NotNull public final String track;
    @Nullable public final String album;
    @Nullable public final String plainLyrics;
    @Nullable public final String syncedLyrics;
    public final boolean instrumental;
    @NotNull public final String providerId;

    public LyricsResult(@NotNull String artist, @NotNull String track, @Nullable String album,
                        @Nullable String plainLyrics, @Nullable String syncedLyrics,
                        boolean instrumental, @NotNull String providerId) {
        this.artist = artist;
        this.track = track;
        this.album = album;
        this.plainLyrics = plainLyrics;
        this.syncedLyrics = syncedLyrics;
        this.instrumental = instrumental;
        this.providerId = providerId;
    }

    /**
     * The text to show: the plain lyrics, or the synced lyrics with their
     * time codes stripped. Empty when the track is instrumental or nothing
     * was found.
     */
    @NotNull
    public String displayText() {
        if (instrumental) {
            return "";
        }
        if (plainLyrics != null && !plainLyrics.trim().isEmpty()) {
            return plainLyrics.trim();
        }
        if (syncedLyrics != null && !syncedLyrics.trim().isEmpty()) {
            return stripTimeCodes(syncedLyrics);
        }
        return "";
    }

    /** Removes "[mm:ss.xx]" style LRC time codes and drops empty lines. */
    @NotNull
    public static String stripTimeCodes(@NotNull String synced) {
        String withoutCodes = synced.replaceAll("\\[(?:\\d+:)?\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]", "");
        StringBuilder builder = new StringBuilder(synced.length());
        for (String line : withoutCodes.split("\r?\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(trimmed);
        }
        return builder.toString();
    }
}
