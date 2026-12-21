/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/StructuredMetadataParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads structured artist/title/album values that some streams put into an ID3
 * text or comment frame (JSON or key=value lines).
 *
 * <p>The bounded parser is deliberately conservative: it does not invent a
 * song, rejects future/next/commercial containers, and ignores values that are
 * too long. The rules follow the ideas of AMARadio's metadata handler,
 * rewritten in plain Java.</p>
 */
public final class StructuredMetadataParser {
    private static final int MAX_CHARS = 8192;
    private static final int MAX_VALUE = 300;

    private StructuredMetadataParser() {
    }

    @NotNull
    public static Map<String, String> parse(@Nullable String text) {
        Map<String, String> result = new HashMap<>();
        if (text == null) return result;
        String value = text.trim();
        if (value.isEmpty() || value.length() > MAX_CHARS) return result;
        if (value.startsWith("{") && value.endsWith("}")) {
            try {
                JSONObject object = new JSONObject(value);
                String container = first(object, "container", "type", "eventType", "class", "kind");
                if (isExcludedContainer(container)) return result;
                copy(object, result, Id3MetadataParser.KEY_ARTIST, "artist", "artistName", "performer");
                copy(object, result, Id3MetadataParser.KEY_TITLE, "title", "track", "trackTitle", "song", "songTitle");
                copy(object, result, Id3MetadataParser.KEY_ALBUM, "album", "albumTitle", "release");
                return result;
            } catch (Exception notJson) {
                // Fall through to key=value parsing.
            }
        }
        String container = "";
        for (String line : value.split("\\r?\\n")) {
            int separator = line.indexOf('=');
            if (separator <= 0 || separator == line.length() - 1) separator = line.indexOf(':');
            if (separator <= 0 || separator == line.length() - 1) continue;
            String key = line.substring(0, separator).trim().toLowerCase(Locale.ROOT);
            String item = line.substring(separator + 1).trim();
            if (item.length() > MAX_VALUE) continue;
            if (key.equals("container") || key.equals("type") || key.equals("eventtype")
                    || key.equals("class") || key.equals("kind")) {
                container = item;
            } else if (isArtistKey(key) && !result.containsKey(Id3MetadataParser.KEY_ARTIST)) {
                result.put(Id3MetadataParser.KEY_ARTIST, item);
            } else if (isTitleKey(key) && !result.containsKey(Id3MetadataParser.KEY_TITLE)) {
                result.put(Id3MetadataParser.KEY_TITLE, item);
            } else if (isAlbumKey(key) && !result.containsKey(Id3MetadataParser.KEY_ALBUM)) {
                result.put(Id3MetadataParser.KEY_ALBUM, item);
            }
        }
        if (isExcludedContainer(container)) return new HashMap<>();
        return result;
    }

    private static String first(JSONObject object, String... keys) {
        for (String key : keys) {
            String value = object.optString(key, "").trim();
            if (!value.isEmpty()) return value;
        }
        return "";
    }

    private static void copy(JSONObject object, Map<String, String> out, String target, String... keys) {
        if (out.containsKey(target)) return;
        String value = first(object, keys);
        if (!value.isEmpty() && value.length() <= MAX_VALUE) out.put(target, value);
    }

    private static boolean isArtistKey(String key) {
        return key.equals("artist") || key.equals("artistname") || key.equals("performer");
    }

    private static boolean isTitleKey(String key) {
        return key.equals("title") || key.equals("track") || key.equals("tracktitle")
                || key.equals("song") || key.equals("songtitle");
    }

    private static boolean isAlbumKey(String key) {
        return key.equals("album") || key.equals("albumtitle") || key.equals("release");
    }

    private static boolean isExcludedContainer(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("future") || normalized.equals("next")
                || normalized.equals("upcoming") || normalized.equals("history")
                || normalized.equals("playlist") || normalized.equals("commercial")
                || normalized.equals("ad") || normalized.equals("advert")
                || normalized.equals("jingle") || normalized.equals("promo")
                || normalized.equals("promotion");
    }
}
