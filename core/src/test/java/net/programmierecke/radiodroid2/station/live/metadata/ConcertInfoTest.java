package net.programmierecke.radiodroid2.station.live.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ConcertInfoTest {

    @Test
    void venueThenNumericDateIsAConcert() {
        ConcertInfo info = ConcertInfo.parseVenueThenDate("Antwerp, BE 8/30/2006");

        assertNotNull(info);
        assertEquals("8/30/2006", info.getDateText());
        assertEquals("Antwerp, BE", info.getVenueText());
        assertEquals("8/30/2006 Antwerp, BE", info.getFullText());
    }

    @Test
    void multiWordVenueThenTwoDigitYearIsAConcert() {
        ConcertInfo info = ConcertInfo.parseVenueThenDate("Washington, DC 9/19/98");

        assertNotNull(info);
        assertEquals("9/19/98", info.getDateText());
        assertEquals("Washington, DC", info.getVenueText());
    }

    @Test
    void multiWordVenueThenMonthNameDateIsAConcert() {
        ConcertInfo info = ConcertInfo.parseVenueThenDate(
                "Red Rocks Amphitheatre, Morrison, CO June 15 2024");

        assertNotNull(info);
        assertEquals("June 15 2024", info.getDateText());
        assertEquals("Red Rocks Amphitheatre, Morrison, CO", info.getVenueText());
    }

    @Test
    void venueThenImpossibleDateIsNoConcert() {
        assertNull(ConcertInfo.parseVenueThenDate("Antwerp, BE 2/30/2006"));
        assertNull(ConcertInfo.parseVenueThenDate("Antwerp, BE 13/40/2006"));
    }

    @Test
    void venueWithoutADateIsNoConcert() {
        assertNull(ConcertInfo.parseVenueThenDate("Antwerp, BE"));
        assertNull(ConcertInfo.parseVenueThenDate("The 1975"));
        assertNull(ConcertInfo.parseVenueThenDate("Blink 182"));
    }

    @Test
    void emptyVenueThenDateTextIsNoConcert() {
        assertNull(ConcertInfo.parseVenueThenDate(null));
        assertNull(ConcertInfo.parseVenueThenDate(""));
        assertNull(ConcertInfo.parseVenueThenDate("   "));
    }
}
