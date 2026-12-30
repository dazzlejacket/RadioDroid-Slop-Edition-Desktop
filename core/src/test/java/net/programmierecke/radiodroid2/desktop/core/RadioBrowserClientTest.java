package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import net.programmierecke.radiodroid2.radiobrowser.DirectoryAccess;
import net.programmierecke.radiodroid2.radiobrowser.MirrorCircuit;
import net.programmierecke.radiodroid2.radiobrowser.RequestGate;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import org.junit.jupiter.api.Test;

class RadioBrowserClientTest {

    private static final String STATIONS_JSON = "["
            + "{\"stationuuid\":\"uuid-a\",\"name\":\"Jazz FM\",\"url\":\"http://a.invalid/s\","
            + "\"url_resolved\":\"https://a.invalid/stream\",\"tags\":\"Jazz,Soul\",\"country\":\"Germany\","
            + "\"countrycode\":\"de\",\"codec\":\"MP3\",\"bitrate\":128,\"votes\":50,\"clickcount\":1000,"
            + "\"lastcheckok\":1,\"hls\":0},"
            + "{\"name\":\"Broken entry without url\"},"
            + "{\"stationuuid\":\"uuid-b\",\"name\":\"HLS Radio\",\"url\":\"https://b.invalid/hls\","
            + "\"url_resolved\":\"\",\"tags\":\"Pop\",\"countrycode\":\"US\",\"codec\":\"AAC\","
            + "\"bitrate\":96,\"hls\":1}"
            + "]";

    @Test
    void parsesRadioBrowserJsonAndSkipsIncompleteEntries() {
        List<DesktopStation> stations = RadioBrowserClient.parseStations(STATIONS_JSON);
        assertEquals(2, stations.size());
        DesktopStation first = stations.get(0);
        assertEquals("uuid-a", first.key());
        assertEquals("https://a.invalid/stream", first.getPlaybackUrl());
        assertEquals("Jazz, Soul · Germany · MP3 128 kbps", first.describe());
        DesktopStation hls = stations.get(1);
        assertTrue(hls.isHls());
        assertEquals("DE", first.getCountryCode());
        assertEquals("US", hls.getCountryCode());
        // Empty url_resolved falls back to url.
        assertEquals("https://b.invalid/hls", hls.getPlaybackUrl());
    }

    @Test
    void mirrorFailoverUsesPortedDirectoryAccessAndCachesTheAnswer() {
        AtomicInteger firstMirrorCalls = new AtomicInteger();
        AtomicInteger secondMirrorCalls = new AtomicInteger();
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    String host = chain.request().url().host();
                    if (host.startsWith("de1.")) {
                        firstMirrorCalls.incrementAndGet();
                        return new Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(503)
                                .message("Service Unavailable")
                                .body(ResponseBody.create("", MediaType.parse("application/json")))
                                .build();
                    }
                    secondMirrorCalls.incrementAndGet();
                    return new Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(STATIONS_JSON, MediaType.parse("application/json")))
                            .build();
                })
                .build();
        DirectoryAccess directory = new DirectoryAccess(new MirrorCircuit(), new RequestGate(), 3,
                System::currentTimeMillis);
        RadioBrowserClient client = new RadioBrowserClient(fake, directory,
                Arrays.asList("de1.api.radio-browser.info", "de2.api.radio-browser.info"));

        RadioBrowserClient.StationsResult result = client.browse(RadioBrowserClient.BrowseMode.TOP_CLICK, "");
        assertNull(result.error);
        assertFalse(result.fromCache);
        assertEquals("de2.api.radio-browser.info", result.mirror);
        assertEquals(2, result.stations.size());
        assertEquals(1, firstMirrorCalls.get());
        assertEquals(1, secondMirrorCalls.get());
        assertNotNull(result.stations.get(0).getName());
    }

    @Test
    void resolvesOneHistoricalStationByItsRadioBrowserUuid() {
        String uuid = "12345678-1234-4abc-9def-123456789abc";
        AtomicReference<String> requestedPath = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        OkHttpClient fake = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    calls.incrementAndGet();
                    requestedPath.set(chain.request().url().encodedPath());
                    return new Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(ResponseBody.create(
                                    STATIONS_JSON.replace("uuid-a", uuid),
                                    MediaType.parse("application/json")))
                            .build();
                })
                .build();
        DirectoryAccess directory = new DirectoryAccess(new MirrorCircuit(), new RequestGate(), 3,
                System::currentTimeMillis);
        RadioBrowserClient client = new RadioBrowserClient(fake, directory,
                Arrays.asList("de1.api.radio-browser.info"));

        DesktopStation station = client.stationByUuid(uuid);
        assertNotNull(station);
        assertEquals(uuid, station.key());
        assertEquals("/json/stations/byuuid/" + uuid, requestedPath.get());
        assertEquals(1, calls.get());

        assertNull(client.stationByUuid("not-a-uuid"));
        assertEquals(1, calls.get(), "an invalid key must not spend a directory request");
    }
}
