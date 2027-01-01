package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.utils.HtmlText;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;

/**
 * Scalable catalog provider for Miled Music ({@code https://miledmusic.com/}).
 *
 * <p>Extracts official decade, genre, and artist streams published directly on
 * the Miled Music website, including their cover art and Icecast/Shoutcast
 * stream URLs.</p>
 */
public final class MiledMusicCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "miledmusic";
    public static final String COLLECTION_ID = "miledmusic-all";
    static final String HOMEPAGE_URL = "https://miledmusic.com/";

    private static final Pattern ALBUM_BLOCK = Pattern.compile(
            "<div[^>]*class=\"[^\"]*gdlr-album-item[^\"]*\"[^>]*>(.*?)</div>\\s*</div>\\s*</div>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DATA_MP3_ITEM = Pattern.compile(
            "<li[^>]*data-mp3=\"(https?://[^\"]+)\"[^>]*>(.*?)</li>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern IMG_SRC = Pattern.compile(
            "<img[^>]*src=\"(https?://[^\"]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LINK_HREF = Pattern.compile(
            "<a[^>]*href=\"(https?://miledmusic\\.com/album/[^\"]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DECADE_HINT = Pattern.compile(
            "\\b((?:19|20)?[2-9]0['\u2019]?s)\\b",
            Pattern.CASE_INSENSITIVE);

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "Miled Music";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return HOMEPAGE_URL;
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        String html = CatalogHttp.get(httpClient, HOMEPAGE_URL, 2 * 1024 * 1024);
        return CatalogDeduplicator.deduplicateCatalog(parseHomepageHtml(html)).items;
    }

    @NotNull
    @Override
    public List<NetworkCollection> buildCollections(@NotNull List<CatalogStation> stations) {
        if (stations.isEmpty()) {
            return Collections.emptyList();
        }
        String icon = stations.get(0).iconUrl;
        return Collections.singletonList(new NetworkCollection(
                COLLECTION_ID,
                PROVIDER_ID,
                "Miled Music",
                "Mexican multi-genre, decade & Latin radio network",
                HOMEPAGE_URL,
                icon,
                "MX",
                stations));
    }

    /**
     * Parses Miled Music HTML station cards and {@code data-mp3} player entries.
     * Plain Java for direct unit testing.
     */
    @NotNull
    public static List<CatalogStation> parseHomepageHtml(@Nullable String html) {
        if (html == null || html.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> stations = new ArrayList<>();
        // First map each album card's artwork and page link to its embedded stream URL.
        Map<String, String> streamToIcon = new LinkedHashMap<>();
        Map<String, String> streamToPage = new LinkedHashMap<>();

        Matcher blockMatcher = ALBUM_BLOCK.matcher(html);
        while (blockMatcher.find()) {
            String block = blockMatcher.group(1);
            if (block == null) continue;
            Matcher mp3 = DATA_MP3_ITEM.matcher(block);
            if (!mp3.find()) continue;
            String url = mp3.group(1).trim();
            Matcher img = IMG_SRC.matcher(block);
            if (img.find()) {
                streamToIcon.put(url, img.group(1).trim());
            }
            Matcher link = LINK_HREF.matcher(block);
            if (link.find()) {
                streamToPage.put(url, link.group(1).trim());
            }
        }

        Matcher itemMatcher = DATA_MP3_ITEM.matcher(html);
        while (itemMatcher.find()) {
            String streamUrl = itemMatcher.group(1).trim();
            String rawLabel = HtmlText.text(itemMatcher.group(2))
                    .replace("//", "")
                    .trim();
            if (streamUrl.isEmpty() || rawLabel.isEmpty()) continue;

            String name = rawLabel.toLowerCase(Locale.ROOT).startsWith("miled")
                    ? rawLabel
                    : "Miled Music " + rawLabel;
            String iconUrl = streamToIcon.containsKey(streamUrl) ? streamToIcon.get(streamUrl) : "";
            String pageUrl = streamToPage.containsKey(streamUrl) ? streamToPage.get(streamUrl) : HOMEPAGE_URL;
            String decade = inferDecade(name);
            String tags = buildTags(name, decade);

            stations.add(new CatalogStation(
                    CatalogStation.stableUuid(PROVIDER_ID, streamUrl),
                    PROVIDER_ID,
                    PROVIDER_ID,
                    "Miled Music",
                    COLLECTION_ID,
                    "Miled Music",
                    name,
                    streamUrl,
                    pageUrl,
                    iconUrl,
                    "",
                    decade,
                    tags,
                    "Mexico",
                    "MX",
                    "spanish",
                    "MP3",
                    128,
                    false,
                    "Official Miled Music station"
            ));
        }
        return stations;
    }

    @NotNull
    private static String inferDecade(@NotNull String name) {
        Matcher m = DECADE_HINT.matcher(name);
        if (m.find()) {
            String token = m.group(1).replace("'", "").replace("\u2019", "");
            return CatalogSearchQuery.normalizeDecade(token);
        }
        return "";
    }

    @NotNull
    private static String buildTags(@NotNull String name, @NotNull String decade) {
        Map<String, Boolean> tags = new LinkedHashMap<>();
        tags.put("miled music", Boolean.TRUE);
        tags.put("mexico", Boolean.TRUE);
        String stripped = name.replaceAll("(?i)^miled\\s+music\\s*", "").trim().toLowerCase(Locale.ROOT);
        if (!stripped.isEmpty()) {
            tags.put(stripped, Boolean.TRUE);
        }
        if (!decade.isEmpty()) {
            tags.put(decade, Boolean.TRUE);
        }
        StringBuilder sb = new StringBuilder();
        for (String t : tags.keySet()) {
            if (sb.length() > 0) sb.append(",");
            sb.append(t);
        }
        return sb.toString();
    }
}
