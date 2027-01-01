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
 * Scalable catalog provider for Radio Paradise using its official public
 * channel list endpoint ({@code https://api.radioparadise.com/api/list_chan}).
 */
public final class RadioParadiseCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "radioparadise";
    public static final String COLLECTION_ID = "radioparadise-all";
    static final String LIST_CHAN_URL = "https://api.radioparadise.com/api/list_chan";

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "Radio Paradise";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return "https://radioparadise.com/";
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        String body = CatalogHttp.get(httpClient, LIST_CHAN_URL, 512 * 1024);
        return parseChannelListJson(body);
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
                "Radio Paradise",
                "Listener-supported eclectic mixes in lossless FLAC & AAC",
                "https://radioparadise.com/",
                stations.get(0).iconUrl,
                "US",
                stations));
    }

    @NotNull
    public static List<CatalogStation> parseChannelListJson(@Nullable String body) {
        if (body == null || body.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> result = new ArrayList<>();
        try {
            JSONArray channels = new JSONArray(body);
            for (int i = 0; i < channels.length(); i++) {
                JSONObject ch = channels.optJSONObject(i);
                if (ch == null) continue;
                String chanId = ch.optString("chan", "").trim();
                String title = ch.optString("title", "").trim();
                String slug = ch.optString("slug", "").trim();
                if (chanId.isEmpty() || title.isEmpty()) continue;

                String prefix = streamPrefixFor(chanId, slug);
                if (prefix == null) continue;

                String icon = "https://img.radioparadise.com/channels/0/" + chanId + "/cover_512x512/0.jpg";
                String flacUrl = "https://stream.radioparadise.com/" + prefix + "flacm";
                String aacUrl = "https://stream.radioparadise.com/" + (prefix.isEmpty() ? "aac-128" : prefix + "128");
                String tags = "radio paradise,eclectic," + title.toLowerCase(Locale.ROOT);

                result.add(new CatalogStation(
                        CatalogStation.stableUuid(PROVIDER_ID, chanId + ":flac"),
                        PROVIDER_ID,
                        PROVIDER_ID,
                        "Radio Paradise",
                        COLLECTION_ID,
                        "Radio Paradise",
                        "Radio Paradise - " + title + " (FLAC)",
                        flacUrl,
                        "https://radioparadise.com/",
                        icon,
                        "",
                        "",
                        tags + ",flac,lossless",
                        "United States",
                        "US",
                        "english",
                        "FLAC",
                        1411,
                        false,
                        "Lossless FLAC mix from Radio Paradise"
                ));
                result.add(new CatalogStation(
                        CatalogStation.stableUuid(PROVIDER_ID, chanId + ":aac"),
                        PROVIDER_ID,
                        PROVIDER_ID,
                        "Radio Paradise",
                        COLLECTION_ID,
                        "Radio Paradise",
                        "Radio Paradise - " + title + " (128k AAC)",
                        aacUrl,
                        "https://radioparadise.com/",
                        icon,
                        "",
                        "",
                        tags + ",aac",
                        "United States",
                        "US",
                        "english",
                        "AAC",
                        128,
                        false,
                        "128k AAC mix from Radio Paradise"
                ));
            }
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
        return result;
    }

    @Nullable
    private static String streamPrefixFor(@NotNull String chanId, @NotNull String slug) {
        if ("0".equals(chanId) || "main-mix".equals(slug)) return "";
        if ("1".equals(chanId) || slug.contains("mellow")) return "mellow-";
        if ("2".equals(chanId) || slug.contains("rock")) return "rock-";
        if ("3".equals(chanId) || slug.contains("global") || slug.contains("world")) return "global-";
        if ("4".equals(chanId) || "5".equals(chanId) || slug.contains("beyond")) return "beyond-";
        if ("9".equals(chanId) || slug.contains("velvet")) return "velvet-";
        if ("13".equals(chanId) || slug.contains("parasoul")) return "parasoul-";
        if ("42".equals(chanId) || slug.contains("serenity")) return "serenity-";
        if ("945".equals(chanId) || slug.contains("kfat")) return "kfat-";
        return slug.isEmpty() ? null : slug.replace("-mix", "") + "-";
    }
}
