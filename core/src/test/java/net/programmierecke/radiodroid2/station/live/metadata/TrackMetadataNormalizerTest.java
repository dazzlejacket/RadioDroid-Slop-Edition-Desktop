package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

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


    @Test
    void aLinkLedStationPromotionIsNotASong() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Chillhouse Live")
                        .rawTitle("chillhouse-live.com/support - Buy us a coffee")
                        .source(MetadataSource.STREAM));

        assertEquals("", track.getSongTitle());
        assertEquals("", track.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_NON_MUSIC, track.getRuleId());
    }

    @Test
    void aTrailingDomainInsideARealTitleIsNotTreatedAsPromotion() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Example Radio")
                        .rawTitle("The Example Band - archive.org")
                        .source(MetadataSource.STREAM));

        assertEquals("archive.org", track.getSongTitle());
        assertEquals("The Example Band", track.getSongArtist());
    }

    @Test
    void tenClubVenueAndDateBeforeTheTrailingArtistBecomesConcertInformation() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Ten Club Radio")
                        .rawTitle("Hunger Strike - Antwerp, BE 8/30/2006 - Pearl Jam")
                        .source(MetadataSource.STREAM));

        assertEquals("Hunger Strike (8/30/2006 Antwerp, BE)", track.getSongTitle());
        assertEquals("Pearl Jam", track.getSongArtist());
        assertEquals("", track.getAlbum());
        assertEquals(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST, track.getRuleId());
        assertNotNull(track.getConcertInfo());
        assertEquals("8/30/2006", track.getConcertInfo().getDateText());
        assertEquals("Antwerp, BE", track.getConcertInfo().getVenueText());
    }

    @Test
    void tenClubSecondCapturedSampleUsesTheSameShape() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Pearl Jam Ten Club Radio")
                        .rawTitle("Alive - Washington, DC 9/19/98 - Pearl Jam")
                        .source(MetadataSource.STREAM));

        assertEquals("Alive (9/19/98 Washington, DC)", track.getSongTitle());
        assertEquals("Pearl Jam", track.getSongArtist());
        assertNotNull(track.getConcertInfo());
        assertEquals("9/19/98", track.getConcertInfo().getDateText());
        assertEquals("Washington, DC", track.getConcertInfo().getVenueText());
    }


    @Test
    void tenClubContinuousMixTitleKeepsItsJoiner() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Ten Club Radio")
                        .rawTitle("Save You > Once - Mexico City, MX 12/09/05 - Pearl Jam")
                        .source(MetadataSource.STREAM));

        assertEquals("Save You > Once (12/09/05 Mexico City, MX)", track.getSongTitle());
        assertEquals("Pearl Jam", track.getSongArtist());
        assertNotNull(track.getConcertInfo());
        assertEquals("12/09/05", track.getConcertInfo().getDateText());
        assertEquals("Mexico City, MX", track.getConcertInfo().getVenueText());
    }

    @Test
    void tenClubMiddleTextWithoutADateIsKeptAsTheAlbumContext() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Ten Club Radio")
                        .rawTitle("In Hiding - Yield - Pearl Jam")
                        .source(MetadataSource.STREAM));

        assertEquals("In Hiding", track.getSongTitle());
        assertEquals("Pearl Jam", track.getSongArtist());
        assertEquals("Yield", track.getAlbum());
        assertNull(track.getConcertInfo());
    }

    @Test
    void trailingArtistWithoutContextIsAcceptedOnlyOnTheStationOfThatArtist() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Ten Club Radio")
                        .rawTitle("Alive - Pearl Jam")
                        .source(MetadataSource.STREAM));

        assertEquals("Alive", track.getSongTitle());
        assertEquals("Pearl Jam", track.getSongArtist());
        assertEquals(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST, track.getRuleId());
    }

    @Test
    void anotherTrailingArtistDoesNotActivateTheTenClubReadingOnGenericStation() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Classic Rock Radio")
                        .rawTitle("Black - Ten - Temple of the Dog")
                        .source(MetadataSource.STREAM));

        assertNotEquals(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST, track.getRuleId());
    }

    @Test
    void extraDashesStayAmbiguousRatherThanCorruptingAPossibleTitle() {
        NormalizedTrackMetadata track = TrackMetadataNormalizer.normalize(
                new NormalizedTrackMetadata.Builder()
                        .stationName("Ten Club Radio")
                        .rawTitle("Crazy Mary - Live - Chicago, IL 7/9/98 - Pearl Jam")
                        .source(MetadataSource.STREAM));

        assertNotEquals(TrackMetadataNormalizer.RULE_TRACK_CONTEXT_ARTIST, track.getRuleId());
    }

}
