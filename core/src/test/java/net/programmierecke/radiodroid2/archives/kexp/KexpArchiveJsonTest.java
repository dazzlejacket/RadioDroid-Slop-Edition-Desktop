package net.programmierecke.radiodroid2.archives.kexp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.archives.ArchiveTrack;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The reading of the answers of the streaming archive of KEXP, against real answers. */
class KexpArchiveJsonTest {

    @Test
    void readsTheAddressOfTheAudioOfAnHour() throws IOException {
        String json = resource("archives/kexp/streaming-url.json");
        KexpArchiveJson.Streaming streaming = KexpArchiveJson.parseStreamingUrl(json);
        assertNotNull(streaming);
        assertEquals("https://kexp-archive.streamguys1.com/content/kexp/20261221125008-2-2004-the-afternoon-show.mp3",
                streaming.url);
        assertEquals("https://kexp-archive.streamguys1.com/content/kexp/20261221155007-38-2052-drive-time.mp3",
                streaming.urlNext);
        assertEquals(1731L, streaming.offsetSeconds,
                "the requested hour begins 1731 seconds inside the file");
    }

    @Test
    void aChunkThatDoesNotExistIsNotAnAddress() {
        // The archive answers with an explicit null when no chunk holds the
        // moment. The JSON reader of Android turns such a null into the text
        // "null", which must never become the address of the player.
        assertNull(KexpArchiveJson.parseStreamingUrl(
                "{\"sg-url\":null,\"sg-url-next\":null,\"sg-offset\":null}"));
        assertNull(KexpArchiveJson.parseStreamingUrl(
                "{\"sg-url\":\"null\",\"sg-offset\":0}"));
        assertNull(KexpArchiveJson.parseStreamingUrl(""));
        assertNull(KexpArchiveJson.parseStreamingUrl("not json"));
    }

    @Test
    void readsTheProgramsOfTheStation() throws IOException {
        String json = resource("archives/kexp/programs.json");
        List<KexpArchiveJson.Program> programs = KexpArchiveJson.parsePrograms(json);
        assertTrue(programs.size() > 20, "the station lists dozens of programs");
        assertEquals("90.TEEN", programs.get(0).name);
        assertEquals("Astral Plane", programs.get(1).name);
        assertEquals("Rock", programs.get(0).tagList().get(0));
        assertNotNull(programs.get(0).imageUri);
        assertTrue(KexpArchiveJson.parsePrograms("{\"results\":[]}").isEmpty());
        assertTrue(KexpArchiveJson.parsePrograms("not json").isEmpty());
    }

    @Test
    void readsTheHostsOfTheStation() throws IOException {
        String json = resource("archives/kexp/hosts.json");
        List<KexpArchiveJson.Host> hosts = KexpArchiveJson.parseHosts(json);
        assertTrue(hosts.size() > 30, "the station lists dozens of hosts");
        assertEquals("Abbie", hosts.get(0).name);
    }

    @Test
    void theSongsOfAnHourCarryTheirRealPlaces() throws IOException {
        String json = resource("archives/kexp/plays-window.json");
        long windowStart = msUtc(2026, 12, 21, 20, 19, 4);
        long windowEnd = windowStart + 3_600_000L;
        // The audio file of that hour began 1731 seconds before it; the
        // places of the songs are counted from the beginning of the file.
        long fileStart = windowStart - 1731_000L;
        List<ArchiveTrack> tracks =
                KexpArchiveJson.parsePlays(json, windowStart, windowEnd, fileStart);
        assertTrue(tracks.size() >= 10, "the window of two hours holds many songs");
        ArchiveTrack first = tracks.get(0);
        assertEquals("Trentemøller", first.artist);
        assertEquals("Johnny Boy", first.title);
        Long expected = (msUtc(2026, 12, 21, 20, 19, 41) - fileStart) / 1000L;
        assertEquals(expected, first.offsetSeconds,
                "the place of the song is where it was really on the air");
        assertTrue(first.hasOffset());
    }

    @Test
    void aSongOutsideTheWindowHasNoPlaceInTheFile() throws IOException {
        String json = resource("archives/kexp/plays-window.json");
        long later = msUtc(2026, 12, 21, 21, 30, 0);
        List<ArchiveTrack> tracks =
                KexpArchiveJson.parsePlays(json, later, later + 3_600_000L, 0L);
        assertTrue(tracks.isEmpty(), "no play of the fixture lies in that other window");
    }

    @Test
    void airbreaksAndUntimedPlaysStayOut() {
        String json = "{\"results\":["
                + "{\"play_type\":\"airbreak\",\"airdate\":\"2026-12-21T12:24:27-08:00\",\"song\":\"\",\"artist\":\"\"},"
                + "{\"play_type\":\"trackplay\",\"airdate\":\"not a date\",\"song\":\"No time\",\"artist\":\"X\"},"
                + "{\"play_type\":\"trackplay\",\"airdate\":\"2026-12-21T12:27:08-08:00\",\"song\":\"Dopamine\",\"artist\":\"Shuttle\"}"
                + "]}";
        long windowStart = msUtc(2026, 12, 21, 20, 0, 0);
        List<ArchiveTrack> tracks =
                KexpArchiveJson.parsePlays(json, windowStart, windowStart + 3_600_000L, 0L);
        assertEquals(1, tracks.size());
        assertEquals("Dopamine", tracks.get(0).title);
        assertNull(tracks.get(0).album);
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

    static String resource(String name) throws IOException {
        try (java.io.InputStream stream =
                     KexpArchiveJsonTest.class.getResourceAsStream("/" + name)) {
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
}
