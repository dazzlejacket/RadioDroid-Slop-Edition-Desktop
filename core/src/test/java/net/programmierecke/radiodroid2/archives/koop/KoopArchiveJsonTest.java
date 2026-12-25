package net.programmierecke.radiodroid2.archives.koop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;

import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The reading of the public rewind documents of KOOP. */
class KoopArchiveJsonTest {

    @Test
    void readsThePublicKeyThatTheStationPublishes() {
        String html = "<script src=\"https://embeddables.dubbletrack.com/embed.js?"
                + "publicKey=example-public-key&#038;v=1\"></script>";
        assertEquals("example-public-key", KoopArchiveJson.publicKeyFromPage(html));
        assertNull(KoopArchiveJson.publicKeyFromPage("<html></html>"));
    }

    @Test
    void readsTheLaunchWithoutKeepingMissingPieces() {
        KoopArchiveJson.Launch launch = KoopArchiveJson.parseLaunch(
                "{\"data\":{\"id\":\"stn_example\",\"type\":\"launches\",\"attributes\":{"
                        + "\"station_id\":\"stn_example\",\"token\":\"session-token\","
                        + "\"expires_at\":\"2026-12-25 03:10:50 UTC\"}}}");
        assertNotNull(launch);
        assertEquals("stn_example", launch.stationId);
        assertEquals("session-token", launch.accessToken);
        assertEquals(msUtc(2026, 12, 25, 3, 10, 50), launch.expiresAtMs);
        assertNull(KoopArchiveJson.parseLaunch("{}"));
        assertNull(KoopArchiveJson.parseLaunch("not json"));
    }

    @Test
    void readsAnAiringWithItsShowHostArtworkAndRealAudioStart() {
        List<ArchiveEpisode> episodes = KoopArchiveJson.parseAirings(airingsJson());
        assertEquals(1, episodes.size());
        ArchiveEpisode episode = episodes.get(0);
        assertEquals("air_show", episode.id);
        assertEquals(ArchiveSource.KOOP, episode.source);
        assertEquals("KOOP 91.7", episode.station);
        assertEquals("Double Heads Variety Hour", episode.showTitle);
        assertEquals("Dillon Minacci & Matt Fox", episode.dj);
        assertEquals("https://example.test/show-artwork.jpg", episode.artworkUrl);
        assertEquals("https://koop.org/program/double-heads-variety-hour", episode.webUrl);
        assertEquals(msUtc(2026, 12, 25, 0, 0, 0), episode.broadcastDateMs);
        assertEquals(40L, episode.offsetSeconds,
                "the scheduled show starts forty seconds after the recording");
        assertEquals(3680L, episode.durationSeconds,
                "the duration is the real recording, not an invented round hour");
        assertTrue(episode.streamOnly);
    }

    @Test
    void trackPlacesComeFromThePublishedPlayTimesOnly() {
        long audioStart = msUtc(2026, 12, 24, 23, 59, 20);
        String json = "{\"data\":["
                + track("trk_early", "2026-12-24T23:58:00+00:00", "Before", "DJ")
                + "," + track("trk_one", "2026-12-25T00:21:23+00:00", "Saltwater", "Amy Cook")
                + "]}";
        List<ArchiveTrack> tracks = KoopArchiveJson.parseTracks(json, audioStart);
        assertEquals(2, tracks.size());
        assertNull(tracks.get(0).offsetSeconds,
                "a play before the recording starts has no place in that audio");
        assertEquals(Long.valueOf(1323L), tracks.get(1).offsetSeconds);
        assertEquals("Saltwater", tracks.get(1).title);
        assertEquals("Amy Cook", tracks.get(1).artist);
    }

    @Test
    void relativePlaylistSegmentsBecomeAbsolute() {
        String playlist = "#EXTM3U\n#EXTINF:9.984,\nsegments/one.aac\nhttps://cdn.example/two.aac\n";
        String absolute = KoopArchiveJson.absolutizePlaylist(playlist,
                "https://dubbletrack.com/api/public/v1/stations/koop/show/1/playback.m3u8");
        assertTrue(absolute.contains("https://dubbletrack.com/api/public/v1/stations/koop/show/1/segments/one.aac"));
        assertTrue(absolute.contains("https://cdn.example/two.aac"));
    }

    @Test
    void playbackAccessTokenIsAddedOnlyToTheImmediateAddress() {
        String address = KoopArchiveJson.playbackUrlWithAccessToken(
                "https://dubbletrack.com/playback.m3u8?x=1", "example session/value");
        assertEquals("https://dubbletrack.com/playback.m3u8?x=1&access_token=example+session%2Fvalue", address);
    }

    private static String track(String id, String playedAt, String title, String artist) {
        return "{\"id\":\"" + id + "\",\"type\":\"tracks\",\"attributes\":{"
                + "\"played_at\":\"" + playedAt + "\",\"status\":\"published\","
                + "\"title\":\"" + title + "\",\"artist_name\":\"" + artist + "\"}}";
    }

    private static String airingsJson() {
        return "{\"data\":[{\"id\":\"air_show\",\"type\":\"airings\",\"attributes\":{"
                + "\"starts_at\":\"2026-12-25T00:00:00+00:00\","
                + "\"ends_at\":\"2026-12-25T01:00:00+00:00\","
                + "\"actual_starts_at\":\"2026-12-24T23:59:20+00:00\","
                + "\"actual_ends_at\":\"2026-12-25T01:00:40+00:00\","
                + "\"show_title\":\"Double Heads Variety Hour\","
                + "\"host_line\":\"Dillon Minacci & Matt Fox\","
                + "\"playback_url\":\"https://dubbletrack.com/playback.m3u8\"},"
                + "\"relationships\":{\"show\":{\"data\":{\"type\":\"shows\",\"id\":\"shw_show\"}}}}],"
                + "\"included\":[{\"id\":\"shw_show\",\"type\":\"shows\",\"attributes\":{"
                + "\"title\":\"Double Heads Variety Hour\","
                + "\"description\":\"A radio show.\","
                + "\"station_show_url\":\"https://koop.org/program/double-heads-variety-hour\","
                + "\"image\":{\"medium_square\":{\"url\":\"https://example.test/show-artwork.jpg\"}}}}]}";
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
