/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/TrackFreshness.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;

/**
 * How sure the app is that the track it shows is the track that plays now.
 *
 * <p>The app hears two very different kinds of information. The tags of the
 * stream come out of the audio that plays, so they describe the audio that
 * plays right now. The name of the track at an outside service describes what
 * that service was told, and the audio of a third party stream is not always
 * in step with it. A track that is listed the last is not automatically the
 * audio that plays now.</p>
 *
 * <p>The app shows the difference, instead of showing every name of a track as
 * if it were the song that plays right now.</p>
 */
public enum TrackFreshness {

    /**
     * Nothing is known about the track. The name of the station is shown.
     */
    UNKNOWN,

    /**
     * The audio of the stream reported the track itself, so it is the song
     * that plays now.
     */
    VERIFIED,

    /**
     * An outside service reported the track recently. It is very likely the
     * song that plays, but the app did not hear it in the audio.
     */
    RECENT,

    /**
     * The information is old. The track is shown as the last known track, not
     * as the song that plays now.
     */
    STALE;

    /**
     * Whether the track can be shown as the song that plays right now.
     */
    public boolean isNowPlaying() {
        return this == VERIFIED;
    }

    /**
     * A short name for the log and for the screen.
     */
    @NotNull
    public String getShortName() {
        switch (this) {
            case VERIFIED:
                return "verified";
            case RECENT:
                return "recent";
            case STALE:
                return "stale";
            default:
                return "unknown";
        }
    }
}
