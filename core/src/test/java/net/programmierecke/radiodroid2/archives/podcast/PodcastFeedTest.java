package net.programmierecke.radiodroid2.archives.podcast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;

import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The reading of station podcast feeds, without treating them as broadcast days. */
class PodcastFeedTest {

    @Test
    void theDirectorySeparatesPodcastsFromFullBroadcastRecordings() {
        PodcastFeed.Definition kvrx = PodcastFeed.byId("kvrx-podcast-network");
        PodcastFeed.Definition song = PodcastFeed.byId("the-current-song-of-the-day");
        assertNotNull(kvrx);
        assertNotNull(song);
        assertEquals(ArchiveSource.KVRX, kvrx.source);
        assertEquals(ArchiveSource.THE_CURRENT, song.source);
        assertTrue(kvrx.detail.contains("not full broadcast recordings"));
        assertTrue(song.detail.contains("not full broadcast recordings"));
        assertTrue(kvrx.source.isPodcast());
        assertTrue(song.source.isPodcast());
        assertFalse(ArchiveSource.KEXP.isPodcast());
    }

    @Test
    void readsEpisodeAudioDateAuthorArtworkAndDuration() {
        PodcastFeed.Definition definition = PodcastFeed.byId("the-current-song-of-the-day");
        assertNotNull(definition);
        List<ArchiveEpisode> episodes = PodcastFeed.parse(feed(), definition);
        assertEquals(1, episodes.size());
        ArchiveEpisode episode = episodes.get(0);
        assertEquals(ArchiveSource.THE_CURRENT, episode.source);
        assertEquals("89.3 The Current", episode.station);
        assertEquals("Paul Thorn - The Last Room In The Inn", episode.showTitle);
        assertEquals("Minnesota Public Radio", episode.dj);
        assertEquals("https://play.publicradio.org/song.mp3", episode.audioUrl);
        assertEquals("https://img.example/song.jpg", episode.artworkUrl);
        assertEquals(198L, episode.durationSeconds);
        assertEquals(msUtc(2026, 12, 24, 14, 0, 0), episode.broadcastDateMs);
        assertTrue(episode.description.contains("Today’s Song of the Day"));
        assertTrue(episode.id.startsWith("the-current-song-of-the-day:"));
    }

    @Test
    void durationAndDateFormatsThatAreAbsentStayZero() {
        assertEquals(745L, PodcastFeed.durationSeconds("12:25"));
        assertEquals(1112L, PodcastFeed.durationSeconds("00:18:32"));
        assertEquals(0L, PodcastFeed.durationSeconds("unknown"));
        assertEquals(0L, PodcastFeed.pubDateMs("not a date"));
    }

    private static String feed() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<rss version=\"2.0\" xmlns:itunes=\"http://www.itunes.com/dtds/podcast-1.0.dtd\">"
                + "<channel><title>Song of the Day</title>"
                + "<item><title>Paul Thorn - The Last Room In The Inn</title>"
                + "<guid>episode-one</guid>"
                + "<link>https://www.thecurrent.org/episode/one</link>"
                + "<itunes:author>Minnesota Public Radio</itunes:author>"
                + "<description>&lt;p&gt;Today&amp;#x2019;s Song of the Day is here.&lt;/p&gt;</description>"
                + "<enclosure url=\"https://play.publicradio.org/song.mp3\" length=\"100\" type=\"audio/mpeg\"/>"
                + "<pubDate>Wed, 24 Dec 2026 14:00:00 +0000</pubDate>"
                + "<itunes:duration>00:03:18</itunes:duration>"
                + "<itunes:image href=\"https://img.example/song.jpg\"/>"
                + "</item></channel></rss>";
    }

    private static long msUtc(int year, int month, int day, int hour, int minute, int second) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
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
