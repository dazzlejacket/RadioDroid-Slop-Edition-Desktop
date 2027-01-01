package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

/**
 * Scalable catalog provider for NTS Radio (2 live channels + 16 Infinite
 * Mixtapes) via the official public NTS v2 API
 * ({@code https://www.nts.live/api/v2/mixtapes}).
 */
public final class NtsRadioCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "nts";
    public static final String COLLECTION_ID = "nts-all";
    static final String MIXTAPES_URL = "https://www.nts.live/api/v2/mixtapes";
    static final String LIVE_1_URL = "https://stream-relay-geo.ntslive.net/stream";
    static final String LIVE_2_URL = "https://stream-relay-geo.ntslive.net/stream2";

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "NTS Radio";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return "https://www.nts.live/";
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        String body = CatalogHttp.get(httpClient, MIXTAPES_URL, 1024 * 1024);
        return parseMixtapesJson(body);
    }

    @NotNull
    @Override
    public List<NetworkCollection> buildCollections(@NotNull List<CatalogStation> stations) {
        if (stations.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.singletonList(new NetworkCollection(
                COLLECTION_ID,
                PROVIDER_ID,
                "NTS Radio & Infinite Mixtapes",
                "London live radio & 16 themed infinite genre streams",
                "https://www.nts.live/",
                stations.get(0).iconUrl,
                "GB",
                stations));
    }

    @NotNull
    public static List<CatalogStation> parseMixtapesJson(@Nullable String body) {
        List<CatalogStation> result = new ArrayList<>();
        // Always include the two official NTS live channels.
        result.add(new CatalogStation(
                CatalogStation.stableUuid(PROVIDER_ID, "live-1"),
                PROVIDER_ID, PROVIDER_ID, "NTS Radio", COLLECTION_ID, "NTS Radio & Infinite Mixtapes",
                "NTS Radio 1", LIVE_1_URL, "https://www.nts.live/", "", "", "",
                "nts,eclectic,electronic,underground,london,live",
                "United Kingdom", "GB", "english", "MP3", 128, false,
                "NTS Radio Live Channel 1"));
        result.add(new CatalogStation(
                CatalogStation.stableUuid(PROVIDER_ID, "live-2"),
                PROVIDER_ID, PROVIDER_ID, "NTS Radio", COLLECTION_ID, "NTS Radio & Infinite Mixtapes",
                "NTS Radio 2", LIVE_2_URL, "https://www.nts.live/", "", "", "",
                "nts,eclectic,electronic,underground,london,live",
                "United Kingdom", "GB", "english", "MP3", 128, false,
                "NTS Radio Live Channel 2"));

        if (body == null || body.trim().isEmpty()) {
            return result;
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONArray items = root.optJSONArray("results");
            if (items == null) return result;

            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                String alias = item.optString("mixtape_alias", "").trim();
                String title = item.optString("title", "").trim();
                String streamUrl = item.optString("audio_stream_endpoint", "").trim();
                if (alias.isEmpty() || title.isEmpty() || streamUrl.isEmpty()) continue;

                String subtitle = item.optString("subtitle", "").trim();
                String desc = subtitle.isEmpty() ? item.optString("description", "").trim() : subtitle;
                String icon = extractArtwork(item.optJSONObject("media"));

                result.add(new CatalogStation(
                        CatalogStation.stableUuid(PROVIDER_ID, "mixtape:" + alias),
                        PROVIDER_ID,
                        PROVIDER_ID,
                        "NTS Radio",
                        COLLECTION_ID,
                        "NTS Radio & Infinite Mixtapes",
                        "NTS Mixtape: " + title,
                        streamUrl,
                        "https://www.nts.live/infinite-mixtapes/" + alias,
                        icon,
                        "",
                        "",
                        "nts,mixtape," + title.toLowerCase(java.util.Locale.ROOT),
                        "United Kingdom",
                        "GB",
                        "english",
                        "MP3",
                        128,
                        false,
                        desc
                ));
            }
        } catch (Exception ignored) {
            return result;
        }
        return result;
    }

    @NotNull
    private static String extractArtwork(@Nullable JSONObject media) {
        if (media == null) return "";
        for (String key : new String[] {"animation_large_landscape", "picture_medium", "picture_large", "picture_small"}) {
            String url = media.optString(key, "").trim();
            if (url.startsWith("http://") || url.startsWith("https://")) {
                return url;
            }
        }
        return "";
    }
}
