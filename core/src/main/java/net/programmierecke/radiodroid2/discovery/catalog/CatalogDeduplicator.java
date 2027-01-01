package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Intelligent deduplication across Radio Browser and all additional catalog providers.
 */
public final class CatalogDeduplicator {

    public static final class DedupeResult<T> {
        @NotNull public final List<T> items;
        public final int totalInput;
        public final int duplicatesRemoved;

        public DedupeResult(@NotNull List<T> items, int totalInput, int duplicatesRemoved) {
            this.items = items;
            this.totalInput = totalInput;
            this.duplicatesRemoved = duplicatesRemoved;
        }
    }

    private CatalogDeduplicator() {
    }

    @NotNull
    public static DedupeResult<CatalogStation> deduplicateCatalog(@NotNull List<CatalogStation> input) {
        Map<String, CatalogStation> byUrl = new LinkedHashMap<>();
        Map<String, String> nameKeyToUrlKey = new LinkedHashMap<>();
        int duplicates = 0;

        for (CatalogStation station : input) {
            if (station == null || station.streamUrl.isEmpty() || station.name.isEmpty()) {
                continue;
            }
            String urlKey = canonicalStreamUrl(station.streamUrl);
            String nameKey = station.networkId.toLowerCase(Locale.ROOT) + "|" + normalizeName(station.name);

            String existingKey = null;
            if (byUrl.containsKey(urlKey)) {
                existingKey = urlKey;
            } else if (!nameKey.endsWith("|") && nameKeyToUrlKey.containsKey(nameKey)) {
                existingKey = nameKeyToUrlKey.get(nameKey);
            }

            if (existingKey != null) {
                duplicates++;
                CatalogStation existing = byUrl.get(existingKey);
                if (existing != null && station.metadataScore() > existing.metadataScore()) {
                    byUrl.put(existingKey, station);
                }
            } else {
                byUrl.put(urlKey, station);
                if (!nameKey.endsWith("|")) {
                    nameKeyToUrlKey.put(nameKey, urlKey);
                }
            }
        }
        return new DedupeResult<>(new ArrayList<>(byUrl.values()), input.size(), duplicates);
    }

    @NotNull
    public static String canonicalStreamUrl(@Nullable String rawUrl) {
        if (rawUrl == null) return "";
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty()) return "";
        try {
            URI uri = URI.create(trimmed);
            String host = uri.getHost();
            if (host == null) return trimmed.toLowerCase(Locale.ROOT);
            host = host.toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            String portPart = (port <= 0 || port == 80 || port == 443) ? "" : ":" + port;
            String path = uri.getPath();
            if (path == null) path = "";
            while (path.endsWith("/") && path.length() > 1) {
                path = path.substring(0, path.length() - 1);
            }
            return host + portPart + path.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.startsWith("https://")) lower = lower.substring(8);
            else if (lower.startsWith("http://")) lower = lower.substring(7);
            while (lower.endsWith("/") && lower.length() > 1) {
                lower = lower.substring(0, lower.length() - 1);
            }
            return lower;
        }
    }

    @NotNull
    public static String normalizeName(@Nullable String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replace('\u2019', '\'')
                .replace("&", " and ")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }
}
