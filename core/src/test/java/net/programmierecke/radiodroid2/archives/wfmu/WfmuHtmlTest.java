package net.programmierecke.radiodroid2.archives.wfmu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.archives.ArchiveTracklist;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The reading of the pages of WFMU, against real pages. */
class WfmuHtmlTest {

    @Test
    void readsTheDirectoryOfTheShows() throws IOException {
        String html = InternetFixture.directory();
        List<WfmuHtml.Show> shows = WfmuHtml.parseShowDirectory(html);
        assertTrue(shows.size() > 100, "the directory of WFMU lists more than a hundred shows");
        WfmuHtml.Show playTime = showWithCode(shows, "D0");
        assertNotNull(playTime);
        assertEquals("PlayTime", playTime.name);
        assertEquals("Dylan", playTime.dj);
        WfmuHtml.Show hundredPercent = showWithCode(shows, "MY");
        assertNotNull(hundredPercent);
        assertEquals("100% Whatever", hundredPercent.name);
        assertEquals("Mary Wing", hundredPercent.dj);
        WfmuHtml.Show turntable = showWithCode(shows, "CC");
        assertNotNull(turntable);
        assertEquals("40 Ozs. and a Turntable", turntable.name);
        assertEquals("the Cosmic Cowboy", turntable.dj);
    }

    @Test
    void readsTheFeedOfTheArchivesOfAShow() throws IOException {
        String xml = InternetFixture.resource("archives/wfmu/my-archives.xml");
        List<ArchiveEpisode> episodes = WfmuHtml.parseArchivesFeed(xml, "Mary Wing");
        assertTrue(episodes.size() >= 5, "the feed of the show holds several archives");
        ArchiveEpisode first = episodes.get(0);
        assertEquals("171652@299063", first.id);
        assertEquals(ArchiveSource.WFMU, first.source);
        assertEquals("WFMU", first.station);
        assertEquals("100% Whatever with Mary Wing from Dec 16, 2026", first.showTitle);
        assertEquals("Mary Wing", first.dj);
        assertEquals("http://www.wfmu.org/listen.m3u?archive=299063&show=171652",
                first.audioUrl, "the address of the audio is the playlist file of the station, as the feed writes it");
        assertEquals("https://wfmu.org/playlists/shows/171652", first.webUrl);
        assertEquals(msUtc(2026, 12, 17, 2, 43, 17), first.broadcastDateMs,
                "the publication names the offset -0500");
    }

    @Test
    void readsThePlaylistOfABroadcast() throws IOException {
        String html = InternetFixture.resource("archives/wfmu/show-171766.html");
        WfmuHtml.Playlist playlist = WfmuHtml.parsePlaylistPage(html);
        assertTrue(playlist.tracks.size() >= 20, "the playlist of the broadcast holds many songs");
        ArchiveTrack first = playlist.tracks.get(0);
        assertEquals("dB's Analog Lounge Show Open", first.artist);
        assertEquals("", first.title, "the show open has no visible song title");
        assertNull(first.offsetSeconds, "the show open carries no time, and none is invented");
        ArchiveTrack second = playlist.tracks.get(1);
        assertEquals("We Contain Multitudes", second.artist);
        assertEquals("Say Nothing", second.title,
                "hidden comment/favorite markup is not part of the song title");
        assertEquals(125L, second.offsetSeconds,
                "the station logs the start time of the song: 0:02:05");
        assertEquals(true, second.hasOffset());
        boolean anyWithAlbum = false;
        for (ArchiveTrack track : playlist.tracks) {
            anyWithAlbum |= track.album != null;
        }
        assertTrue(anyWithAlbum, "some songs of the playlist carry an album");
    }

    @Test
    void theStartTimesOfTheSongsAreThePlacesInTheAudio() throws IOException {
        String html = InternetFixture.resource("archives/wfmu/show-171866-timestamps.html");
        WfmuHtml.Playlist playlist = WfmuHtml.parsePlaylistPage(html);
        assertTrue(playlist.tracks.size() >= 40, "the playlist of the broadcast holds many songs");
        ArchiveTrack first = playlist.tracks.get(0);
        assertEquals("raindolls", first.artist);
        assertEquals("disco santa claus", first.title,
                "the arrow entity and hidden summary of the comment controls stay out");
        assertEquals(0L, first.offsetSeconds, "the first song begins at 0:00:00 of the archive");
        ArchiveTrack second = playlist.tracks.get(1);
        assertEquals("cheap trick", second.artist);
        assertEquals("come on christmas", second.title);
        assertEquals(388L, second.offsetSeconds, "0:06:28 into the archive");
        ArchiveTrack third = playlist.tracks.get(2);
        assertEquals(531L, third.offsetSeconds, "0:08:51 into the archive");
        ArchiveTrack fourth = playlist.tracks.get(3);
        assertEquals(681L, fourth.offsetSeconds, "0:11:21 into the archive");
        int withTimes = 0;
        for (ArchiveTrack track : playlist.tracks) {
            if (track.hasOffset()) {
                withTimes++;
            }
        }
        assertTrue(withTimes >= 40, "nearly every song of the playlist carries its start time");
        assertTrue(ArchiveTracklist.allEntriesHaveOffsets(playlist.tracks.subList(1, 4)),
                "a song with a time can be jumped to");
    }

    @Test
    void numericEntitiesOfHtmlAreDecoded() {
        assertEquals("one → two — three", WfmuHtml.htmlText("one &#x2192; two &#8212; three"));
    }

    @Test
    void resolveAudioPassesThroughAlreadyResolvedMp3UrlWithoutDownloadingIt() {
        assertTrue(WfmuClient.isPlaylistUrl("http://www.wfmu.org/listen.m3u?archive=299347&show=171693"));
        String directMp3 = "https://podcast.wfmu.org/kdb/mp3jump2010.mp3/0:8:12/0/GT/gt261222.mp3";
        assertEquals(false, WfmuClient.isPlaylistUrl(directMp3));
        WfmuClient client = new WfmuClient(new okhttp3.OkHttpClient());
        WfmuClient.Outcome<String> outcome = client.resolveAudio(directMp3);
        assertTrue(outcome.successful);
        assertEquals(directMp3, outcome.value);
    }

    @Test
    void thePublicationDateComesWithAWordForTheZoneToo() {
        assertEquals(0L, WfmuHtml.pubDateMs(""));
        long est = WfmuHtml.pubDateMs("Wed, 16 Dec 2026 21:43:17 EST");
        assertEquals(msUtc(2026, 12, 17, 2, 43, 17), est, "EST is the offset -0500");
        long edt = WfmuHtml.pubDateMs("Tue, 14 Jul 2026 12:00:00 EDT");
        assertEquals(msUtc(2026, 7, 14, 16, 0, 0), edt, "EDT is the offset -0400");
    }

    private static WfmuHtml.Show showWithCode(List<WfmuHtml.Show> shows, String code) {
        for (WfmuHtml.Show show : shows) {
            if (show.code.equals(code)) {
                return show;
            }
        }
        return null;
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

    /** Reads the fixtures of the tests of the archives. */
    static final class InternetFixture {
        static String resource(String name) throws IOException {
            try (java.io.InputStream stream =
                         WfmuHtmlTest.class.getResourceAsStream("/" + name)) {
                assertNotNull(stream, "the fixture " + name + " is in the test resources");
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) > 0) {
                    bytes.write(buffer, 0, read);
                }
                return new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
            }
        }

        static String directory() throws IOException {
            return resource("archives/wfmu/directory-sample.html");
        }
    }
}
