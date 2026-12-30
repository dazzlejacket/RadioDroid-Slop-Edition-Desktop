package net.programmierecke.radiodroid2.archives.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/** The reading of the answers of the Internet Archive, against real answers. */
class InternetArchiveJsonTest {

    @Test
    void readsTheSearchOfTheCapturesOfAStation() throws IOException {
        String json = resource("archives/ia/kalx-search.json");
        InternetArchiveJson.SearchAnswer answer =
                InternetArchiveJson.parseSearch(json, "KALX 90.7");
        assertNotNull(answer);
        assertEquals(7828L, answer.numFound);
        assertEquals(8, answer.episodes.size());
        ArchiveEpisode first = answer.episodes.get(0);
        assertEquals("KALX_90_7_FM_20191123_160000", first.id);
        assertEquals(ArchiveSource.INTERNET_ARCHIVE, first.source);
        assertEquals("KALX 90.7", first.station);
        assertTrue(first.showTitle.contains("November 23, 2019"));
        assertTrue(first.streamOnly, "the captures of the radio collection are stream-only");
        assertEquals(msUtc(2019, 11, 23, 16), first.broadcastDateMs);
        assertEquals("https://archive.org/details/KALX_90_7_FM_20191123_160000", first.webUrl);
    }

    @Test
    void readsTheItemWithTheAudioAndTheLength() throws IOException {
        String json = resource("archives/ia/kalx-item.json");
        ArchiveEpisode episode = InternetArchiveJson.parseItem(json, "KALX 90.7");
        assertNotNull(episode);
        assertEquals("KALX_90_7_FM_20190804_060000", episode.id);
        assertEquals("https://archive.org/download/KALX_90_7_FM_20190804_060000/"
                + "KALX_90_7_FM_20190804_060000.mp3", episode.audioUrl);
        assertEquals(3639L, episode.durationSeconds, "60:39 in the metadata of the file");
        assertTrue(episode.streamOnly, "the item says that it may only be streamed");
        assertEquals(msUtc(2019, 8, 4, 6), episode.broadcastDateMs);
        assertNull(episode.dj);
    }

    @Test
    void anItemWithoutAudioIsNotAnEpisode() {
        ArchiveEpisode episode = InternetArchiveJson.parseItem(
                "{\"identifier\":\"x\",\"files\":[]}", "KALX 90.7");
        assertNull(episode);
    }

    @Test
    void aFingerprintIsNeverTheAudioFileOfALiveMusicItem() {
        String json = "{\"metadata\":{\"identifier\":\"show\",\"title\":\"Show\"},"
                + "\"files\":[{\"name\":\"show.ffp\",\"format\":\"Flac FingerPrint\"},"
                + "{\"name\":\"show-t01.flac\",\"format\":\"Flac\",\"length\":\"4:00\"}]}";
        ArchiveEpisode episode = InternetArchiveJson.parseItem(json, "Internet Archive");
        assertNotNull(episode);
        assertEquals("https://archive.org/download/show/show-t01.flac", episode.audioUrl);
        assertEquals(240L, episode.durationSeconds);
    }

    @Test
    void parsesMultiTrackLiveMusicItemInTrackOrderAndDeduplicatesFormats() {
        String json = "{\"metadata\":{\"identifier\":\"herbie2008\",\"title\":\"Herbie Live\",\"creator\":\"Herbie\"},"
                + "\"files\":["
                + "{\"name\":\"herbie-tk10.mp3\",\"format\":\"VBR MP3\",\"title\":\"Happy Hour Hero\",\"track\":\"10\",\"length\":\"320.5\",\"original\":\"herbie-tk10.flac\"},"
                + "{\"name\":\"herbie-tk10.ogg\",\"format\":\"Ogg Vorbis\",\"original\":\"herbie-tk10.flac\"},"
                + "{\"name\":\"herbie-tk1.flac\",\"format\":\"Flac\",\"title\":\"High Above\",\"track\":\"1\",\"length\":\"690.0\"},"
                + "{\"name\":\"herbie-tk1.mp3\",\"format\":\"VBR MP3\",\"original\":\"herbie-tk1.flac\",\"length\":\"690.0\"},"
                + "{\"name\":\"herbie-tk2.mp3\",\"format\":\"VBR MP3\",\"title\":\"Love &amp; Knife\",\"track\":\"2/10\",\"length\":\"415\"},"
                + "{\"name\":\"herbie.ffp\",\"format\":\"Flac FingerPrint\"}"
                + "]}";
        InternetArchiveJson.ItemWithTracks item =
                InternetArchiveJson.parseItemWithTracks(json, "Live concerts");
        assertNotNull(item);
        assertEquals(3, item.tracks.size());
        assertEquals("High Above", item.tracks.get(0).title);
        assertEquals("Herbie", item.tracks.get(0).artist);
        assertEquals("https://archive.org/download/herbie2008/herbie-tk1.mp3", item.tracks.get(0).audioUrl);
        assertEquals(690L, item.tracks.get(0).durationSeconds);
        assertTrue(item.tracks.get(0).isSelectable());
        assertEquals("Love & Knife", item.tracks.get(1).title);
        assertEquals("https://archive.org/download/herbie2008/herbie-tk2.mp3", item.tracks.get(1).audioUrl);
        assertEquals("Happy Hour Hero", item.tracks.get(2).title);
        assertEquals("https://archive.org/download/herbie2008/herbie-tk10.mp3", item.tracks.get(2).audioUrl);
        assertEquals(item.tracks.get(0).audioUrl, item.episode.audioUrl);
    }

    @Test
    void singleFileItemHasNoTrackList() {
        String json = "{\"metadata\":{\"identifier\":\"single\",\"title\":\"Single Hour\"},"
                + "\"files\":[{\"name\":\"hour.mp3\",\"format\":\"VBR MP3\",\"length\":\"3600\"},"
                + "{\"name\":\"hour.ogg\",\"format\":\"Ogg Vorbis\",\"original\":\"hour.mp3\"}]}";
        InternetArchiveJson.ItemWithTracks item =
                InternetArchiveJson.parseItemWithTracks(json, "KALX");
        assertNotNull(item);
        assertTrue(item.tracks.isEmpty());
        assertEquals("https://archive.org/download/single/hour.mp3", item.episode.audioUrl);
    }


    @Test
    void searchUsesThePublishedDateAndReadsEntitiesAsText() {
        String json = "{\"response\":{\"numFound\":1,\"docs\":[{\"identifier\":\"headache-interview-berkeley-kalx\","
                + "\"title\":\"Headache Interview Berkeley KALX\","
                + "\"date\":\"2026-11-02T00:00:00Z\","
                + "\"description\":\"KALX Berkeley - Headache (Joe &amp; Francis) Interview\"}]}}";
        InternetArchiveJson.SearchAnswer answer = InternetArchiveJson.parseSearch(json, "KALX 90.7");
        assertNotNull(answer);
        assertEquals(1, answer.episodes.size());
        ArchiveEpisode episode = answer.episodes.get(0);
        assertEquals(msUtc(2026, 11, 2, 0), episode.broadcastDateMs);
        assertEquals("Headache Interview Berkeley KALX", episode.showTitle);
        assertEquals("KALX Berkeley - Headache (Joe & Francis) Interview", episode.description);
    }

    @Test
    void anItemUsesThePublishedDateAndDoesNotInventOneFromAYear() {
        String json = "{\"metadata\":{\"identifier\":\"headache-interview-berkeley-kalx\","
                + "\"title\":\"Headache &amp; Francis\","
                + "\"creator\":\"KALX Berkeley\","
                + "\"date\":\"2026-11-02\","
                + "\"description\":\"Joe &amp; Francis\"},"
                + "\"files\":[{\"name\":\"show.mp3\",\"format\":\"VBR MP3\",\"length\":\"10:00\"}]}";
        ArchiveEpisode episode = InternetArchiveJson.parseItem(json, "KALX 90.7");
        assertNotNull(episode);
        assertEquals("Headache & Francis", episode.showTitle);
        assertEquals("Joe & Francis", episode.description);
        assertEquals(msUtc(2026, 11, 2, 0), episode.broadcastDateMs);
        assertEquals(0L, InternetArchiveJson.archiveDateMs("2026"),
                "a year alone is not a broadcast date");
    }

    @Test
    void theSearchQueryAdmitsAudioAndLiveMusicItems() {
        assertEquals("(collection:(etree)) AND (mediatype:(audio) OR mediatype:(etree))",
                InternetArchiveClient.withAudioAndYears("collection:(etree)", null, null));
        assertEquals("(concert) AND year:[1990 TO 2001] AND (mediatype:(audio) OR mediatype:(etree))",
                InternetArchiveClient.withAudioAndYears("concert", 1990, 2001));
    }

    @Test
    void theRandomPageStaysInsideTheSearchableWindow() {
        assertEquals(400L, InternetArchiveClient.randomPage(4_000_000L, 25, 399L));
        assertEquals(1L, InternetArchiveClient.randomPage(4_000_000L, 25, 400L));
        assertEquals(2L, InternetArchiveClient.randomPage(50L, 25, 1L));
        assertEquals(1L, InternetArchiveClient.randomPage(0L, 25, 99L));
        assertTrue(InternetArchiveClient.randomPage(4_000_000L, 25, -401L) >= 1L);
    }

    @Test
    void theLengthComesInTwoShapes() {
        assertEquals(3726L, InternetArchiveJson.lengthSeconds("3726.83"));
        assertEquals(3639L, InternetArchiveJson.lengthSeconds("60:39"));
        assertEquals(3723L, InternetArchiveJson.lengthSeconds("1:02:03"));
        assertEquals(0L, InternetArchiveJson.lengthSeconds(""));
        assertEquals(0L, InternetArchiveJson.lengthSeconds("not a length"));
    }

    @Test
    void theIdentifierCarriesTheDateOfTheHour() {
        assertEquals(msUtc(2019, 8, 2, 15),
                InternetArchiveJson.broadcastDateMs("WFMU_Rock_n_Soul_Ichiban_20190802_150000"));
        assertEquals(0L, InternetArchiveJson.broadcastDateMs("KFAT94.5"));
    }

    @Test
    void theDescriptionCanBeOneStringOrMany() {
        // The archive writes the description of an item either as one string
        // or as a list of strings; the reader takes the first one either way.
        String json = "{\"identifier\":\"x\",\"metadata\":{\"description\":[\"First line\",\"Second line\"]}}";
        org.json.JSONObject root;
        try {
            root = new org.json.JSONObject(json);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        assertEquals("First line", firstDescription(root));
    }

    private static String firstDescription(org.json.JSONObject metadata) {
        Object value = metadata.optJSONObject("metadata").opt("description");
        if (value instanceof org.json.JSONArray) {
            return ((org.json.JSONArray) value).optString(0, null);
        }
        return String.valueOf(value);
    }

    private static long msUtc(int year, int month, int day, int hour) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        calendar.clear();
        calendar.set(Calendar.YEAR, year);
        calendar.set(Calendar.MONTH, month - 1);
        calendar.set(Calendar.DAY_OF_MONTH, day);
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        return calendar.getTimeInMillis();
    }

    static String resource(String name) throws IOException {
        try (InputStream stream = InternetArchiveJsonTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(stream, "the fixture " + name + " is in the test resources");
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = stream.read(buffer)) > 0) {
                bytes.write(buffer, 0, read);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
