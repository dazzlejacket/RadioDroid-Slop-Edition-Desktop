/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/AlbumMatch.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

/** Catalog identity is independent of the source that confirmed the live track. */
final class AlbumMatch {
    private static final Pattern RELEASE_GROUP_ID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern EDITION_SUFFIX = Pattern.compile(
            "(?i)\\s*(?:[\\[(]\\s*|\\s[-–—]\\s+)(?:(?:\\d{4}\\s+)?remaster(?:ed)?(?:\\s+\\d{4})?|album version|radio edit|single version)\\s*[\\])]?$");
    private static final Pattern ITUNES_SIZE_SUFFIX = Pattern.compile("/\\d+x\\d+bb(\\.[a-zA-Z0-9]+)$");

    static String cleanTitle(String value) {
        if (value == null) return "";
        String cleaned = EDITION_SUFFIX.matcher(value).replaceFirst("").trim();
        return cleaned.isEmpty() ? value.trim() : cleaned;
    }

    static String key(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .replace('\u2019', '\'').replace('\u00a0', ' ')
                .trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static boolean same(String left, String right) {
        String l = key(left);
        String r = key(right);
        return !l.isEmpty() && l.equals(r);
    }

    /** Null is no eligible release. An empty match signals ambiguity and blocks optimistic fallback. */
    static TrackMetadataSearcher.Cover musicBrainz(JSONObject document, String artist,
                                                    String title, String album) {
        JSONArray recordings = document.optJSONArray("recordings");
        if (recordings == null) return null;
        Map<String, String> groups = new LinkedHashMap<>();
        for (int i = 0; i < recordings.length(); i++) {
            JSONObject recording = recordings.optJSONObject(i);
            if (recording == null || !same(title, cleanTitle(recording.optString("title")))
                    || !same(artist, credit(recording.optJSONArray("artist-credit")))) continue;
            JSONArray releases = recording.optJSONArray("releases");
            if (releases == null) continue;
            for (int j = 0; j < releases.length(); j++) {
                JSONObject release = releases.optJSONObject(j);
                if (release == null || !"Official".equals(release.optString("status"))) continue;
                JSONObject group = release.optJSONObject("release-group");
                if (group == null) continue;
                String name = group.optString("title");
                String id = group.optString("id");
                if (name.isEmpty() || !RELEASE_GROUP_ID.matcher(id).matches()) continue;
                if (!album.isEmpty()) {
                    if (!same(album, name) && !same(album, release.optString("title"))) continue;
                } else {
                    JSONArray secondary = group.optJSONArray("secondary-types");
                    if (!"Album".equals(group.optString("primary-type"))
                            || (secondary != null && secondary.length() > 0)) continue;
                }
                groups.put(id, name);
            }
        }
        if (groups.isEmpty()) return null;
        if (groups.size() > 1 || document.optInt("count") > recordings.length()) {
            return TrackMetadataSearcher.Cover.AMBIGUOUS;
        }
        Map.Entry<String, String> match = groups.entrySet().iterator().next();
        return new TrackMetadataSearcher.Cover(match.getValue(),
                "https://coverartarchive.org/release-group/" + match.getKey() + "/front-500",
                "MusicBrainz");
    }

    private static final class Candidate {
        final String id;
        final String albumTitle;
        final int rank;
        final String date;

        Candidate(String id, String albumTitle, int rank, String date) {
            this.id = id;
            this.albumTitle = albumTitle;
            this.rank = rank;
            this.date = date == null || date.isEmpty() ? "9999-99-99" : date;
        }
    }

    static List<TrackMetadataSearcher.Cover> musicBrainzCandidates(JSONObject document, String artist,
                                                                   String title, String album) {
        List<TrackMetadataSearcher.Cover> out = new ArrayList<>();
        if (document == null) return out;
        JSONArray recordings = document.optJSONArray("recordings");
        if (recordings == null) return out;

        Map<String, Candidate> byGroup = new LinkedHashMap<>();
        for (int i = 0; i < recordings.length(); i++) {
            JSONObject recording = recordings.optJSONObject(i);
            if (recording == null) continue;
            if (!same(title, cleanTitle(recording.optString("title")))) continue;
            if (!same(artist, credit(recording.optJSONArray("artist-credit")))) continue;
            JSONArray releases = recording.optJSONArray("releases");
            if (releases == null) continue;
            for (int j = 0; j < releases.length(); j++) {
                JSONObject release = releases.optJSONObject(j);
                if (release == null || !"Official".equals(release.optString("status"))) continue;
                JSONObject group = release.optJSONObject("release-group");
                if (group == null) continue;
                String name = group.optString("title");
                String id = group.optString("id");
                if (name.isEmpty() || !RELEASE_GROUP_ID.matcher(id).matches()) continue;
                if (album != null && !album.isEmpty()) {
                    if (!same(album, name) && !same(album, release.optString("title"))) continue;
                }
                String primaryType = group.optString("primary-type");
                JSONArray secondary = group.optJSONArray("secondary-types");
                boolean hasSecondary = secondary != null && secondary.length() > 0;
                int rank;
                if ("Album".equals(primaryType) && !hasSecondary) {
                    rank = 0;
                } else if (("Single".equals(primaryType) || "EP".equals(primaryType)) && !hasSecondary) {
                    rank = 1;
                } else if ("Album".equals(primaryType)) {
                    rank = 2;
                } else {
                    rank = 3;
                }
                String date = release.optString("date", "");
                Candidate existing = byGroup.get(id);
                if (existing == null || rank < existing.rank
                        || (rank == existing.rank && date.compareTo(existing.date) < 0 && !date.isEmpty())) {
                    byGroup.put(id, new Candidate(id, name, rank, date));
                }
            }
        }
        List<Candidate> sorted = new ArrayList<>(byGroup.values());
        Collections.sort(sorted, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                int r = Integer.compare(a.rank, b.rank);
                if (r != 0) return r;
                return a.date.compareTo(b.date);
            }
        });
        for (Candidate c : sorted) {
            out.add(new TrackMetadataSearcher.Cover(
                    c.albumTitle,
                    "https://coverartarchive.org/release-group/" + c.id + "/front-500",
                    "MusicBrainz"));
        }
        return out;
    }

    static TrackMetadataSearcher.Cover itunes(JSONObject document, String artist,
                                              String title, String album) {
        if (document == null) return null;
        JSONArray results = document.optJSONArray("results");
        if (results == null) return null;
        TrackMetadataSearcher.Cover fallback = null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null) continue;
            String itemArtist = item.optString("artistName");
            String itemTrack = item.optString("trackName");
            String itemAlbum = item.optString("collectionName");
            if (!same(artist, itemArtist)) continue;
            if (!same(title, cleanTitle(itemTrack)) && !same(title, itemTrack)) continue;
            String artUrl = item.optString("artworkUrl100");
            if (artUrl.isEmpty()) artUrl = item.optString("artworkUrl60");
            if (artUrl.isEmpty()) continue;
            String highRes = ITUNES_SIZE_SUFFIX.matcher(artUrl).replaceFirst("/600x600bb$1");
            HttpUrl parsed = HttpUrl.parse(highRes);
            if (parsed == null || !parsed.isHttps()) continue;
            TrackMetadataSearcher.Cover cover = new TrackMetadataSearcher.Cover(itemAlbum, parsed.toString(), "iTunes");
            if (album != null && !album.isEmpty()) {
                if (same(album, itemAlbum)) return cover;
            } else {
                String lowerAlbum = itemAlbum.toLowerCase(Locale.ROOT);
                if (!lowerAlbum.contains("greatest hits") && !lowerAlbum.contains("best of")
                        && !lowerAlbum.contains("anthology")) {
                    return cover;
                }
                if (fallback == null) fallback = cover;
            }
        }
        return fallback;
    }

    private static String credit(JSONArray credits) {
        if (credits == null) return "";
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < credits.length(); i++) {
            JSONObject part = credits.optJSONObject(i);
            if (part == null) return "";
            name.append(part.optString("name")).append(part.optString("joinphrase"));
        }
        return name.toString();
    }

    private AlbumMatch() {}
}
