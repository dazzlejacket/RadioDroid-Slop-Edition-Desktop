package net.programmierecke.radiodroid2.archives;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The song that is heard at a moment of a historical broadcast. */
class ArchiveTracklistTest {

    private static ArchiveTrack track(Long offset, String artist, String title) {
        return new ArchiveTrack(offset, artist, title, null, null, null, null);
    }

    @Test
    void theSongAtAMomentIsTheLastOneThatBeganBeforeIt() {
        List<ArchiveTrack> tracks = new ArrayList<>();
        tracks.add(track(0L, "dB's", "Show Open"));
        tracks.add(track(240L, "We Contain Multitudes", "S/T"));
        tracks.add(track(900L, "Third", "Later"));
        assertEquals("Show Open", ArchiveTracklist.entryAt(tracks, 0L).title);
        assertEquals("Show Open", ArchiveTracklist.entryAt(tracks, 239_999L).title);
        assertEquals("S/T", ArchiveTracklist.entryAt(tracks, 240_000L).title);
        assertEquals("S/T", ArchiveTracklist.entryAt(tracks, 899_999L).title);
        assertEquals("Later", ArchiveTracklist.entryAt(tracks, 900_000L).title);
    }

    @Test
    void entriesWithoutATimestampNeverPlaceASong() {
        List<ArchiveTrack> tracks = new ArrayList<>();
        tracks.add(track(0L, "First", "With a time"));
        tracks.add(track(null, "Second", "Without a time"));
        tracks.add(track(null, "Third", "Also without a time"));
        assertEquals("With a time", ArchiveTracklist.entryAt(tracks, 10_000L).title,
                "an entry without a time does not hide the song that is really playing");
        assertNull(ArchiveTracklist.entryAt(tracks, -1L));
    }

    @Test
    void anEmptyListNamesNoSong() {
        assertNull(ArchiveTracklist.entryAt(new ArrayList<>(), 0L));
        assertFalse(ArchiveTracklist.allEntriesHaveOffsets(new ArrayList<>()));
    }

    @Test
    void theListKnowsWhetherEverySongCanBeJumpedTo() {
        List<ArchiveTrack> withTimes = new ArrayList<>();
        withTimes.add(track(0L, "A", "A"));
        withTimes.add(track(60L, "B", "B"));
        assertTrue(ArchiveTracklist.allEntriesHaveOffsets(withTimes));
        List<ArchiveTrack> withoutTimes = new ArrayList<>();
        withoutTimes.add(track(0L, "A", "A"));
        withoutTimes.add(track(null, "B", "B"));
        assertFalse(ArchiveTracklist.allEntriesHaveOffsets(withoutTimes));
    }

    @Test
    void theTimeIsReadAsTheUserReadsIt() {
        assertEquals("0:00", ArchiveTracklist.formatTheTime(0L));
        assertEquals("1:02", ArchiveTracklist.formatTheTime(62_000L));
        assertEquals("10:00", ArchiveTracklist.formatTheTime(600_000L));
        assertEquals("1:01:05", ArchiveTracklist.formatTheTime(3_665_000L));
        assertEquals("1:02:03", ArchiveTracklist.formatTheTime(3_723_000L));
        assertEquals("0:00", ArchiveTracklist.formatTheTime(-5_000L));
    }
}
