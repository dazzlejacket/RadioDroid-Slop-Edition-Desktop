package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TrackMetadataNormalizerTest {

    @Test
    void stripsQuotesAndWfmuShowStationSuffixFromByArtistTitle() {
        NormalizedTrackMetadata kinks = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU 91.1 FM")
                        .rawTitle("\"Moments\" by The Kinks on Surface Noise on WFMU")
                        .source(MetadataSource.STREAM));

        assertEquals("Moments", kinks.getSongTitle());
        assertEquals("The Kinks", kinks.getSongArtist());

        NormalizedTrackMetadata stevens = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU 91.1 FM")
                        .rawTitle("\"Don't Be Shy\" by Cat Stevens on Surface Noise on WFMU")
                        .source(MetadataSource.STREAM));

        assertEquals("Don't Be Shy", stevens.getSongTitle());
        assertEquals("Cat Stevens", stevens.getSongArtist());
    }

    @Test
    void stripsSingleOnStationSuffixWithoutShowName() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("WFMU 91.1 FM")
                        .rawTitle("\"Stand on It\" by Bruce Springsteen on WFMU")
                        .source(MetadataSource.STREAM));

        assertEquals("Stand on It", track.getSongTitle());
        assertEquals("Bruce Springsteen", track.getSongArtist());
    }
}
