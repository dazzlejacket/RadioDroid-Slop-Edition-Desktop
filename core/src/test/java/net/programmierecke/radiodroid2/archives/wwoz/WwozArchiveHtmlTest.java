package net.programmierecke.radiodroid2.archives.wwoz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;

import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The reading of the public two-week archive page of WWOZ. */
class WwozArchiveHtmlTest {

    @Test
    void readsThePlayableSegmentsExactlyAsThePagePublishesThem() {
        List<ArchiveEpisode> episodes = WwozArchiveHtml.parseArchivePage(page());
        assertEquals(2, episodes.size());
        ArchiveEpisode first = episodes.get(0);
        assertEquals("20261224160007-52-186-jazz-from-jax-brewery-with-keith-hill", first.id);
        assertEquals(ArchiveSource.WWOZ, first.source);
        assertEquals("WWOZ 90.7", first.station);
        assertEquals("Jazz from Jax Brewery with Keith Hill", first.showTitle);
        assertEquals("https://wwoz-od.streamguys1.com/wwoz/20261224160007-52-186-jazz-from-jax-brewery-with-keith-hill.mp3",
                first.audioUrl);
        assertEquals("http://wwoz.org/listen/archive/show.php?date=2026-12-24&time=4PM", first.webUrl);
        assertEquals(chicagoMs(2026, 12, 24, 16, 0, 7), first.broadcastDateMs);
        assertEquals(0L, first.durationSeconds,
                "the page does not publish a duration, so the app does not invent one");
        assertNull(first.description,
                "the page does not publish descriptions or tracklists for these recordings");
    }

    @Test
    void malformedAndIncompleteRowsDoNotBecomeBroadcasts() {
        assertTrue(WwozArchiveHtml.parseArchivePage("").isEmpty());
        assertTrue(WwozArchiveHtml.parseArchivePage("<div data-stream=\"x\">No title</div>").isEmpty());
        assertEquals(0L, WwozArchiveHtml.fileTimeMs("https://example.test/no-date.mp3"));
    }

    private static String page() {
        return row("https://wwoz-od.streamguys1.com/wwoz/20261224160007-52-186-jazz-from-jax-brewery-with-keith-hill.mp3",
                "Jazz from Jax Brewery with Keith Hill",
                "http://wwoz.org/listen/archive/show.php?date=2026-12-24&amp;time=4PM")
                + row("https://wwoz-od.streamguys1.com/wwoz/20261224140006-59-118-blues-with-dj-giant.mp3",
                "Blues with DJ Giant",
                "http://wwoz.org/listen/archive/show.php?date=2026-12-24&amp;time=2PM");
    }

    private static String row(String audio, String title, String web) {
        return "<li class=\"list-group-item\"><div class=\"row\">"
                + "<div class=\"show cursor-pointer\" data-stream=\"" + audio + "\">"
                + "<div class=\"col-xs-8 col-sm-9 show-title padding-top\">" + title + "</div></div>"
                + "<a href=\"" + web + "\">Get URL</a></div></li>";
    }

    private static long chicagoMs(int year, int month, int day, int hour, int minute, int second) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("America/Chicago"), Locale.US);
        calendar.clear();
        calendar.set(Calendar.YEAR, year);
        calendar.set(Calendar.MONTH, month - 1);
        calendar.set(Calendar.DAY_OF_MONTH, day);
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, second);
        return calendar.getTimeInMillis();
    }
}
