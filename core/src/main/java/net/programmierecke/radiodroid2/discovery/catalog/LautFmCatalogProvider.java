package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import okhttp3.OkHttpClient;

/**
 * Scalable catalog provider for laut.fm using its official documented public
 * REST API ({@code https://api.laut.fm/}).
 *
 * <p>Caches a curated set of top/popular stations locally for instant browsing
 * AND supports live remote search ({@code /search/stations?query=...}) across
 * laut.fm's thousands of user-curated genre, decade, artist, and niche
 * stations.</p>
 */
public final class LautFmCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "lautfm";
    public static final String COLLECTION_ID = "lautfm-featured";
    static final String TOP_STATIONS_URL = "https://api.laut.fm/stations?limit=100";
    static final String SEARCH_URL_PREFIX = "https://api.laut.fm/search/stations?limit=40&query=";

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "laut.fm";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return "https://laut.fm/";
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        String body = CatalogHttp.get(httpClient, TOP_STATIONS_URL, 2 * 1024 * 1024);
        return parseStationArrayJson(body);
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
                "laut.fm",
                "Thousands of curated niche, decade, artist & genre stations",
                "https://laut.fm/",
                stations.get(0).iconUrl,
                "DE",
                stations));
    }

    @NotNull
    @Override
    public List<CatalogStation> searchRemote(@NotNull OkHttpClient httpClient,
                                             @NotNull CatalogSearchQuery query) throws IOException {
        String q = !query.text.isEmpty() ? query.text
                : !query.artist.isEmpty() ? query.artist
                : !query.genre.isEmpty() ? query.genre
                : query.decade;
        if (q.length() < 2) {
            return Collections.emptyList();
        }
        String encoded = URLEncoder.encode(q, "UTF-8").replace("+", "%20");
        String body = CatalogHttp.get(httpClient, SEARCH_URL_PREFIX + encoded, 1024 * 1024);
        return parseSearchJson(body);
    }

    @NotNull
    public static List<CatalogStation> parseStationArrayJson(@Nullable String body) {
        if (body == null || body.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> result = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(body);
            for (int i = 0; i < arr.length(); i++) {
                CatalogStation station = parseStationObject(arr.optJSONObject(i));
                if (station != null) {
                    result.add(station);
                }
            }
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
        return result;
    }

    @NotNull
    public static List<CatalogStation> parseSearchJson(@Nullable String body) {
        if (body == null || body.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> result = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(body);
            JSONArray groups = root.optJSONArray("results");
            if (groups == null) return Collections.emptyList();
            for (int i = 0; i < groups.length(); i++) {
                JSONObject group = groups.optJSONObject(i);
                if (group == null) continue;
                JSONArray items = group.optJSONArray("items");
                if (items == null) continue;
                for (int j = 0; j < items.length(); j++) {
                    JSONObject item = items.optJSONObject(j);
                    if (item == null) continue;
                    CatalogStation st = parseStationObject(item.optJSONObject("station"));
                    if (st != null) {
                        result.add(st);
                    }
                }
            }
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
        return CatalogDeduplicator.deduplicateCatalog(result).items;
    }

    @Nullable
    private static CatalogStation parseStationObject(@Nullable JSONObject obj) {
        if (obj == null) return null;
        String slug = obj.optString("name", "").trim();
        if (slug.isEmpty()) return null;
        String displayName = obj.optString("display_name", "").trim();
        if (displayName.isEmpty()) displayName = slug;
        String streamUrl = obj.optString("stream_url", "").trim();
        if (streamUrl.isEmpty()) {
            streamUrl = "https://stream.laut.fm/" + slug;
        }
        String pageUrl = obj.optString("page_url", "").trim();
        if (pageUrl.isEmpty()) {
            pageUrl = "https://laut.fm/" + slug;
        }
        String icon = "";
        JSONObject images = obj.optJSONObject("images");
        if (images != null) {
            icon = images.optString("station_120x120", "").trim();
            if (icon.isEmpty()) icon = images.optString("station_80x80", "").trim();
            if (icon.isEmpty()) icon = images.optString("station", "").trim();
        }

        StringBuilder tags = new StringBuilder("laut.fm");
        JSONArray genres = obj.optJSONArray("genres");
        if (genres != null) {
            for (int i = 0; i < genres.length(); i++) {
                String g = genres.optString(i, "").trim().toLowerCase(Locale.ROOT);
                if (!g.isEmpty()) {
                    tags.append(",").append(g);
                }
            }
        }
        String desc = obj.optString("description", "").trim();
        if (desc.length() > 200) {
            desc = desc.substring(0, 200).trim();
        }
        String decade = CatalogSearchQuery.normalizeDecade(extractDecadeHint(displayName + " " + tags));

        return new CatalogStation(
                CatalogStation.stableUuid(PROVIDER_ID, slug),
                PROVIDER_ID,
                PROVIDER_ID,
                "laut.fm",
                COLLECTION_ID,
                "laut.fm",
                "laut.fm - " + displayName,
                streamUrl,
                pageUrl,
                icon,
                "",
                decade,
                tags.toString(),
                "Germany",
                "DE",
                "german",
                "MP3",
                128,
                false,
                desc
        );
    }

    @NotNull
    private static String extractDecadeHint(@NotNull String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\b((?:19|20)?[5-9]0(?:s|er)|2000(?:s|er))\\b", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text);
        return m.find() ? m.group(1) : "";
    }
}
