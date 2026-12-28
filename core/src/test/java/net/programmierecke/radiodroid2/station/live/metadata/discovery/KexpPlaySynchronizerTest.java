/*
 * Ported from RadioDroid (radiodroid-modern)
 * KexpPlaySynchronizerTest.java (KEXP 5-play fix, uncommitted working tree of
 * 2026-12-21). Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the bundled registry is read from src/main/resources.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource;
import net.programmierecke.radiodroid2.station.live.metadata.NormalizedTrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackEventTracker;
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobblePolicy;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import okhttp3.HttpUrl;

class KexpPlaySynchronizerTest {

    // 2026-12-22T02:00:00Z
    private static final long BASE = DiscoveryParsers.timestamp("2026-12-21T18:00:00-08:00");

    private static String sampleFivePlayPayload() throws Exception {
        JSONArray results = new JSONArray();
        // results[0]: airbreak at 18:04:24-08:00 (+264s)
        results.put(new JSONObject()
                .put("id", 3748099)
                .put("play_type", "airbreak")
                .put("airdate", "2026-12-21T18:04:24-08:00")
                .put("artist", JSONObject.NULL)
                .put("song", JSONObject.NULL)
                .put("album", JSONObject.NULL)
                .put("image_uri", ""));
        // results[1]: Low - Just Like Christmas at 17:59:55-08:00 (-5s)
        results.put(new JSONObject()
                .put("id", 3748098)
                .put("play_type", "trackplay")
                .put("airdate", "2026-12-21T17:59:55-08:00")
                .put("artist", "Low")
                .put("song", "Just Like Christmas")
                .put("album", "Christmas")
                .put("release_id", "8ff4cd38-9f9c-426b-8a6c-e302cd38655e")
                .put("release_group_id", "031c1507-7402-3727-a102-f01403f52df3")
                .put("image_uri", "https://dn710005.ca.archive.org/0/items/mbid-8ff4cd38-9f9c-426b-8a6c-e302cd38655e/mbid-8ff4cd38-9f9c-426b-8a6c-e302cd38655e-34690870793_thumb500.jpg")
                .put("thumbnail_uri", "https://ia800103.us.archive.org/32/items/mbid-8ff4cd38-9f9c-426b-8a6c-e302cd38655e/mbid-8ff4cd38-9f9c-426b-8a6c-e302cd38655e-34690870793_thumb250.jpg"));
        // results[2]: Low - Days Like These at 17:56:25-08:00 (-215s)
        results.put(new JSONObject()
                .put("id", 3748097)
                .put("play_type", "trackplay")
                .put("airdate", "2026-12-21T17:56:25-08:00")
                .put("artist", "Low")
                .put("song", "Days Like These")
                .put("album", "HEY WHAT")
                .put("image_uri", "")
                .put("thumbnail_uri", "https://dn721905.ca.archive.org/32/items/mbid-e2744bc4-5c6b-4298-b9c1-2406bb8d2a99/thumb250.jpg"));
        // results[3]: The Cure - A Fragile Thing at 17:51:38-08:00
        results.put(new JSONObject()
                .put("id", 3748095)
                .put("play_type", "trackplay")
                .put("airdate", "2026-12-21T17:51:38-08:00")
                .put("artist", "The Cure")
                .put("song", "A Fragile Thing")
                .put("album", "Songs of a Lost World")
                .put("release_group_id", "8747eccc-8c1b-46c2-8e5b-cfbd2e2a9543")
                .put("image_uri", "")
                .put("thumbnail_uri", ""));
        // results[4]: Duplicate of 3748098 to verify deduplication
        results.put(new JSONObject()
                .put("id", 3748098)
                .put("play_type", "trackplay")
                .put("airdate", "2026-12-21T17:59:55-08:00")
                .put("artist", "Low")
                .put("song", "Just Like Christmas")
                .put("album", "Christmas")
                .put("image_uri", "https://dn710005.ca.archive.org/0/items/mbid-8ff4cd38-9f9c-426b-8a6c-e302cd38655e/mbid-8ff4cd38-9f9c-426b-8a6c-e302cd38655e-34690870793_thumb500.jpg"));
        return new JSONObject().put("results", results).toString();
    }

    @Test
    void synchronizesWithBufferedAudioInsteadOfJumpingAhead() throws Exception {
        List<KexpPlayTimeline.Play> plays = KexpPlayTimeline.parsePlays(sampleFivePlayPayload());
        // Deduplicated from 5 rows down to 4 unique plays, sorted chronologically.
        assertEquals(4, plays.size());
        assertEquals(3748095, plays.get(0).id);
        assertEquals(3748099, plays.get(3).id);

        KexpPlaySynchronizer sync = new KexpPlaySynchronizer(15_000L);
        // Wall clock is 18:00:15 (20s after Just Like Christmas started),
        // player has 35s buffered -> effective delay = 50s -> playhead is at 17:59:25.
        // Listener is STILL hearing "Days Like These" (started 17:56:25)!
        long now = BASE + 15_000L;
        KexpPlayTimeline.Selection s1 = sync.ingest(plays, now, 35_000L);
        assertEquals(KexpPlayTimeline.Status.TRACK, s1.status);
        assertNotNull(s1.track);
        assertEquals("Days Like These", s1.track.title);
        assertEquals("Low", s1.track.artist);
        // Thumbnail fallback used when image_uri is empty.
        assertTrue(s1.track.artworkUrl.contains("dn721905.ca.archive.org"));

        // Next transition should be scheduled when "Just Like Christmas" (17:59:55) + 50s = 18:00:45
        long expectedTransition = DiscoveryParsers.timestamp("2026-12-21T17:59:55-08:00") + 50_000L;
        assertEquals(expectedTransition, s1.nextTransitionMillis);

        // At 18:00:46 (playhead = 17:59:56), audio reaches "Just Like Christmas"!
        KexpPlayTimeline.Selection s2 = sync.evaluate(BASE + 46_000L, 35_000L);
        assertEquals(KexpPlayTimeline.Status.TRACK, s2.status);
        assertNotNull(s2.track);
        assertEquals("Just Like Christmas", s2.track.title);
        // Direct archive.org image_uri accepted (no coverartarchive 307 redirect!)
        assertTrue(s2.track.artworkUrl.startsWith("https://dn710005.ca.archive.org/"));
    }

    @Test
    void bufferJitterNeverJumpsBackwardsToPreviousSong() throws Exception {
        List<KexpPlayTimeline.Play> plays = KexpPlayTimeline.parsePlays(sampleFivePlayPayload());
        KexpPlaySynchronizer sync = new KexpPlaySynchronizer(15_000L);

        // Advance cleanly onto "Just Like Christmas" (airdate 17:59:55) with 30s buffer (delay 45s)
        // at wall clock 18:00:45 -> playhead 18:00:00.
        KexpPlayTimeline.Selection s1 = sync.ingest(plays, BASE + 45_000L, 30_000L);
        assertEquals("Just Like Christmas", s1.track.title);

        // Buffer spikes to 45s (delay 60s) 2 seconds later -> playhead appears to move back.
        // Synchronizer MUST NOT jump backwards to "Days Like These"!
        KexpPlayTimeline.Selection s2 = sync.evaluate(BASE + 47_000L, 45_000L);
        assertEquals(KexpPlayTimeline.Status.TRACK, s2.status);
        assertNotNull(s2.track);
        assertEquals("Just Like Christmas", s2.track.title);
    }

    @Test
    void airbreakWaitsForBufferedSongToFinishThenClearsStaleTrack() throws Exception {
        List<KexpPlayTimeline.Play> plays = KexpPlayTimeline.parsePlays(sampleFivePlayPayload());
        KexpPlaySynchronizer sync = new KexpPlaySynchronizer(15_000L);

        // Airbreak starts at 18:04:24. At wall clock 18:04:40 with 30s buffer (delay 45s),
        // playhead is 18:03:55 -> listener is STILL hearing "Just Like Christmas"!
        long airbreakTime = DiscoveryParsers.timestamp("2026-12-21T18:04:24-08:00");
        KexpPlayTimeline.Selection duringSong = sync.ingest(plays, airbreakTime + 16_000L, 30_000L);
        assertEquals(KexpPlayTimeline.Status.TRACK, duringSong.status);
        assertNotNull(duringSong.track);
        assertEquals("Just Like Christmas", duringSong.track.title);

        // At wall clock 18:05:15 with 30s buffer (playhead 18:04:30), airbreak reaches the listener!
        KexpPlayTimeline.Selection duringBreak = sync.evaluate(airbreakTime + 51_000L, 30_000L);
        assertEquals(KexpPlayTimeline.Status.AIRBREAK, duringBreak.status);
        assertNull(duringBreak.track);
    }

    @Test
    void longSongStaysFreshPastSixMinutesAndStaleSongExpiresAfterTwelveMinutes() throws Exception {
        JSONArray results = new JSONArray().put(new JSONObject()
                .put("id", 9001)
                .put("play_type", "trackplay")
                .put("airdate", "2026-12-21T18:00:00-08:00")
                .put("artist", "Mogwai")
                .put("song", "My Father, My King")
                .put("album", "My Father, My King")
                .put("image_uri", "https://dn710005.ca.archive.org/0/items/mbid-test/cover.jpg"));
        List<KexpPlayTimeline.Play> plays = KexpPlayTimeline.parsePlays(
                new JSONObject().put("results", results).toString());
        KexpPlaySynchronizer sync = new KexpPlaySynchronizer(15_000L);

        // 8 minutes into a long KEXP song (with 30s buffer): still fresh and valid!
        long eightMinLater = BASE + 8 * 60_000L + 45_000L;
        KexpPlayTimeline.Selection s8 = sync.ingest(plays, eightMinLater, 30_000L);
        assertEquals(KexpPlayTimeline.Status.TRACK, s8.status);
        assertNotNull(s8.track);
        assertEquals(TrackFreshness.RECENT, s8.track.freshnessAt(eightMinLater));

        // 13 minutes with no new play: stale!
        long thirteenMinLater = BASE + 13 * 60_000L + 45_000L;
        KexpPlayTimeline.Selection s13 = sync.evaluate(thirteenMinLater, 30_000L);
        assertEquals(KexpPlayTimeline.Status.STALE, s13.status);
        assertNull(s13.track);
    }

    @Test
    void repeatedPollsAndJitterDoNotCauseDuplicateEventsOrDuplicateScrobbles() throws Exception {
        List<KexpPlayTimeline.Play> plays = KexpPlayTimeline.parsePlays(sampleFivePlayPayload());
        KexpPlaySynchronizer sync = new KexpPlaySynchronizer(15_000L);
        TrackEventTracker tracker = new TrackEventTracker();
        LfmScrobblePolicy scrobblePolicy = new LfmScrobblePolicy(30);

        // Repeated polls while "Just Like Christmas" plays (including buffer jitter)
        long t0 = BASE + 45_000L;
        int newEvents = 0;
        long[] buffers = {30_000L, 42_000L, 28_000L, 35_000L};
        for (int i = 0; i < buffers.length; i++) {
            long now = t0 + i * 15_000L;
            KexpPlayTimeline.Selection sel = sync.ingest(plays, now, buffers[i]);
            assertNotNull(sel.track);
            NormalizedTrackMetadata norm = TrackMetadataNormalizer.normalize(
                    new NormalizedTrackMetadata.Builder()
                            .stationId("kexp-uuid").stationName("KEXP")
                            .rawArtist(sel.track.artist).rawTitle(sel.track.title)
                            .album(sel.track.album).eventStamp(sel.track.stamp)
                            .source(MetadataSource.DISCOVERY)
                            .freshness(sel.track.freshnessAt(now))
                            .timestamp(now));
            if (tracker.isNewEvent(norm)) {
                newEvents++;
                scrobblePolicy.onTrackChanged(norm.getSongArtist(),
                        TrackMetadataNormalizer.scrobbleTitle(norm),
                        String.valueOf(norm.getEventStamp()), now);
                scrobblePolicy.onPlaybackChanged(true, now);
            }
        }
        assertEquals(1, newEvents, "Repeated polls with buffer jitter must emit only 1 event");
        assertEquals(LfmScrobblePolicy.Decision.READY, scrobblePolicy.evaluate(t0 + 45_000L));
        scrobblePolicy.markScrobbled();
        assertEquals(LfmScrobblePolicy.Decision.ALREADY_SCROBBLED, scrobblePolicy.evaluate(t0 + 60_000L));
    }

    @Test
    void bundledRegistryUsesFivePlayKexpEndpointAndWorkingMelodiaHlsStreams() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/resources/metadata_sources.json")),
                StandardCharsets.UTF_8);
        DiscoveryRegistry registry = new DiscoveryRegistry(json);

        DiscoveryRegistry.Entry kexp = registry.find(
                HttpUrl.get("https://kexp.streamguys1.com/kexp160.aac"), "");
        assertNotNull(kexp);
        assertEquals("https://api.kexp.org/v2/plays/?limit=5&format=json", kexp.endpoint.toString());
        assertNotNull(registry.find(new StationFacts(
                HttpUrl.get("https://kexp.streamguys1.com/kexp-other.aac"),
                HttpUrl.get("https://www.kexp.org/"), "KEXP"), ""));

        DiscoveryRegistry.Entry melodia = registry.find(
                HttpUrl.get("https://master.letio.com/io/?gs=7000&idCDN=90&try=0&type=segments.m3u8"), "");
        assertNotNull(melodia);
        assertEquals("melodia", melodia.id);

        DiscoveryRegistry.Entry paradiseRock = registry.find(
                HttpUrl.get("https://stream.radioparadise.com/rock-flac"), "");
        assertNotNull(paradiseRock);
        assertEquals("radioparadise-rock", paradiseRock.id);
        assertEquals("https://api.radioparadise.com/api/now_playing?chan=2",
                paradiseRock.endpoint.toString());
        String body = "{\"artist\":\"Radiohead\",\"title\":\"Everything in Its Right Place\","
                + "\"album\":\"Kid A\",\"cover\":\"https://img.radioparadise.com/covers/lrg/12345.jpg\"}";
        HttpUrl stream = HttpUrl.get("https://stream.radioparadise.com/rock-flac");
        DiscoveryTrack paradiseTrack = DiscoveryParsers.parse(paradiseRock.kind, "application/json", body,
                stream, paradiseRock.identity, System.currentTimeMillis(), paradiseRock.config);
        assertNotNull(paradiseTrack);
        assertEquals("Radiohead", paradiseTrack.artist);
        assertEquals("Everything in Its Right Place", paradiseTrack.title);
        assertEquals("Kid A", paradiseTrack.album);
        assertEquals("https://img.radioparadise.com/covers/lrg/12345.jpg", paradiseTrack.artworkUrl);
    }
}
