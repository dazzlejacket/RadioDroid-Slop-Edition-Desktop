/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/TrackEventTracker.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Tells the app whether the metadata it just received is a new track or the
 * same track that it already knows.
 *
 * <p>The metadata arrives again and again: the tags of a stream repeat
 * themselves every few seconds, and the app asks the xmplaylist service every
 * half a minute. Every one of those arrivals is the same track, so they must
 * not be shown as a new song and must not be sent to the scrobbler again.</p>
 *
 * <p>At the same time a station may really play the same song two times, and
 * that is a new song for the history and for the scrobbler. The rule of this
 * class keeps the two apart:</p>
 *
 * <ul>
 *   <li>Another title or another artist is always a new track.</li>
 *   <li>The same title and the same artist are the same track, when the
 *       source does not say when the song was started.</li>
 *   <li>The same title and the same artist are a new track, when the source
 *       says that the song was started at another time. The xmplaylist service
 *       writes the time into every entry, so a song that the channel plays a
 *       second time is told apart from the first time.</li>
 * </ul>
 *
 * <p>The class is plain Java without any Android dependency, so the rules can
 * be tested in a unit test.</p>
 */
public final class TrackEventTracker {

    /**
     * The character that separates the parts of the key. It cannot be in a
     * name, so that "AB" and "C" are not the same text as "A" and "BC".
     */
    private static final String SEPARATOR = String.valueOf((char) 0);

    /** The title and the artist of the track that was seen last. */
    private String lastContentKey = "";

    /** The time the track that was seen last was started, 0 when unknown. */
    private long lastEventStamp;

    /**
     * Whether the metadata is a new track.
     *
     * <p>The tracker remembers the track that was seen last, so it has to be
     * given every track in the order in which they arrive.</p>
     *
     * @param metadata the metadata that just arrived, may be {@code null}
     * @return {@code true} when the track is a new one
     */
    public boolean isNewEvent(@Nullable NormalizedTrackMetadata metadata) {
        if (metadata == null) {
            return false;
        }

        String contentKey = contentKeyOf(metadata);
        long stamp = metadata.getEventStamp();

        if (!contentKey.equals(lastContentKey)) {
            // Another song, or another station. That is always a new track.
            lastContentKey = contentKey;
            lastEventStamp = stamp;
            return true;
        }

        if (stamp != 0 && lastEventStamp != 0 && stamp != lastEventStamp) {
            // The same song, but the source says that it was started at
            // another time, so the channel plays it a second time.
            lastEventStamp = stamp;
            return true;
        }

        if (lastEventStamp == 0) lastEventStamp = stamp;

        // The same song, told again. Nothing new to show.
        return false;
    }

    /**
     * Forgets the track that was seen last.
     *
     * <p>This is used when the station changes, because the song of the new
     * station is a new track, even when it has the same name as the song of
     * the station before it.</p>
     */
    public void reset() {
        lastContentKey = "";
        lastEventStamp = 0;
    }

    /**
     * The text that tells the songs apart.
     *
     * <p>The station is part of it, so that the same song on another station is
     * another track. The name of the station is not enough, because the
     * identifier of the station is the same for every station that was
     * imported twice.</p>
     *
     * @param metadata the metadata of a track
     * @return the text that tells the songs apart
     */
    @NotNull
    static String contentKeyOf(@NotNull NormalizedTrackMetadata metadata) {
        return metadata.getStationId().trim().toLowerCase(Locale.ROOT)
                + SEPARATOR
                + metadata.getSongTitle().trim().toLowerCase(Locale.ROOT)
                + SEPARATOR
                + metadata.getSongArtist().trim().toLowerCase(Locale.ROOT);
    }
}
