package net.programmierecke.radiodroid2.archives;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ArchiveDurationFormatTest {
    @Test
    void minutesKeepTheirSecondsInsteadOfLookingLikeSeconds() {
        assertEquals("3:18", ArchiveDurationFormat.mediaLabel(198L));
        assertEquals("18:32", ArchiveDurationFormat.mediaLabel(1112L));
    }

    @Test
    void hoursKeepMinutesAndSeconds() {
        assertEquals("1:02:05", ArchiveDurationFormat.mediaLabel(3725L));
        assertEquals("0:00", ArchiveDurationFormat.mediaLabel(-4L));
    }
}
