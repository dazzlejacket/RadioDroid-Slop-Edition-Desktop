/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONObject;

/**
 * Packs one historical broadcast into a small JSON document and reads it
 * back, so that a broadcast can travel inside an intent to the screen that
 * plays it.
 *
 * <p>The packing is plain JSON with the fields of the episode, and nothing
 * else — the document is the interface between the browse screens and the
 * player screen, and the tests of the clients read the same fields.</p>
 */
public final class ArchiveEpisodeJson {

    private ArchiveEpisodeJson() {
    }

    /** Packs an episode. */
    @NotNull
    public static String pack(@NotNull ArchiveEpisode episode) {
        JSONObject json = new JSONObject();
        put(json, "id", episode.id);
        put(json, "source", episode.source.key);
        put(json, "station", episode.station);
        put(json, "showTitle", episode.showTitle);
        put(json, "dj", episode.dj);
        put(json, "description", episode.description);
        put(json, "audioUrl", episode.audioUrl);
        put(json, "artworkUrl", episode.artworkUrl);
        put(json, "durationSeconds", episode.durationSeconds);
        put(json, "broadcastDateMs", episode.broadcastDateMs);
        put(json, "offsetSeconds", episode.offsetSeconds);
        put(json, "webUrl", episode.webUrl);
        put(json, "streamOnly", episode.streamOnly);
        return json.toString();
    }

    /** Reads an episode back, or {@code null} when the document is not one. */
    @Nullable
    public static ArchiveEpisode unpack(@Nullable String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(json);
            String id = root.optString("id", "");
            ArchiveSource source = ArchiveSource.byKey(root.optString("source", ""));
            String audioUrl = root.optString("audioUrl", "");
            if (id.isEmpty() || source == null || audioUrl.isEmpty()) {
                return null;
            }
            return new ArchiveEpisode(id, source,
                    root.optString("station", ""),
                    root.optString("showTitle", id),
                    optional(root, "dj"),
                    optional(root, "description"),
                    audioUrl,
                    optional(root, "artworkUrl"),
                    root.optLong("durationSeconds", 0L),
                    root.optLong("broadcastDateMs", 0L),
                    root.optLong("offsetSeconds", 0L),
                    optional(root, "webUrl"),
                    root.optBoolean("streamOnly", false));
        } catch (Exception e) {
            return null;
        }
    }

    private static void put(@NotNull JSONObject json, @NotNull String key, @Nullable Object value) {
        if (value == null) {
            return;
        }
        try {
            json.put(key, value);
        } catch (Exception ignored) {
        }
    }

    @Nullable
    private static String optional(@NotNull JSONObject json, @NotNull String key) {
        String value = json.optString(key, "");
        return value.isEmpty() ? null : value;
    }
}
