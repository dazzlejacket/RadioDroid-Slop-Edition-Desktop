package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.utils.HtmlText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;

/**
 * Scalable catalog provider for YouRadio / Exclusive Radio and YouRadio Music
 * Vault (individual years 1950-2026).
 *
 * <p>Consumes the official public JSON catalog endpoints used by
 * {@code https://you.radio/stations}, {@code https://you.radio/style/all-stations},
 * and {@code https://you.radio/style/music-vault}:
 * {@code https://manager.uber.radio/api/public/style/slug/all-stations} and
 * {@code https://manager.uber.radio/api/public/style/slug/music-vault}.</p>
 */
public final class YouRadioCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "youradio";
    public static final String COLLECTION_EXCLUSIVE = "youradio-exclusive";
    public static final String COLLECTION_MUSIC_VAULT = "youradio-music-vault";

    static final String ALL_STATIONS_URL = "https://manager.uber.radio/api/public/style/slug/all-stations";
    static final String MUSIC_VAULT_URL = "https://manager.uber.radio/api/public/style/slug/music-vault";
    static final String LOGO_BASE_URL = "https://manager.uber.radio/static/uploads/station/";

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b((?:19|20)\\d{2})\\b");
    private static final Pattern DECADE_PATTERN = Pattern.compile("\\b((?:19|20)?[2-9]0s)\\b", Pattern.CASE_INSENSITIVE);

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "YouRadio / Exclusive Radio";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return "https://you.radio/stations";
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        List<CatalogStation> combined = new ArrayList<>();
        IOException firstError = null;

        try {
            String allBody = CatalogHttp.get(httpClient, ALL_STATIONS_URL, CatalogHttp.MAX_CATALOG_BYTES);
            combined.addAll(parseStylePayload(allBody, COLLECTION_EXCLUSIVE, "YouRadio / Exclusive Radio", false));
        } catch (IOException e) {
            firstError = e;
        }

        try {
            String vaultBody = CatalogHttp.get(httpClient, MUSIC_VAULT_URL, 2 * 1024 * 1024);
            combined.addAll(parseStylePayload(vaultBody, COLLECTION_MUSIC_VAULT, "YouRadio Music Vault", true));
        } catch (IOException e) {
            if (firstError == null) {
                firstError = e;
            }
        }

        if (combined.isEmpty() && firstError != null) {
            throw firstError;
        }
        return CatalogDeduplicator.deduplicateCatalog(combined).items;
    }

    @NotNull
    @Override
    public List<NetworkCollection> buildCollections(@NotNull List<CatalogStation> stations) {
        List<CatalogStation> exclusive = new ArrayList<>();
        List<CatalogStation> vault = new ArrayList<>();
        for (CatalogStation st : stations) {
            if (COLLECTION_MUSIC_VAULT.equals(st.collectionId)) {
                vault.add(st);
            } else {
                exclusive.add(st);
            }
        }
        Collections.sort(vault, new Comparator<CatalogStation>() {
            @Override
            public int compare(CatalogStation a, CatalogStation b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        Collections.sort(exclusive, new Comparator<CatalogStation>() {
            @Override
            public int compare(CatalogStation a, CatalogStation b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });

        List<NetworkCollection> collections = new ArrayList<>();
        if (!exclusive.isEmpty()) {
            collections.add(new NetworkCollection(
                    COLLECTION_EXCLUSIVE,
                    PROVIDER_ID,
                    "YouRadio / Exclusive Radio",
                    "Dedicated artist, genre & era stations",
                    "https://you.radio/style/all-stations",
                    exclusive.get(0).iconUrl,
                    "GB",
                    exclusive));
        }
        if (!vault.isEmpty()) {
            collections.add(new NetworkCollection(
                    COLLECTION_MUSIC_VAULT,
                    PROVIDER_ID,
                    "YouRadio Music Vault (1950–2026)",
                    "Individual year stations from 1950 to present",
                    "https://you.radio/style/music-vault",
                    vault.get(0).iconUrl,
                    "GB",
                    vault));
        }
        return collections;
    }

    /**
     * Parses a {@code /api/public/style/slug/{slug}} JSON payload into
     * {@link CatalogStation} entries. Plain Java for direct unit testing.
     */
    @NotNull
    public static List<CatalogStation> parseStylePayload(@Nullable String jsonBody,
                                                         @NotNull String collectionId,
                                                         @NotNull String collectionName,
                                                         boolean musicVault) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> result = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(jsonBody);
            JSONArray stations = root.optJSONArray("stations");
            if (stations == null) {
                return Collections.emptyList();
            }
            for (int i = 0; i < stations.length(); i++) {
                JSONObject item = stations.optJSONObject(i);
                if (item == null) continue;
                if (!item.optBoolean("live", true)) continue;

                String rawName = item.optString("name", "").trim();
                String slug = item.optString("slug", "").trim();
                String streamUrl = firstNonEmpty(
                        item.optString("stream_url", ""),
                        item.optString("stream_url_app", ""));
                if (rawName.isEmpty() || streamUrl.isEmpty()) continue;

                JSONObject brand = item.optJSONObject("brand");
                String brandName = brand != null ? brand.optString("name", "").trim() : "";

                String displayName;
                if (musicVault && rawName.matches("(?:19|20)\\d{2}")) {
                    displayName = "YouRadio Music Vault " + rawName;
                } else if (!brandName.isEmpty() && !rawName.toLowerCase(Locale.ROOT)
                        .contains(brandName.toLowerCase(Locale.ROOT))) {
                    displayName = brandName + " - " + rawName;
                } else {
                    displayName = rawName;
                }

                String logo = item.optString("logo", "").trim();
                String iconUrl = "";
                if (!logo.isEmpty()) {
                    iconUrl = logo.startsWith("http://") || logo.startsWith("https://")
                            ? logo
                            : LOGO_BASE_URL + logo;
                }

                String homepage = !slug.isEmpty()
                        ? "https://you.radio/station/" + slug
                        : "https://you.radio/stations";
                String desc = HtmlText.text(item.optString("description", ""));
                if (desc.length() > 240) {
                    desc = desc.substring(0, 240).trim();
                }

                String artist = inferArtist(slug, rawName, brandName, musicVault);
                String decade = inferDecade(rawName, slug);
                String tags = buildTags(musicVault, brandName, artist, decade, rawName);

                String idKey = !slug.isEmpty() ? slug : streamUrl;
                result.add(new CatalogStation(
                        CatalogStation.stableUuid(PROVIDER_ID, idKey),
                        PROVIDER_ID,
                        PROVIDER_ID,
                        "YouRadio",
                        collectionId,
                        collectionName,
                        displayName,
                        streamUrl,
                        homepage,
                        iconUrl,
                        artist,
                        decade,
                        tags,
                        "United Kingdom",
                        "GB",
                        "english",
                        "MP3",
                        128,
                        streamUrl.endsWith(".m3u8"),
                        desc
                ));
            }
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
        return result;
    }

    @NotNull
    private static String inferArtist(@NotNull String slug,
                                      @NotNull String rawName,
                                      @NotNull String brandName,
                                      boolean musicVault) {
        if (musicVault) {
            return "";
        }
        String lowerSlug = slug.toLowerCase(Locale.ROOT);
        if (lowerSlug.startsWith("exclusiveradio-") || lowerSlug.startsWith("exclusivehits-")) {
            String cleaned = rawName.replaceAll("(?i)\\s*-\\s*hits$", "")
                    .replaceAll("(?i)\\s+hits$", "")
                    .replaceAll("(?i)^exclusively\\s+", "")
                    .trim();
            if (!cleaned.isEmpty() && !isGenericGenreName(cleaned)) {
                return cleaned;
            }
        }
        return "";
    }

    private static boolean isGenericGenreName(@NotNull String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        List<String> generic = Arrays.asList(
                "blues", "calm", "chart", "classical", "country", "easy", "folk",
                "jazz", "motown", "rnb", "rock", "soft rock", "soul", "pop",
                "ambient", "chill", "christmas", "dance", "disco", "indie",
                "metal", "oldies", "punk", "reggae", "acoustic", "bollywood");
        return generic.contains(lower);
    }

    @NotNull
    private static String inferDecade(@NotNull String rawName, @NotNull String slug) {
        String combined = rawName + " " + slug;
        Matcher ym = YEAR_PATTERN.matcher(combined);
        if (ym.find()) {
            String year = ym.group(1);
            String dec = year.substring(0, 3) + "0s";
            return year + "," + dec;
        }
        Matcher dm = DECADE_PATTERN.matcher(combined);
        if (dm.find()) {
            return CatalogSearchQuery.normalizeDecade(dm.group(1));
        }
        return "";
    }

    @NotNull
    private static String buildTags(boolean musicVault,
                                    @NotNull String brandName,
                                    @NotNull String artist,
                                    @NotNull String decade,
                                    @NotNull String rawName) {
        Map<String, Boolean> tags = new LinkedHashMap<>();
        tags.put("youradio", Boolean.TRUE);
        if (musicVault) {
            tags.put("music vault", Boolean.TRUE);
            tags.put("tick tock radio", Boolean.TRUE);
            tags.put("oldies", Boolean.TRUE);
            tags.put("decades", Boolean.TRUE);
        } else {
            tags.put("exclusive radio", Boolean.TRUE);
        }
        if (!brandName.isEmpty()) {
            tags.put(brandName.toLowerCase(Locale.ROOT), Boolean.TRUE);
        }
        if (!artist.isEmpty()) {
            tags.put("artist", Boolean.TRUE);
            tags.put(artist.toLowerCase(Locale.ROOT), Boolean.TRUE);
        }
        if (!decade.isEmpty()) {
            for (String part : decade.split(",")) {
                String p = part.trim();
                if (!p.isEmpty()) tags.put(p, Boolean.TRUE);
            }
        }
        if (isGenericGenreName(rawName)) {
            tags.put(rawName.toLowerCase(Locale.ROOT), Boolean.TRUE);
        }
        StringBuilder sb = new StringBuilder();
        for (String tag : tags.keySet()) {
            if (sb.length() > 0) sb.append(",");
            sb.append(tag);
        }
        return sb.toString();
    }

    @NotNull
    private static String firstNonEmpty(@Nullable String a, @Nullable String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        return b == null ? "" : b.trim();
    }
}
