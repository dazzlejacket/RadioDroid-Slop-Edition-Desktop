package net.programmierecke.radiodroid2.discovery;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ranks candidate Radio Browser stations against a listener's local {@link TasteProfile}.
 */
public final class DiscoveryRecommender {

    public static final List<String> COLD_START_TAGS = Collections.unmodifiableList(Arrays.asList(
            "indie", "jazz", "electronic", "classical", "ambient"
    ));

    private static final int MAX_PER_NETWORK = 2;

    public static final class Recommendation {
        public final DiscoveryStation station;
        public final double score;
        public final String reason;
        public final List<String> matchedTags;

        public Recommendation(
                DiscoveryStation station,
                double score,
                String reason,
                List<String> matchedTags) {
            this.station = station;
            this.score = score;
            this.reason = reason;
            this.matchedTags = matchedTags;
        }
    }

    private DiscoveryRecommender() {
    }

    public static List<String> queryTagsFor(TasteProfile profile, int maxTags) {
        if (maxTags <= 0) {
            return Collections.emptyList();
        }
        if (profile.isColdStart()) {
            return COLD_START_TAGS.subList(0, Math.min(maxTags, COLD_START_TAGS.size()));
        }
        List<TasteProfile.WeightedTerm> top = profile.topTags(maxTags);
        List<String> out = new ArrayList<>(top.size());
        for (TasteProfile.WeightedTerm term : top) {
            out.add(term.term);
        }
        return out;
    }

    public static List<Recommendation> rank(
            TasteProfile profile,
            List<DiscoveryStation> candidates,
            int maxResults) {
        if (candidates == null || candidates.isEmpty() || maxResults <= 0) {
            return Collections.emptyList();
        }

        double maxTagWeight = Math.max(1.0, profile.maxTagWeight());
        List<Recommendation> scored = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        Set<String> seenNames = new HashSet<>();

        for (DiscoveryStation station : candidates) {
            if (station == null || !station.working) {
                continue;
            }
            if (station.id.isEmpty() || station.name.isEmpty()) {
                continue;
            }
            if (profile.isFavorite(station.id) || profile.isDismissed(station.id)) {
                continue;
            }
            if (!seenIds.add(station.id)) {
                continue;
            }
            String normName = normalizeStationName(station.name);
            if (!normName.isEmpty() && !seenNames.add(normName)) {
                continue;
            }

            List<String> stationTags = TasteProfile.extractTags(station.tags);
            if (hasMutedTag(profile, stationTags)) {
                continue;
            }

            List<String> matchedTags = new ArrayList<>();
            double tagAffinity = 0.0;
            for (String tag : stationTags) {
                double w = profile.tagWeight(tag);
                if (w > 0.0) {
                    matchedTags.add(tag);
                    tagAffinity += w / maxTagWeight;
                }
            }

            Collections.sort(matchedTags, new Comparator<String>() {
                @Override
                public int compare(String a, String b) {
                    int cmp = Double.compare(profile.tagWeight(b), profile.tagWeight(a));
                    return cmp != 0 ? cmp : a.compareTo(b);
                }
            });

            if (stationTags.size() > 5) {
                tagAffinity = tagAffinity / (1.0 + 0.12 * (stationTags.size() - 5));
            }

            double score = tagAffinity * 3.0;

            if (profile.matchesPreferredLanguage(station.language)) {
                score += 0.8;
            }

            if (station.bitrate >= 128) {
                score += 0.35;
            } else if (station.bitrate >= 64) {
                score += 0.15;
            } else if (station.bitrate > 0 && station.bitrate < 48) {
                score -= 0.5;
            }

            if (station.votes > 0) {
                score += 0.30 * Math.log10(station.votes + 1.0);
            }
            if (station.clickTrend > 0) {
                score += 0.20;
            }

            if (!profile.likesNewsOrTalk() && isNewsOrTalkStation(stationTags)) {
                score -= 3.5;
            }

            if (!profile.isColdStart() && matchedTags.isEmpty() && score < 0.5) {
                continue;
            }

            String reason = buildReason(profile, matchedTags, stationTags);
            scored.add(new Recommendation(station, score, reason, matchedTags));
        }

        Collections.sort(scored, new Comparator<Recommendation>() {
            @Override
            public int compare(Recommendation a, Recommendation b) {
                int cmp = Double.compare(b.score, a.score);
                if (cmp != 0) {
                    return cmp;
                }
                int votesCmp = Integer.compare(b.station.votes, a.station.votes);
                if (votesCmp != 0) {
                    return votesCmp;
                }
                return a.station.name.compareToIgnoreCase(b.station.name);
            }
        });

        List<Recommendation> diversified = new ArrayList<>(Math.min(maxResults, scored.size()));
        Map<String, Integer> networkCounts = new HashMap<>();
        for (Recommendation rec : scored) {
            if (diversified.size() >= maxResults) {
                break;
            }
            String networkKey = networkKeyFor(rec.station);
            if (!networkKey.isEmpty()) {
                Integer count = networkCounts.get(networkKey);
                int current = count == null ? 0 : count;
                if (current >= MAX_PER_NETWORK) {
                    continue;
                }
                networkCounts.put(networkKey, current + 1);
            }
            diversified.add(rec);
        }

        return diversified;
    }

    private static boolean hasMutedTag(TasteProfile profile, List<String> tags) {
        for (String t : tags) {
            if (profile.isMutedTag(t)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNewsOrTalkStation(List<String> tags) {
        for (String t : tags) {
            if (TasteProfile.NEWS_TALK_TAGS.contains(t)) {
                return true;
            }
        }
        return false;
    }

    private static String buildReason(
            TasteProfile profile,
            List<String> matchedTags,
            List<String> stationTags) {
        if (profile.isColdStart()) {
            if (!stationTags.isEmpty()) {
                return "Top voted · " + capitalizeTag(stationTags.get(0));
            }
            return "Popular with RadioDroid listeners";
        }
        if (matchedTags.size() >= 2) {
            return "Because you like " + capitalizeTag(matchedTags.get(0))
                    + " & " + capitalizeTag(matchedTags.get(1));
        }
        if (matchedTags.size() == 1) {
            String tag = matchedTags.get(0);
            String fav = profile.favoriteExampleForTag(tag);
            if (fav != null && !fav.isEmpty()) {
                return "Similar to " + shortenName(fav) + " · " + capitalizeTag(tag);
            }
            return "Because you listen to " + capitalizeTag(tag);
        }
        if (!stationTags.isEmpty()) {
            return "Picked for you · " + capitalizeTag(stationTags.get(0));
        }
        return "Picked for you";
    }

    public static String capitalizeTag(String tag) {
        if (tag == null || tag.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(tag.length());
        boolean capitalizeNext = true;
        for (int i = 0; i < tag.length(); i++) {
            char c = tag.charAt(i);
            if (c == ' ' || c == '-' || c == '/') {
                sb.append(c);
                capitalizeNext = true;
            } else if (capitalizeNext) {
                sb.append(Character.toUpperCase(c));
                capitalizeNext = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String shortenName(String name) {
        String trimmed = name.trim();
        if (trimmed.length() <= 24) {
            return trimmed;
        }
        return trimmed.substring(0, 21).trim() + "…";
    }

    private static String normalizeStationName(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String networkKeyFor(DiscoveryStation station) {
        if (!station.homepage.isEmpty()) {
            try {
                URI uri = URI.create(station.homepage);
                String host = uri.getHost();
                if (host != null && !host.trim().isEmpty()) {
                    String lower = host.trim().toLowerCase(Locale.ROOT);
                    if (lower.startsWith("www.")) {
                        lower = lower.substring(4);
                    }
                    if (!lower.equals("facebook.com") && !lower.equals("twitter.com")
                            && !lower.equals("x.com") && !lower.equals("youtube.com")
                            && !lower.equals("tunein.com") && !lower.equals("zeno.fm")
                            && !lower.equals("radio.co") && !lower.equals("shoutcast.com")) {
                        return "host:" + lower;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        String norm = normalizeStationName(station.name);
        if (norm.isEmpty()) {
            return "";
        }
        String[] words = norm.split(" ");
        if (words.length >= 2) {
            return "name:" + words[0] + " " + words[1];
        }
        return "name:" + words[0];
    }
}
