package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryParsers;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryTrack;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KexpPlaySynchronizer;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KexpPlayTimeline;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class ScrobbleRadioServiceTest {

    private static DesktopStation station(String name, String url, String homepage) throws Exception {
        return DesktopStation.fromJson(new JSONObject()
                .put("stationuuid", "station-1")
                .put("name", name)
                .put("url_resolved", url)
                .put("homepage", homepage));
    }

    @Test
    void bundlesAndMatchesScrobbleRadioCatalogueByExactStreamOrHomepage() throws Exception {
        ScrobbleRadioService service = new ScrobbleRadioService(new OkHttpClient());
        assertEquals(174, service.connectorCount());

        // Exact stream association, independent of the station name.
        DesktopStation byStream = station("Renamed Directory Entry",
                "https://wyms.streamguys1.com/live?platform=88nine", "");
        DiscoveryRegistry.Entry streamEntry = service.find(byStream);
        assertNotNull(streamEntry);
        assertEquals("scrobbleradio-88nine", streamEntry.id);

        DesktopStation wfmuBest = station("WFMU – Best Available",
                "http://stream0.wfmu.org/freeform-best-available", "https://wfmu.org/");
        DiscoveryRegistry.Entry wfmuEntry = service.find(wfmuBest);
        assertNotNull(wfmuEntry);
        assertEquals("wfmu", wfmuEntry.id);
        assertEquals("wfmu", wfmuEntry.kind);

        // Unambiguous homepage host match for an alternate bitrate/mount.
        DesktopStation byHomepage = station("Anything", "https://example.invalid/other-mount",
                "https://radiomilwaukee.org/listen");
        DiscoveryRegistry.Entry homepageEntry = service.find(byHomepage);
        assertNotNull(homepageEntry);
        assertEquals("scrobbleradio-88nine", homepageEntry.id);

        // Unknown station is never matched heuristically by name.
        DesktopStation unknown = station("scrobbleradio-bfffm", "https://example.invalid/unknown",
                "https://example.invalid");
        assertNull(service.find(unknown));
    }

    @Test
    void jsonPathConnectorAppliesFieldMappingCleaningAndFilters() {
        long now = 1_800_000_000_000L;
        JSONObject config = new JSONObject()
                .put("artistPath", "data.artist")
                .put("titlePath", "data.title")
                .put("albumPath", "data.album")
                .put("timestampPath", "data.timestamp")
                .put("timezone", "UTC")
                .put("filters", new JSONArray().put("Ad Break").put("Station Ident"));
        String body = "{\"data\":{\"artist\":\"Miles Davis\",\"title\":\"So What - Radio Edit\"," +
                "\"album\":\"Kind of Blue\",\"timestamp\":" + now + "}}";
        HttpUrl stream = HttpUrl.get("https://example.invalid/stream");
        DiscoveryTrack track = DiscoveryParsers.parse("json-path", "application/json", body,
                stream, "test", now, config);
        assertNotNull(track);
        assertEquals("Miles Davis", track.artist);
        assertEquals("So What", track.title);
        assertEquals("Kind of Blue", track.album);
        assertEquals(now, track.stamp);
        assertFalse(track.requiresAudioIdentity);

        String filtered = "{\"data\":{\"artist\":\"Artist\",\"title\":\"Ad Break\"," +
                "\"album\":\"\",\"timestamp\":" + now + "}}";
        assertNull(DiscoveryParsers.parse("json-path", "application/json", filtered,
                stream, "test", now, config));

        String stale = "{\"data\":{\"artist\":\"Miles Davis\",\"title\":\"So What\"," +
                "\"album\":\"Kind of Blue\",\"timestamp\":" + (now - 20 * 60_000L) + "}}";
        assertNull(DiscoveryParsers.parse("json-path", "application/json", stale,
                stream, "test", now, config));
    }

    @Test
    void spinitronKexpAndNprParsersPreserveProviderConnectors() throws Exception {
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        long now = iso.parse("2026-12-20T13:15:00Z").getTime();
        HttpUrl stream = HttpUrl.get("https://example.invalid/stream");

        JSONObject spinConfig = new JSONObject().put("timezone", "UTC")
                .put("filters", new JSONArray().put("Democracy Now"));
        String spinHtml = "<tr class=\"spin-item\" data-spin=\"{&quot;a&quot;:&quot;Spinitron Artist&quot;," +
                "&quot;s&quot;:&quot;Spinitron Song - Radio Edit&quot;,&quot;r&quot;:&quot;Spinitron Album&quot;}\">" +
                "<td class=\"spin-time\">1:10 PM</td></tr>";
        DiscoveryTrack spin = DiscoveryParsers.parse("spinitron", "text/html", spinHtml,
                stream, "wyms", now, spinConfig);
        assertNotNull(spin);
        assertEquals("Spinitron Artist", spin.artist);
        assertEquals("Spinitron Song", spin.title);
        assertEquals("Spinitron Album", spin.album);
        assertEquals(iso.parse("2026-12-20T13:10:00Z").getTime(), spin.stamp);

        String kexpBody = "{\"results\":[{\"play_type\":\"trackplay\",\"artist\":\"KEXP Artist\"," +
                "\"song\":\"KEXP Song\",\"album\":\"KEXP Album\",\"airdate\":\"2026-12-20T13:10:00Z\"}]}";
        // The old single-entry kexp parser is retired: KEXP goes through the
        // 5-play timeline, which selects the play at the buffered playhead.
        java.util.List<KexpPlayTimeline.Play> kexpPlays = KexpPlayTimeline.parsePlays(kexpBody);
        KexpPlaySynchronizer kexpSync = new KexpPlaySynchronizer(15_000L);
        // 18 minutes after the single logged play: past the 12-minute lease -> stale.
        KexpPlayTimeline.Selection kexpSelection = kexpSync.ingest(kexpPlays,
                iso.parse("2026-12-20T13:15:00Z").getTime() + 13 * 60_000L, 0L);
        assertEquals(KexpPlayTimeline.Status.STALE, kexpSelection.status);
        KexpPlayTimeline.Selection kexpLive = kexpSync.ingest(kexpPlays,
                DiscoveryParsers.timestamp("2026-12-20T13:10:00Z") + 20_000L, 0L);
        assertEquals(KexpPlayTimeline.Status.TRACK, kexpLive.status);
        assertNotNull(kexpLive.track);
        assertEquals("KEXP Artist", kexpLive.track.artist);
        assertEquals("KEXP Song", kexpLive.track.title);
        assertEquals("KEXP Album", kexpLive.track.album);

        String nprBody = "{\"songs\":[{\"song\":{" +
                "\"start\":{\"utc\":\"2026-12-20T13:05:00Z\"}," +
                "\"end\":{\"utc\":\"2026-12-20T13:20:00Z\"}," +
                "\"artist\":\"NPR Artist\",\"title\":\"NPR Song\",\"album\":\"NPR Album\"}}]}";
        DiscoveryTrack npr = DiscoveryParsers.parse("npr-cadence", "application/json", nprBody,
                stream, "b90e054f-2565-42b1-aff5-c744bc8fc70d", now, new JSONObject().put("timezone", "UTC"));
        assertNotNull(npr);
        assertEquals("NPR Artist", npr.artist);
        assertEquals("NPR Song", npr.title);
    }

    @Test
    void invalidOrInsecureConnectorPayloadsAreRejected() {
        long now = java.time.Instant.parse("2026-12-20T13:15:00Z").toEpochMilli();
        HttpUrl stream = HttpUrl.get("https://example.invalid/stream");
        JSONObject config = new JSONObject().put("artistPath", "artist").put("titlePath", "title");
        // Wrong media type for JSON path is rejected.
        assertNull(DiscoveryParsers.parse("json-path", "text/plain",
                "{\"artist\":\"A\",\"title\":\"B\"}", stream, "", now, config));
        // A record requiring audio identity is flagged so the desktop transport
        // refuses to publish it without an audio timing proof.
        String chirp = "{\"docs\":[{\"artistName\":\"Artist\",\"trackName\":\"Title\"," +
                "\"albumName\":\"Album\",\"playedAt\":\"2026-12-20T13:10:00Z\"}]}";
        DiscoveryTrack audioIdentity = DiscoveryParsers.parse("chirp", "application/json", chirp,
                stream, "chirp", now, null);
        assertNotNull(audioIdentity);
        assertTrue(audioIdentity.requiresAudioIdentity);
    }
}
