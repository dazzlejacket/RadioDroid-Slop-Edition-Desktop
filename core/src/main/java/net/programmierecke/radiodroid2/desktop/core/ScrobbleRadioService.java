package net.programmierecke.radiodroid2.desktop.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryParsers;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoverySecurity;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryTrack;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KexpPlaySynchronizer;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KexpPlayTimeline;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KoopNowPlayingClient;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.StationFacts;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Desktop transport for the bundled ScrobbleRadio connector catalogue
 * (metadata_sources.json, ported from RadioDroid).
 *
 * <p>Matching is by exact stream URL, or by an unambiguous station homepage
 * host, never by station name. The parsers keep RadioDroid's metadata
 * cleaning, filter words and freshness rules. A connector record that
 * requires audio identity proof is not published here because the desktop
 * player has no audio-timing proof.</p>
 */
public final class ScrobbleRadioService {
    private static final long MAX_BYTES = 524_288L;
    private static final String CATALOGUE_RESOURCE = "/metadata_sources.json";

    private final DiscoveryRegistry registry;
    private final OkHttpClient baseClient;
    private final KoopNowPlayingClient koopClient = new KoopNowPlayingClient();

    public ScrobbleRadioService(OkHttpClient baseClient) {
        this(baseClient, loadBundledRegistry());
    }

    ScrobbleRadioService(OkHttpClient baseClient, DiscoveryRegistry registry) {
        this.baseClient = baseClient;
        this.registry = registry;
    }

    private static DiscoveryRegistry loadBundledRegistry() {
        try (InputStream in = ScrobbleRadioService.class.getResourceAsStream(CATALOGUE_RESOURCE)) {
            if (in == null) return new DiscoveryRegistry("{\"version\":1,\"sources\":[]}");
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return new DiscoveryRegistry(json);
        } catch (Exception unavailable) {
            try {
                return new DiscoveryRegistry("{\"version\":1,\"sources\":[]}");
            } catch (Exception impossible) {
                throw new IllegalStateException(impossible);
            }
        }
    }

    public int connectorCount() {
        return registry.size();
    }

    /** Finds the unique bundled connector for the station, or null. */
    public DiscoveryRegistry.Entry find(DesktopStation station) {
        if (station == null) return null;
        HttpUrl stream = HttpUrl.parse(station.getPlaybackUrl());
        if (stream == null) return null;
        HttpUrl homepage = HttpUrl.parse(station.getHomepage());
        StationFacts facts = new StationFacts(stream, homepage, station.getName());
        try {
            return registry.find(facts, "");
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Fetches and parses the connector response. Returns null when the source
     * is unreachable, returns a stale/invalid payload, is filtered by the
     * connector's filters, or would require unproven audio identity.
     *
     * <p>The {@code kexp} connector is handled by the buffered-audio timeline
     * ({@link KexpPlayTimeline} + {@link KexpPlaySynchronizer}); it is refused
     * here so that no second KEXP decision path exists.</p>
     */
    public DiscoveryTrack fetch(DiscoveryRegistry.Entry entry, DesktopStation station, long now) {
        if (entry == null || station == null) return null;
        if ("kexp".equals(entry.kind) || "wfmu".equals(entry.kind)) return null;
        if ("koop-dubbletrack".equals(entry.kind)) {
            KoopNowPlayingClient.LiveState live = koopClient.fetchLive(baseClient, now);
            return live == null ? null : live.track;
        }
        HttpUrl endpoint = entry.endpoint;
        HttpUrl stream = HttpUrl.parse(station.getPlaybackUrl());
        if (stream == null) return null;
        String text = fetchBody(entry);
        if (text == null) return null;
        DiscoveryTrack track = DiscoveryParsers.parse(entry.kind, lastContentType, text, stream,
                entry.identity, now, entry.config);
        if (track == null || track.requiresAudioIdentity || !track.fresh(now)) return null;
        return track;
    }

    /** Content type of the last {@link #fetchBody} response (diagnostics only). */
    private String lastContentType = "";

    /**
     * Fetches the connector endpoint's raw body with the shared transport
     * rules (HTTPS-only, allowed host, bounded size, JSON/XML/HTML types).
     * Returns null when the endpoint is unreachable or the payload invalid.
     */
    public String fetchBody(DiscoveryRegistry.Entry entry) {
        if (entry == null) return null;
        HttpUrl endpoint = entry.endpoint;
        if (!endpoint.isHttps()) return null;
        if (!DiscoverySecurity.allowedUrl(endpoint.newBuilder().query(null).build())
                && !DiscoverySecurity.allowedUrl(endpoint)) {
            return null;
        }
        OkHttpClient client = baseClient.newBuilder()
                .callTimeout(12, TimeUnit.SECONDS)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
        Request.Builder builder = new Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json,application/javascript,text/javascript,application/xml,text/xml,text/html")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "RadioDroidDesktop/1.0");
        if ("npr-cadence".equals(entry.kind)) {
            builder.post(RequestBody.create("{}", MediaType.get("application/json; charset=utf-8")));
        }
        try (Response response = client.newCall(builder.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            String type = response.header("Content-Type", "");
            if (type == null) type = "";
            lastContentType = type;
            String mime = type.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
            if (!mime.startsWith("application/json") && !mime.startsWith("application/xml")
                    && !mime.startsWith("text/xml") && !mime.startsWith("text/html")
                    && !mime.startsWith("application/javascript") && !mime.startsWith("text/javascript")
                    && !mime.endsWith("+json")) {
                return null;
            }
            ResponseBody body = response.body();
            if (body.contentLength() > MAX_BYTES) return null;
            if (body.source().request(MAX_BYTES + 1)) return null;
            return body.string();
        } catch (IOException unavailable) {
            return null;
        } catch (RuntimeException invalidPayload) {
            return null;
        }
    }
}
