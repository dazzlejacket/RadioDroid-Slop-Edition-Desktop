package net.programmierecke.radiodroid2.desktop.core;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.custom.CustomMetadataClient;
import net.programmierecke.radiodroid2.station.live.metadata.custom.CustomMetadataFreshness;
import net.programmierecke.radiodroid2.station.live.metadata.custom.CustomMetadataParser;
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Synchronous desktop fetch of a custom per-station metadata endpoint, using
 * RadioDroid's ported {@link CustomMetadataParser} and freshness rules. The
 * response is bounded to 256 KiB and parsed with DOCTYPE/XXE protections
 * inherited from the parser.
 */
public final class CustomMetadataService {
    private static final long MAX_BYTES = 256 * 1024;

    private CustomMetadataService() {
    }

    public static CustomMetadataParser.Track fetch(StationMetadataConfig config,
                                                   OkHttpClient baseClient) throws Exception {
        if (config == null) throw new IllegalArgumentException("Missing metadata config");
        HttpUrl endpoint = CustomMetadataClient.url(config.url);
        if (endpoint == null
                || (!"https".equalsIgnoreCase(endpoint.scheme())
                && !"http".equalsIgnoreCase(endpoint.scheme()))) {
            throw new IllegalArgumentException("Invalid metadata URL (http/https without credentials)");
        }
        OkHttpClient client = baseClient.newBuilder()
                .callTimeout(12, TimeUnit.SECONDS)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build();
        Request request = new Request.Builder()
                .url(endpoint)
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "RadioDroidDesktop/1.0")
                .header("Accept", "application/json, application/xml, text/xml, text/plain, */*")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("The song information link did not answer successfully");
            }
            ResponseBody body = response.body();
            if (body.source().request(MAX_BYTES + 1)) {
                throw new IOException("Metadata response is larger than 256 KiB");
            }
            String text = body.string();
            String contentType = response.header("Content-Type");
            return CustomMetadataParser.parse(text, config, contentType);
        }
    }

    public static TrackFreshness freshness(StationMetadataConfig config,
                                           CustomMetadataParser.Track track, long nowMillis) {
        if (config == null || track == null) return TrackFreshness.UNKNOWN;
        if (track.timestamp <= 0) return TrackFreshness.RECENT;
        return CustomMetadataFreshness.classify(track.timestamp, config.maxAgeSeconds, nowMillis);
    }
}
