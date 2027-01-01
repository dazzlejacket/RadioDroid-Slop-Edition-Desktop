package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import okhttp3.OkHttpClient;

/**
 * Scalable catalog provider for SomaFM using its official public JSON API
 * ({@code https://somafm.com/channels.json}).
 */
public final class SomaFmCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "somafm";
    public static final String COLLECTION_ID = "somafm-all";
    static final String CHANNELS_URL = "https://somafm.com/channels.json";

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "SomaFM";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return "https://somafm.com/";
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        String body = CatalogHttp.get(httpClient, CHANNELS_URL, 1024 * 1024);
        return parseChannelsJson(body);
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
                "SomaFM",
                "Listener-supported independent genre & ambient channels",
                "https://somafm.com/",
                stations.get(0).iconUrl,
                "US",
                stations));
    }

    @NotNull
    public static List<CatalogStation> parseChannelsJson(@Nullable String body) {
        if (body == null || body.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> result = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(body);
            JSONArray channels = root.optJSONArray("channels");
            if (channels == null) return Collections.emptyList();

            for (int i = 0; i < channels.length(); i++) {
                JSONObject ch = channels.optJSONObject(i);
                if (ch == null) continue;
                String id = ch.optString("id", "").trim();
                String title = ch.optString("title", "").trim();
                if (id.isEmpty() || title.isEmpty()) continue;

                String streamUrl = "https://ice2.somafm.com/" + id + "-128-aac";
                String icon = ch.optString("largeimage", "").trim();
                if (icon.isEmpty()) icon = ch.optString("image", "").trim();
                String genre = ch.optString("genre", "").trim().replace('|', ',');
                String desc = ch.optString("description", "").trim();
                String decade = title.toLowerCase(Locale.ROOT).contains("70s") ? "1970s" : "";
                String tags = genre.isEmpty() ? "somafm" : genre.toLowerCase(Locale.ROOT) + ",somafm";

                result.add(new CatalogStation(
                        CatalogStation.stableUuid(PROVIDER_ID, id),
                        PROVIDER_ID,
                        PROVIDER_ID,
                        "SomaFM",
                        COLLECTION_ID,
                        "SomaFM",
                        "SomaFM: " + title,
                        streamUrl,
                        "https://somafm.com/" + id + "/",
                        icon,
                        "",
                        decade,
                        tags,
                        "United States",
                        "US",
                        "english",
                        "AAC",
                        128,
                        false,
                        desc
                ));
            }
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
        return result;
    }
}
