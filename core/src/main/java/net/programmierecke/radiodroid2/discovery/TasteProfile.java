package net.programmierecke.radiodroid2.discovery;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * On-device listener taste profile derived strictly from local signals:
 * starred favorites, recent station history, and archive listening hints.
 *
 * <p>No account, cloud service, or external tracking is used.</p>
 */
public final class TasteProfile {

    public static final class WeightedTerm {
        public final String term;
        public final double weight;

        public WeightedTerm(String term, double weight) {
            this.term = term;
            this.weight = weight;
        }
    }

    private static final Set<String> STOP_TAGS = new HashSet<>(Arrays.asList(
            "music", "radio", "fm", "am", "stream", "streaming", "online",
            "internet", "internet radio", "webradio", "web radio", "web",
            "mp3", "aac", "aac+", "flac", "ogg", "hls", "opus", "hd",
            "128k", "64k", "192k", "256k", "320k", "stereo", "audio",
            "broadcast", "station", "misc", "various", "other", "all",
            "english", "usa", "us", "uk", "local", "local radio", "live"
    ));

    static final Set<String> NEWS_TALK_TAGS = new HashSet<>(Arrays.asList(
            "news", "talk", "politics", "political", "conservative",
            "news talk", "talk radio", "public affairs", "current affairs",
            "business news", "financial news", "breaking news"
    ));

    private static final double WEIGHT_FAVORITE = 3.0;
    private static final double WEIGHT_HISTORY_MAX = 2.0;
    private static final double WEIGHT_HISTORY_MIN = 0.5;
    private static final double WEIGHT_ARCHIVE_HINT = 1.5;

    private final Map<String, Double> tagWeights;
    private final Map<String, Double> languageWeights;
    private final Map<String, Double> countryWeights;
    private final Map<String, String> favoriteExampleByTag;
    private final Set<String> favoriteIds;
    private final Set<String> dismissedIds;
    private final Set<String> mutedTags;
    private final boolean likesNewsOrTalk;

    private TasteProfile(
            Map<String, Double> tagWeights,
            Map<String, Double> languageWeights,
            Map<String, Double> countryWeights,
            Map<String, String> favoriteExampleByTag,
            Set<String> favoriteIds,
            Set<String> dismissedIds,
            Set<String> mutedTags,
            boolean likesNewsOrTalk) {
        this.tagWeights = tagWeights;
        this.languageWeights = languageWeights;
        this.countryWeights = countryWeights;
        this.favoriteExampleByTag = favoriteExampleByTag;
        this.favoriteIds = favoriteIds;
        this.dismissedIds = dismissedIds;
        this.mutedTags = mutedTags;
        this.likesNewsOrTalk = likesNewsOrTalk;
    }

    public static TasteProfile build(
            List<DiscoveryStation> favorites,
            List<DiscoveryStation> history,
            List<String> archiveHintTags,
            Set<String> dismissedIds,
            Set<String> mutedTags) {

        Map<String, Double> tags = new HashMap<>();
        Map<String, Double> languages = new HashMap<>();
        Map<String, Double> countries = new HashMap<>();
        Map<String, String> favByTag = new LinkedHashMap<>();
        Set<String> favIds = new HashSet<>();

        Set<String> normalizedDismissed = new HashSet<>();
        if (dismissedIds != null) {
            for (String id : dismissedIds) {
                if (id != null && !id.trim().isEmpty()) {
                    normalizedDismissed.add(id.trim());
                }
            }
        }

        Set<String> normalizedMuted = new HashSet<>();
        if (mutedTags != null) {
            for (String t : mutedTags) {
                String clean = normalizeTag(t);
                if (!clean.isEmpty()) {
                    normalizedMuted.add(clean);
                }
            }
        }

        if (favorites != null) {
            for (DiscoveryStation station : favorites) {
                if (station == null) {
                    continue;
                }
                if (!station.id.isEmpty()) {
                    favIds.add(station.id);
                }
                absorbStation(station, WEIGHT_FAVORITE, true, tags, languages, countries, favByTag, normalizedMuted);
            }
        }

        if (history != null && !history.isEmpty()) {
            int n = history.size();
            for (int i = 0; i < n; i++) {
                DiscoveryStation station = history.get(i);
                if (station == null) {
                    continue;
                }
                double fraction = n <= 1 ? 1.0 : 1.0 - ((double) i / (double) (n - 1));
                double weight = WEIGHT_HISTORY_MIN + fraction * (WEIGHT_HISTORY_MAX - WEIGHT_HISTORY_MIN);
                absorbStation(station, weight, false, tags, languages, countries, favByTag, normalizedMuted);
            }
        }

        if (archiveHintTags != null) {
            for (String raw : archiveHintTags) {
                for (String tag : extractTags(raw)) {
                    if (!normalizedMuted.contains(tag)) {
                        addWeight(tags, tag, WEIGHT_ARCHIVE_HINT);
                    }
                }
            }
        }

        boolean likesNews = false;
        for (String nt : NEWS_TALK_TAGS) {
            Double w = tags.get(nt);
            if (w != null && w > 0.0) {
                likesNews = true;
                break;
            }
        }

        return new TasteProfile(
                tags,
                languages,
                countries,
                favByTag,
                favIds,
                normalizedDismissed,
                normalizedMuted,
                likesNews
        );
    }

    public static List<String> inferArchiveHintTags(List<String> archiveProvidersOrTitles) {
        List<String> hints = new ArrayList<>();
        if (archiveProvidersOrTitles == null) {
            return hints;
        }
        for (String item : archiveProvidersOrTitles) {
            if (item == null) {
                continue;
            }
            String lower = item.toLowerCase(Locale.ROOT);
            if (lower.contains("wfmu")) {
                hints.add("freeform");
                hints.add("indie");
                hints.add("eclectic");
            } else if (lower.contains("kexp")) {
                hints.add("indie");
                hints.add("alternative");
            } else if (lower.contains("wwoz")) {
                hints.add("jazz");
                hints.add("blues");
                hints.add("soul");
            } else if (lower.contains("etree") || lower.contains("internet archive") || lower.contains("live music")) {
                hints.add("jam");
                hints.add("classic rock");
            }
        }
        return hints;
    }

    private static void absorbStation(
            DiscoveryStation station,
            double weight,
            boolean isFavorite,
            Map<String, Double> tags,
            Map<String, Double> languages,
            Map<String, Double> countries,
            Map<String, String> favByTag,
            Set<String> mutedTags) {
        List<String> stationTags = extractTags(station.tags);
        double perTagScale = stationTags.size() > 6 ? (6.0 / (double) stationTags.size()) : 1.0;
        double effectiveTagWeight = weight * perTagScale;
        for (String tag : stationTags) {
            if (mutedTags.contains(tag)) {
                continue;
            }
            addWeight(tags, tag, effectiveTagWeight);
            if (isFavorite && !station.name.isEmpty() && !favByTag.containsKey(tag)) {
                favByTag.put(tag, station.name);
            }
        }
        for (String lang : splitCommaTerms(station.language)) {
            if (lang.length() >= 2) {
                addWeight(languages, lang, weight);
            }
        }
        if (station.countryCode.length() == 2) {
            addWeight(countries, station.countryCode, weight);
        }
    }

    private static void addWeight(Map<String, Double> map, String key, double delta) {
        Double existing = map.get(key);
        map.put(key, (existing == null ? 0.0 : existing) + delta);
    }

    public static List<String> extractTags(String rawTags) {
        if (rawTags == null || rawTags.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = rawTags.split("[,;|]");
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String part : parts) {
            String clean = normalizeTag(part);
            if (clean.isEmpty() || STOP_TAGS.contains(clean)) {
                continue;
            }
            if (seen.add(clean)) {
                out.add(clean);
            }
        }
        return out;
    }

    private static List<String> splitCommaTerms(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = raw.split("[,;|]");
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String part : parts) {
            String clean = part.trim().toLowerCase(Locale.ROOT);
            if (!clean.isEmpty() && seen.add(clean)) {
                out.add(clean);
            }
        }
        return out;
    }

    public static String normalizeTag(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        if (trimmed.length() < 2 || trimmed.length() > 32) {
            return "";
        }
        StringBuilder sb = new StringBuilder(trimmed.length());
        boolean prevSpace = false;
        boolean hasLetter = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (Character.isWhitespace(c)) {
                if (!prevSpace) {
                    sb.append(' ');
                    prevSpace = true;
                }
            } else {
                if (Character.isLetter(c)) {
                    hasLetter = true;
                }
                sb.append(c);
                prevSpace = false;
            }
        }
        if (!hasLetter) {
            return "";
        }
        return sb.toString();
    }

    public boolean isColdStart() {
        return tagWeights.isEmpty();
    }

    public double tagWeight(String tag) {
        Double w = tagWeights.get(tag);
        return w == null ? 0.0 : w;
    }

    public double maxTagWeight() {
        double max = 0.0;
        for (Double w : tagWeights.values()) {
            if (w != null && w > max) {
                max = w;
            }
        }
        return max;
    }

    public boolean matchesPreferredLanguage(String rawLanguage) {
        if (languageWeights.isEmpty() || rawLanguage == null || rawLanguage.trim().isEmpty()) {
            return false;
        }
        for (String lang : splitCommaTerms(rawLanguage)) {
            if (languageWeights.containsKey(lang)) {
                return true;
            }
        }
        return false;
    }

    public boolean isFavorite(String stationId) {
        return favoriteIds.contains(stationId);
    }

    public boolean isDismissed(String stationId) {
        return dismissedIds.contains(stationId);
    }

    public boolean isMutedTag(String tag) {
        return mutedTags.contains(tag);
    }

    public boolean likesNewsOrTalk() {
        return likesNewsOrTalk;
    }

    public String favoriteExampleForTag(String tag) {
        return favoriteExampleByTag.get(tag);
    }

    public List<WeightedTerm> topTags(int limit) {
        return topEntries(tagWeights, limit);
    }

    public List<WeightedTerm> topLanguages(int limit) {
        return topEntries(languageWeights, limit);
    }

    public List<WeightedTerm> topCountries(int limit) {
        return topEntries(countryWeights, limit);
    }

    private static List<WeightedTerm> topEntries(Map<String, Double> map, int limit) {
        if (map.isEmpty() || limit <= 0) {
            return Collections.emptyList();
        }
        List<WeightedTerm> list = new ArrayList<>(map.size());
        for (Map.Entry<String, Double> e : map.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0.0) {
                list.add(new WeightedTerm(e.getKey(), e.getValue()));
            }
        }
        Collections.sort(list, new Comparator<WeightedTerm>() {
            @Override
            public int compare(WeightedTerm a, WeightedTerm b) {
                int cmp = Double.compare(b.weight, a.weight);
                if (cmp != 0) {
                    return cmp;
                }
                return a.term.compareTo(b.term);
            }
        });
        if (list.size() > limit) {
            return new ArrayList<>(list.subList(0, limit));
        }
        return list;
    }
}
