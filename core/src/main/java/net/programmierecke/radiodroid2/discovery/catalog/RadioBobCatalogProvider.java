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
 * Scalable catalog provider for RADIO BOB! official streams.
 *
 * <p>Reads the official public livestream directory at
 * {@code https://www.radiobob.de/radiobob/empfang/livestream}, extracting all
 * rock, metal, decade, regional, and dedicated artist channels (60+ streams,
 * preferring 192 kbps MP3 with 64 kbps AAC fallback).</p>
 */
public final class RadioBobCatalogProvider implements StationCatalogProvider {

    public static final String PROVIDER_ID = "radiobob";
    public static final String COLLECTION_ID = "radiobob-all";
    static final String LIVESTREAM_PAGE_URL = "https://www.radiobob.de/radiobob/empfang/livestream";
    static final String DEFAULT_ICON_URL = "https://www.radiobob.de/favicon.ico";

    private static final Pattern ACCORDION_ITEM = Pattern.compile(
            "<li[^>]*class=\"[^\"]*element-panels-accordion[^\"]*\"[^>]*>.*?"
                    + "<a[^>]*class=\"[^\"]*uk-accordion-title[^\"]*\"[^>]*>(.*?)</a>"
                    + "(.*?)</li>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern STREAM_HREF = Pattern.compile(
            "href=\"(https?://streams\\.radiobob\\.de/[^\"]+)\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DECADE_HINT = Pattern.compile(
            "\\b(60er|70er|80er|90er|2000er|2010er|60s|70s|80s|90s|2000s)\\b",
            Pattern.CASE_INSENSITIVE);

    @NotNull
    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return "RADIO BOB!";
    }

    @NotNull
    @Override
    public String getHomepageUrl() {
        return LIVESTREAM_PAGE_URL;
    }

    @NotNull
    @Override
    public List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException {
        String html = CatalogHttp.get(httpClient, LIVESTREAM_PAGE_URL, 2 * 1024 * 1024);
        return CatalogDeduplicator.deduplicateCatalog(parseLivestreamHtml(html)).items;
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
                "RADIO BOB!",
                "German rock, metal, decade & artist streams",
                LIVESTREAM_PAGE_URL,
                DEFAULT_ICON_URL,
                "DE",
                stations));
    }

    /**
     * Parses the official RADIO BOB! livestream HTML page.
     * Plain Java so it can be unit tested directly against captured HTML.
     */
    @NotNull
    public static List<CatalogStation> parseLivestreamHtml(@Nullable String html) {
        if (html == null || html.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> stations = new ArrayList<>();
        Matcher itemMatcher = ACCORDION_ITEM.matcher(html);
        while (itemMatcher.find()) {
            String rawTitle = HtmlText.text(itemMatcher.group(1)).trim();
            String content = itemMatcher.group(2);
            if (rawTitle.isEmpty() || content == null) continue;

            String mp3Url = "";
            String aacUrl = "";
            Matcher hrefMatcher = STREAM_HREF.matcher(content);
            while (hrefMatcher.find()) {
                String url = hrefMatcher.group(1).trim();
                if (url.startsWith("http://streams.radiobob.de/")) {
                    url = "https://" + url.substring(7);
                }
                if (url.contains("/mp3-192") && mp3Url.isEmpty()) {
                    mp3Url = url;
                } else if (url.contains("/aac-64") && aacUrl.isEmpty()) {
                    aacUrl = url;
                }
            }
            String chosenUrl = !mp3Url.isEmpty() ? mp3Url : aacUrl;
            if (chosenUrl.isEmpty()) continue;

            boolean isMp3 = chosenUrl.contains("/mp3-");
            String name = rawTitle.toLowerCase(Locale.ROOT).startsWith("radio bob")
                    ? rawTitle
                    : "RADIO BOB! " + rawTitle;
            String decade = inferDecade(rawTitle, chosenUrl);
            String artist = inferArtist(rawTitle);
            String tags = buildTags(rawTitle, artist, decade);

            stations.add(new CatalogStation(
                    CatalogStation.stableUuid(PROVIDER_ID, chosenUrl),
                    PROVIDER_ID,
                    PROVIDER_ID,
                    "RADIO BOB!",
                    COLLECTION_ID,
                    "RADIO BOB!",
                    name,
                    chosenUrl,
                    LIVESTREAM_PAGE_URL,
                    DEFAULT_ICON_URL,
                    artist,
                    decade,
                    tags,
                    "Germany",
                    "DE",
                    "german",
                    isMp3 ? "MP3" : "AAC",
                    isMp3 ? 192 : 64,
                    false,
                    "Official RADIO BOB! stream: " + rawTitle
            ));
        }
        return stations;
    }

    @NotNull
    private static String inferDecade(@NotNull String title, @NotNull String url) {
        Matcher m = DECADE_HINT.matcher(title + " " + url);
        if (m.find()) {
            return CatalogSearchQuery.normalizeDecade(m.group(1));
        }
        return "";
    }

    @NotNull
    private static String inferArtist(@NotNull String title) {
        String lower = title.toLowerCase(Locale.ROOT);
        if (lower.contains("ac/dc") || lower.contains("queen") || lower.contains("metallica")
                || lower.contains("iron maiden") || lower.contains("ozzy")
                || lower.contains("rammstein") || lower.contains("bruce springsteen")
                || lower.contains("bob marley") || lower.contains("linkin park")
                || lower.contains("pink floyd") || lower.contains("nirvana")
                || lower.contains("foo fighters") || lower.contains("rolling stones")
                || lower.contains("die toten hosen") || lower.contains("böhse onkelz")
                || lower.contains("guns n") || lower.contains("kiss")) {
            return title.replaceAll("(?i)^bob!?'?s\\s+", "").trim();
        }
        return "";
    }

    @NotNull
    private static String buildTags(@NotNull String rawTitle,
                                    @NotNull String artist,
                                    @NotNull String decade) {
        Map<String, Boolean> tags = new LinkedHashMap<>();
        tags.put("radio bob", Boolean.TRUE);
        tags.put("rock", Boolean.TRUE);
        String lower = rawTitle.toLowerCase(Locale.ROOT);
        if (lower.contains("metal") || lower.contains("harte")) tags.put("metal", Boolean.TRUE);
        if (lower.contains("punk")) tags.put("punk", Boolean.TRUE);
        if (lower.contains("blues")) tags.put("blues", Boolean.TRUE);
        if (lower.contains("grunge")) tags.put("grunge", Boolean.TRUE);
        if (lower.contains("alternative")) tags.put("alternative", Boolean.TRUE);
        if (lower.contains("classic")) tags.put("classic rock", Boolean.TRUE);
        if (lower.contains("southern")) tags.put("southern rock", Boolean.TRUE);
        if (lower.contains("britpop")) tags.put("britpop", Boolean.TRUE);
        if (lower.contains("chill")) tags.put("chillout", Boolean.TRUE);
        if (!decade.isEmpty()) tags.put(decade, Boolean.TRUE);
        if (!artist.isEmpty()) {
            tags.put("artist", Boolean.TRUE);
            tags.put(artist.toLowerCase(Locale.ROOT), Boolean.TRUE);
        }
        StringBuilder sb = new StringBuilder();
        for (String t : tags.keySet()) {
            if (sb.length() > 0) sb.append(",");
            sb.append(t);
        }
        return sb.toString();
    }
}
