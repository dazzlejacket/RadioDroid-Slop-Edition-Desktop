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
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Catalog identity is independent of the source that confirmed the live track. */
final class AlbumMatch {
    private static final Pattern RELEASE_GROUP_ID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern EDITION_SUFFIX = Pattern.compile(
            "(?i)\\s*(?:[\\[(]\\s*|\\s[-–—]\\s+)(?:(?:\\d{4}\\s+)?remaster(?:ed)?(?:\\s+\\d{4})?|album version)\\s*[\\])]?$");

    static String cleanTitle(String value) {
        String cleaned = EDITION_SUFFIX.matcher(value).replaceFirst("").trim();
        return cleaned.isEmpty() ? value.trim() : cleaned;
    }

    static String key(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .replace('\u2019', '\'').replace('\u00a0', ' ')
                .trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static boolean same(String left, String right) {
        return key(left).equals(key(right));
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
                "https://coverartarchive.org/release-group/" + match.getKey() + "/front-500");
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
