package net.programmierecke.radiodroid2.archives;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** A broadcast travels into the screen that plays it as one JSON document. */
class ArchiveEpisodeJsonTest {

    @Test
    void aBroadcastSurvivesTheWayToThePlayerScreen() {
        ArchiveEpisode episode = new ArchiveEpisode("171652@299063", ArchiveSource.WFMU,
                "WFMU", "100% Whatever with Mary Wing from Dec 16, 2026", "Mary Wing",
                "The show of December", "http://www.wfmu.org/listen.m3u?archive=299063&show=171652",
                null, 0L, 1797981797000L, 0L,
                "https://wfmu.org/playlists/shows/171652", false);
        ArchiveEpisode back = ArchiveEpisodeJson.unpack(ArchiveEpisodeJson.pack(episode));
        assertNotNull(back);
        assertEquals(episode.id, back.id);
        assertEquals(episode.source, back.source);
        assertEquals(episode.station, back.station);
        assertEquals(episode.showTitle, back.showTitle);
        assertEquals(episode.dj, back.dj);
        assertEquals(episode.description, back.description);
        assertEquals(episode.audioUrl, back.audioUrl);
        assertEquals(episode.broadcastDateMs, back.broadcastDateMs);
        assertEquals(episode.webUrl, back.webUrl);
        assertEquals(episode.streamOnly, back.streamOnly);
        assertEquals(episode.savedId(), back.savedId());
    }

    @Test
    void aBroadcastOfTheInternetArchiveKeepsItsMark() {
        ArchiveEpisode episode = new ArchiveEpisode("KALX_90_7_FM_20190804_060000",
                ArchiveSource.INTERNET_ARCHIVE, "KALX 90.7", "KALX 90.7 FM : August 03, 2019",
                null, "A captured hour", "https://archive.org/download/KALX/a.mp3",
                "https://archive.org/services/img/KALX", 3639L, 1564908000000L, 0L,
                "https://archive.org/details/KALX", true);
        ArchiveEpisode back = ArchiveEpisodeJson.unpack(ArchiveEpisodeJson.pack(episode));
        assertNotNull(back);
        assertEquals(3639L, back.durationSeconds);
        assertEquals(0L, back.offsetSeconds);
        assertEquals(true, back.streamOnly);
        assertEquals(ArchiveSource.INTERNET_ARCHIVE, back.source);
    }

    @Test
    void aKexpHourKeepsThePlaceWhereItBeginsInTheFile() {
        ArchiveEpisode episode = new ArchiveEpisode("hour-1797981797000", ArchiveSource.KEXP,
                "KEXP 90.3", "The Afternoon Show", "Supreme La Rock", null,
                "https://kexp-archive.streamguys1.com/content/kexp/x.mp3", null,
                0L, 1797981797000L, 1731L, null, false);
        ArchiveEpisode back = ArchiveEpisodeJson.unpack(ArchiveEpisodeJson.pack(episode));
        assertNotNull(back);
        assertEquals(1731L, back.offsetSeconds);
        assertEquals("Supreme La Rock", back.dj);
    }

    @Test
    void aBrokenDocumentIsNotABroadcast() {
        assertNull(ArchiveEpisodeJson.unpack(null));
        assertNull(ArchiveEpisodeJson.unpack(""));
        assertNull(ArchiveEpisodeJson.unpack("not json"));
        assertNull(ArchiveEpisodeJson.unpack("{\"id\":\"x\"}"));
        assertNull(ArchiveEpisodeJson.unpack("{\"id\":\"x\",\"source\":\"no-such-source\",\"audioUrl\":\"\"}"));
    }
}
