package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * A browsable radio network collection (for example "YouRadio / Exclusive Radio",
 * "YouRadio Music Vault (1950-2026)", "RADIO BOB!", "Miled Music", "SomaFM",
 * "Radio Paradise", "NTS Radio", or "laut.fm").
 */
public final class NetworkCollection {

    @NotNull public final String id;
    @NotNull public final String providerId;
    @NotNull public final String name;
    @NotNull public final String subtitle;
    @NotNull public final String homepageUrl;
    @NotNull public final String iconUrl;
    @NotNull public final String countryCode;
    @NotNull public final List<CatalogStation> stations;

    public NetworkCollection(@NotNull String id,
                             @NotNull String providerId,
                             @NotNull String name,
                             @NotNull String subtitle,
                             @NotNull String homepageUrl,
                             @NotNull String iconUrl,
                             @NotNull String countryCode,
                             @Nullable List<CatalogStation> stations) {
        this.id = id;
        this.providerId = providerId;
        this.name = name;
        this.subtitle = subtitle;
        this.homepageUrl = homepageUrl;
        this.iconUrl = iconUrl;
        this.countryCode = countryCode;
        this.stations = stations == null
                ? Collections.<CatalogStation>emptyList()
                : Collections.unmodifiableList(stations);
    }

    public int size() {
        return stations.size();
    }
}
