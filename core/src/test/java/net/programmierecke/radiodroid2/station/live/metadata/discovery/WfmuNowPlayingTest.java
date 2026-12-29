package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WfmuNowPlayingTest {
    @Test
    void separatesSongProgramAndAlbumFromTheLiveAnswer() {
        WfmuNowPlaying now = WfmuNowPlaying.parse("{\"program\":{\"id\":\"GT\","
                + "\"title_html\":\"Garbage Time with Cornelius Warwick\","
                + "\"description_html\":\"Official Crumb Cake Capital Of The World.\"},"
                + "\"episode\":{\"id\":172095,\"live_indicator_flag\":true},"
                + "\"segment\":{\"id\":5259500,\"artist_html\":\"Matt Gold &amp; Dustin Laurenzi\","
                + "\"title_html\":\"Arpeggio\",\"album_html\":\"Devotional Fade\","
                + "\"set_break_flag\":false,\"image\":null}}");
        assertNotNull(now);
        assertEquals(WfmuNowPlaying.Kind.MUSIC, now.kind);
        assertEquals("Matt Gold & Dustin Laurenzi", now.artist);
        assertEquals("Arpeggio", now.title);
        assertEquals("Devotional Fade", now.album);
        assertEquals("GT", now.programId);
        assertEquals("Garbage Time with Cornelius Warwick", now.programTitle);
        assertTrue(now.live);
        assertNotNull(now.track());
        assertEquals("Matt Gold & Dustin Laurenzi", now.track().artist);
        assertEquals("Arpeggio", now.track().title);
    }

    @Test
    void hostSpeechIsNotATrack() {
        WfmuNowPlaying now = WfmuNowPlaying.parse("{\"program\":{\"id\":\"GT\","
                + "\"title_html\":\"Garbage Time with Cornelius Warwick\"},"
                + "\"episode\":{\"id\":172095,\"live_indicator_flag\":true},"
                + "\"segment\":{\"id\":5259585,\"artist_html\":null,\"title_html\":null,"
                + "\"album_html\":null,\"set_break_flag\":true,\"set_break_text\":\"Your host speaks\","
                + "\"song_text_formatted_plaintext\":\"Your host speaks\"}}");
        assertNotNull(now);
        assertEquals(WfmuNowPlaying.Kind.SPEECH_OR_MISSING, now.kind);
        assertTrue(now.setBreak);
        assertEquals("Your host speaks", now.spokenText);
        assertNull(now.track());
    }

    @Test
    void missingSegmentsAndInvalidPayloadsAreNotSongs() {
        WfmuNowPlaying now = WfmuNowPlaying.parse("{\"program\":{\"id\":\"GT\",\"title_html\":\"Garbage Time\"},"
                + "\"episode\":{\"live_indicator_flag\":true},\"segment\":null}");
        assertNotNull(now);
        assertEquals(WfmuNowPlaying.Kind.SPEECH_OR_MISSING, now.kind);
        assertNull(now.track());
        assertNull(WfmuNowPlaying.parse("not json"));
    }


    @Test
    void aRealCapturedAnswerKeepsTheShowOutOfTheSongFields() throws Exception {
        WfmuNowPlaying now = WfmuNowPlaying.parse(resource("metadata/wfmu/wfmu-currentliveshows-music-5259586.json"));
        assertNotNull(now);
        assertEquals(WfmuNowPlaying.Kind.MUSIC, now.kind);
        assertEquals("Fairport Convention", now.artist);
        assertEquals("Who Knows Where the Time Goes?", now.title);
        assertEquals("Unhalfbricking", now.album);
        assertFalse(now.artist.contains("Garbage Time"));
        assertFalse(now.artist.contains("WFMU"));
        assertFalse(now.title.contains("Garbage Time"));
        assertEquals("Garbage Time with Cornelius Warwick", now.programTitle);
    }

    @Test
    void aRealCapturedHostBreakIsNotScrobbledAsMusic() throws Exception {
        WfmuNowPlaying now = WfmuNowPlaying.parse(resource("metadata/wfmu/wfmu-currentliveshows-talk.json"));
        assertNotNull(now);
        assertEquals(WfmuNowPlaying.Kind.SPEECH_OR_MISSING, now.kind);
        assertEquals("Your host speaks", now.spokenText);
        assertNull(now.track());
    }

    @Test
    void aRealCapturedTrackCanHaveNoAlbum() throws Exception {
        WfmuNowPlaying now = WfmuNowPlaying.parse(resource("metadata/wfmu/wfmu-currentliveshows-music-5259588.json"));
        assertNotNull(now);
        assertEquals(WfmuNowPlaying.Kind.MUSIC, now.kind);
        assertEquals("Ilyas Ahmed", now.artist);
        assertEquals("Come On", now.title);
        assertEquals("", now.album);
        assertNotNull(now.track());
    }

    @Test
    void htmlEntitiesAreDecodedWithoutChangingNames() {
        WfmuNowPlaying now = WfmuNowPlaying.parse("{\"program\":{\"id\":\"X\",\"title_html\":\"Show\"},"
                + "\"segment\":{\"id\":1,\"artist_html\":\"Bj&#xF6;rk &amp; Cocteau Twins\","
                + "\"title_html\":\"It&#039;s Oh So Quiet\",\"album_html\":\"Post\"}}");
        assertNotNull(now);
        assertEquals("Björk & Cocteau Twins", now.artist);
        assertEquals("It's Oh So Quiet", now.title);
        assertFalse(now.artist.contains("WFMU"));
    }
    private static String resource(String name) throws Exception {
        try (java.io.InputStream stream = WfmuNowPlayingTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(stream, "the fixture " + name + " is in the test resources");
            return new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
