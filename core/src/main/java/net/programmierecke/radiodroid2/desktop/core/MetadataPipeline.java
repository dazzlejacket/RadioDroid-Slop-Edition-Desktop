package net.programmierecke.radiodroid2.desktop.core;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackEventTracker;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;

/**
 * One metadata decision path for the desktop app, built directly on
 * RadioDroid's proven TrackMetadataNormalizer and TrackEventTracker.
 *
 * <p>RadioDroid's rule that an ambiguous stream title is never guessed is
 * preserved: an unsplit title keeps an empty artist instead of inventing one,
 * and the scrobble policy will therefore not submit it.</p>
 */
public final class MetadataPipeline {
    public static final class Result {
        public final NormalizedTrackMetadata metadata;
        public final boolean newEvent;

        Result(NormalizedTrackMetadata metadata, boolean newEvent) {
            this.metadata = metadata;
            this.newEvent = newEvent;
        }
    }

    private final TrackEventTracker tracker = new TrackEventTracker();

    public synchronized Result process(String stationId, String stationName, String rawTitle,
                                       String rawArtist, String album, MetadataSource source,
                                       long timestampMillis, long eventStamp, TrackFreshness freshness) {
        NormalizedTrackMetadata metadata = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationId(stationId)
                        .stationName(stationName)
                        .rawTitle(rawTitle)
                        .rawArtist(rawArtist)
                        .songTitle("")
                        .songArtist("")
                        .album(album == null ? "" : album)
                        .source(source == null ? MetadataSource.STREAM : source)
                        .timestamp(timestampMillis)
                        .eventStamp(eventStamp)
                        .freshness(freshness == null ? TrackFreshness.UNKNOWN : freshness));
        boolean fresh = tracker.isNewEvent(metadata);
        return new Result(metadata, fresh);
    }

    public synchronized void reset() {
        tracker.reset();
    }
}
