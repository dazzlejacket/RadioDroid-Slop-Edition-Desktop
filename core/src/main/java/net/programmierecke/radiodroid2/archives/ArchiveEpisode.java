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
 * One historical broadcast that can be played on demand.
 *
 * <p>An episode is a finite piece of audio with a beginning and an end, unlike
 * the live streams of the app: the player can seek in it, it can be paused
 * and taken up again at the same place, and the place is remembered.</p>
 */
public final class ArchiveEpisode {

    /** The id of the episode inside its source. */
    @NotNull
    public final String id;

    @NotNull
    public final ArchiveSource source;

    /** The name of the station as the user reads it. */
    @NotNull
    public final String station;

    /** The title of the show or of the broadcast. */
    @NotNull
    public final String showTitle;

    /** The host of the show, when the source names one. */
    @Nullable
    public final String dj;

    /** The original description of the broadcast, when the source has one. */
    @Nullable
    public final String description;

    /** The address of the audio, seekable. */
    @NotNull
    public final String audioUrl;

    /** The address of the picture of the broadcast, when there is one. */
    @Nullable
    public final String artworkUrl;

    /** The length of the audio in seconds, when the source knows it. */
    public final long durationSeconds;

    /** The moment at which the broadcast was on the air, when it is known. */
    public final long broadcastDateMs;

    /**
     * The moment at which the requested part of the audio begins in the
     * file, in seconds — the streaming archive of KEXP hands out a file
     * that starts before the requested hour.
     */
    public final long offsetSeconds;

    /** The page of the broadcast on the web, for reference only. */
    @Nullable
    public final String webUrl;

    /** True when the source says the broadcast may only be streamed. */
    public final boolean streamOnly;

    public ArchiveEpisode(@NotNull String id, @NotNull ArchiveSource source,
                          @NotNull String station, @NotNull String showTitle,
                          @Nullable String dj, @Nullable String description,
                          @NotNull String audioUrl, @Nullable String artworkUrl,
                          long durationSeconds, long broadcastDateMs,
                          long offsetSeconds, @Nullable String webUrl,
                          boolean streamOnly) {
        this.id = id;
        this.source = source;
        this.station = station;
        this.showTitle = showTitle;
        this.dj = dj;
        this.description = description;
        this.audioUrl = audioUrl;
        this.artworkUrl = artworkUrl;
        this.durationSeconds = durationSeconds;
        this.broadcastDateMs = broadcastDateMs;
        this.offsetSeconds = offsetSeconds;
        this.webUrl = webUrl;
        this.streamOnly = streamOnly;
    }

    /** The id under which the episode is remembered between plays. */
    @NotNull
    public String savedId() {
        return source.key + ":" + id;
    }
}
