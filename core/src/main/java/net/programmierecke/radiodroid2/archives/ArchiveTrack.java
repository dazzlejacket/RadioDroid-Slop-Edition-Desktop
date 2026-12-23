/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One entry of the tracklist of a historical broadcast.
 *
 * <p>The offset is the moment at which the song is really heard in the audio,
 * taken from the timestamps of the source. A source that does not keep
 * timestamps of the songs says so with a {@code null} offset — an offset is
 * never invented, so a tracklist without timestamps is a list to read, not
 * a list to jump around in.</p>
 */
public final class ArchiveTrack {

    /** The moment of the song in the audio, in seconds, or {@code null}. */
    @Nullable
    public final Long offsetSeconds;

    @NotNull
    public final String artist;

    @NotNull
    public final String title;

    @Nullable
    public final String album;

    @Nullable
    public final String label;

    @Nullable
    public final String year;

    /** The picture of the song, when the source has one. */
    @Nullable
    public final String artworkUrl;

    public ArchiveTrack(@Nullable Long offsetSeconds, @NotNull String artist,
                        @NotNull String title, @Nullable String album,
                        @Nullable String label, @Nullable String year,
                        @Nullable String artworkUrl) {
        this.offsetSeconds = offsetSeconds;
        this.artist = artist;
        this.title = title;
        this.album = album;
        this.label = label;
        this.year = year;
        this.artworkUrl = artworkUrl;
    }

    /** True when the track has a place in the audio that a tap can go to. */
    public boolean hasOffset() {
        return offsetSeconds != null && offsetSeconds >= 0;
    }
}
