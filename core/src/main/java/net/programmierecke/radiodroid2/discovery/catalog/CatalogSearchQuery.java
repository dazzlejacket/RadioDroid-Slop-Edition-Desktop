package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Structured multi-facet search query across all station discovery catalogs.
 * Supports free-text search plus optional artist, network, genre, decade, and
 * country filters.
 */
public final class CatalogSearchQuery {

    @NotNull public final String text;
    @NotNull public final String artist;
    @NotNull public final String network;
    @NotNull public final String genre;
    @NotNull public final String decade;
    @NotNull public final String country;
    public final int limit;

    public CatalogSearchQuery(@Nullable String text,
                              @Nullable String artist,
                              @Nullable String network,
                              @Nullable String genre,
                              @Nullable String decade,
                              @Nullable String country,
                              int limit) {
        this.text = clean(text);
        this.artist = clean(artist);
        this.network = clean(network);
        this.genre = clean(genre);
        this.decade = normalizeDecade(decade);
        this.country = clean(country);
        this.limit = limit > 0 ? limit : 100;
    }

    @NotNull
    public static CatalogSearchQuery freeText(@Nullable String query, int limit) {
        return new CatalogSearchQuery(query, "", "", "", "", "", limit);
    }

    @NotNull
    public static CatalogSearchQuery byGenre(@Nullable String genre, int limit) {
        return new CatalogSearchQuery("", "", "", genre, "", "", limit);
    }

    @NotNull
    public static CatalogSearchQuery byCountry(@Nullable String country, int limit) {
        return new CatalogSearchQuery("", "", "", "", "", country, limit);
    }

    public boolean isEmpty() {
        return text.isEmpty() && artist.isEmpty() && network.isEmpty()
                && genre.isEmpty() && decade.isEmpty() && country.isEmpty();
    }

    /**
     * Normalizes decade inputs such as "80s", "1980s", "1985", or "80er" into a
     * canonical matching token ("1980s" or exact year "1985").
     */
    @NotNull
    public static String normalizeDecade(@Nullable String raw) {
        String s = clean(raw).toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            return "";
        }
        if (s.matches("(?:19|20)\\d{2}")) {
            return s;
        }
        if (s.matches("(?:19|20)\\d0s")) {
            return s;
        }
        if (s.matches("[2-9]0s")) {
            return "19" + s;
        }
        if (s.matches("00s|10s|20s")) {
            return "20" + s;
        }
        if (s.matches("[5-9]0er")) {
            return "19" + s.substring(0, 2) + "s";
        }
        if (s.matches("(?:19|20)\\d0er")) {
            return s.substring(0, 4) + "s";
        }
        return s;
    }

    /**
     * Returns whether a catalog station matches all active facets of this query,
     * and returns a relevance score (&gt; 0 means match, 0 means no match).
     */
    public int matchScore(@NotNull CatalogStation station) {
        if (isEmpty()) {
            return 1;
        }
        String nameLower = station.name.toLowerCase(Locale.ROOT);
        String artistLower = station.artist.toLowerCase(Locale.ROOT);
        String networkLower = (station.networkName + " " + station.collectionName).toLowerCase(Locale.ROOT);
        String tagsLower = station.tags.toLowerCase(Locale.ROOT);
        String decadeLower = station.decade.toLowerCase(Locale.ROOT);
        String countryLower = (station.country + " " + station.countryCode).toLowerCase(Locale.ROOT);
        String descLower = station.description.toLowerCase(Locale.ROOT);

        if (!artist.isEmpty()) {
            String a = artist.toLowerCase(Locale.ROOT);
            if (!artistLower.contains(a) && !nameLower.contains(a) && !tagsLower.contains(a)) {
                return 0;
            }
        }
        if (!network.isEmpty()) {
            String n = network.toLowerCase(Locale.ROOT);
            if (!networkLower.contains(n) && !station.providerId.toLowerCase(Locale.ROOT).contains(n)) {
                return 0;
            }
        }
        if (!genre.isEmpty()) {
            String g = genre.toLowerCase(Locale.ROOT);
            if (!tagsLower.contains(g) && !nameLower.contains(g) && !descLower.contains(g)) {
                return 0;
            }
        }
        if (!decade.isEmpty()) {
            if (!matchesDecade(station, decade)) {
                return 0;
            }
        }
        if (!country.isEmpty()) {
            String c = country.toLowerCase(Locale.ROOT);
            if (c.length() == 2) {
                if (!station.countryCode.equalsIgnoreCase(c)) {
                    return 0;
                }
            } else if (!countryLower.contains(c)) {
                return 0;
            }
        }

        int score = 10;
        if (!text.isEmpty()) {
            String q = text.toLowerCase(Locale.ROOT);
            String qDecade = normalizeDecade(q);
            boolean directDecadeHit = !qDecade.isEmpty() && !qDecade.equals(q) && matchesDecade(station, qDecade);

            if (nameLower.equals(q) || artistLower.equals(q)) {
                score += 100;
            } else if (nameLower.startsWith(q) || artistLower.startsWith(q)) {
                score += 75;
            } else if (nameLower.contains(q) || artistLower.contains(q)) {
                score += 55;
            } else if (networkLower.contains(q)) {
                score += 45;
            } else if (tagsLower.contains(q) || decadeLower.contains(q) || directDecadeHit) {
                score += 35;
            } else if (countryLower.contains(q) || descLower.contains(q)) {
                score += 20;
            } else {
                // Multi-word AND match across all searchable fields.
                String[] tokens = q.split("\\s+");
                if (tokens.length <= 1) {
                    return 0;
                }
                String combined = nameLower + " " + artistLower + " " + networkLower + " "
                        + tagsLower + " " + decadeLower + " " + countryLower;
                for (String token : tokens) {
                    if (token.isEmpty()) continue;
                    if (!combined.contains(token)) {
                        return 0;
                    }
                }
                score += 30;
            }
        }
        return score;
    }

    private static boolean matchesDecade(@NotNull CatalogStation station, @NotNull String normalizedDecade) {
        String combined = (station.decade + " " + station.name + " " + station.tags).toLowerCase(Locale.ROOT);
        if (combined.contains(normalizedDecade)) {
            return true;
        }
        // "1980s" matches "80s", "80's", "80er", and years 1980..1989.
        if (normalizedDecade.matches("(?:19|20)\\d0s")) {
            String prefix3 = normalizedDecade.substring(0, 3); // e.g. "198"
            String shortDecade = normalizedDecade.substring(2, 4); // e.g. "80"
            if (combined.contains(shortDecade + "s")
                    || combined.contains(shortDecade + "'s")
                    || combined.contains(shortDecade + "\u2019s")
                    || combined.contains(shortDecade + "er")) {
                return true;
            }
            for (int y = 0; y <= 9; y++) {
                if (combined.contains(prefix3 + y)) {
                    return true;
                }
            }
        }
        return false;
    }

    @NotNull
    private static String clean(@Nullable String s) {
        return s == null ? "" : s.trim();
    }
}
