package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

import org.junit.jupiter.api.Test;

/** Behaviour of the ported RadioDroid metadata normalizer/tracker on desktop. */
class MetadataPipelineTest {

    @Test
    void splitsArtistTitleAndDeduplicatesRepeats() {
        MetadataPipeline pipeline = new MetadataPipeline();
        MetadataPipeline.Result first = pipeline.process(
                "uuid-1", "Radio Test", "Artist - Song", "", "",
                MetadataSource.STREAM, 1_000L, 0L, TrackFreshness.VERIFIED);
        assertTrue(first.newEvent);
        assertTrue(first.metadata.hasSong());
        assertEquals("Song", first.metadata.getSongTitle());
        assertEquals("Artist", first.metadata.getSongArtist());

        MetadataPipeline.Result repeat = pipeline.process(
                "uuid-1", "Radio Test", "Artist - Song", "", "",
                MetadataSource.STREAM, 2_000L, 0L, TrackFreshness.VERIFIED);
        assertFalse(repeat.newEvent);
        assertEquals("Song", repeat.metadata.getSongTitle());

        MetadataPipeline.Result next = pipeline.process(
                "uuid-1", "Radio Test", "Artist - Another Song", "", "",
                MetadataSource.STREAM, 3_000L, 0L, TrackFreshness.VERIFIED);
        assertTrue(next.newEvent);
        assertEquals("Another Song", next.metadata.getSongTitle());
        assertEquals("Artist", next.metadata.getSongArtist());
    }

    @Test
    void customSourceUsesExplicitArtistAndTimestampRepeats() {
        MetadataPipeline pipeline = new MetadataPipeline();
        MetadataPipeline.Result first = pipeline.process(
                "uuid-2", "Station", "Title", "Band", "Album",
                MetadataSource.CUSTOM_URL, 10_000L, 1_000L, TrackFreshness.RECENT);
        assertTrue(first.newEvent);
        assertTrue(first.metadata.hasSong());
        assertEquals("Band", first.metadata.getSongArtist());
        assertEquals("Title", first.metadata.getSongTitle());
        assertEquals("Album", first.metadata.getAlbum());
        assertEquals(MetadataSource.CUSTOM_URL, first.metadata.getSource());

        MetadataPipeline.Result same = pipeline.process(
                "uuid-2", "Station", "Title", "Band", "Album",
                MetadataSource.CUSTOM_URL, 11_000L, 1_000L, TrackFreshness.RECENT);
        assertFalse(same.newEvent);

        // Same song played again with a new timestamp is a new event.
        MetadataPipeline.Result again = pipeline.process(
                "uuid-2", "Station", "Title", "Band", "Album",
                MetadataSource.CUSTOM_URL, 12_000L, 2_000L, TrackFreshness.RECENT);
        assertTrue(again.newEvent);
    }

    @Test
    void resetMakesSameStationTrackNewAgain() {
        MetadataPipeline pipeline = new MetadataPipeline();
        assertTrue(pipeline.process("s", "Station", "A - B", "", "",
                MetadataSource.STREAM, 1L, 0L, TrackFreshness.VERIFIED).newEvent);
        pipeline.reset();
        assertTrue(pipeline.process("s", "Station", "A - B", "", "",
                MetadataSource.STREAM, 2L, 0L, TrackFreshness.VERIFIED).newEvent);
    }
}
