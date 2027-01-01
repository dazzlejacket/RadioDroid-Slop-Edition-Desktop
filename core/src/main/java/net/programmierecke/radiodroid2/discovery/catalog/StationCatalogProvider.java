package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

/**
 * Contract for a pluggable, legitimate station discovery catalog provider.
 *
 * <p>Each provider fetches its own official catalog directly from the network
 * (no intermediate proxy server required), exposes browsable
 * {@link NetworkCollection}s, and optionally supports live remote search
 * (e.g., laut.fm) in addition to local cached catalog search.</p>
 */
public interface StationCatalogProvider {

    /** Stable lowercase identifier, e.g. {@code "youradio"}, {@code "radiobob"}. */
    @NotNull
    String getId();

    /** Human-readable provider name shown in UI and diagnostics. */
    @NotNull
    String getDisplayName();

    /** Official catalog homepage or API documentation URL. */
    @NotNull
    String getHomepageUrl();

    /**
     * Fetches the full catalog of stations from this provider.
     * Implementations must use bounded timeouts and never throw unchecked
     * exceptions on malformed remote data.
     */
    @NotNull
    List<CatalogStation> fetchCatalog(@NotNull OkHttpClient httpClient) throws IOException;

    /**
     * Groups the provider's stations into one or more browsable
     * {@link NetworkCollection}s.
     */
    @NotNull
    List<NetworkCollection> buildCollections(@NotNull List<CatalogStation> stations);

    /**
     * Optional live search for very large directories (such as laut.fm) where
     * only a curated subset is cached locally. Default returns empty list.
     */
    @NotNull
    default List<CatalogStation> searchRemote(@NotNull OkHttpClient httpClient,
                                              @NotNull CatalogSearchQuery query) throws IOException {
        return Collections.emptyList();
    }
}
