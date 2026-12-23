package net.programmierecke.radiodroid2.desktop.core;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.json.JSONObject;

/**
 * A historical broadcast that the desktop remembers, together with the
 * place at which the listening stopped.
 *
 * <p>The desktop keeps the same fields as the Android table
 * {@code archive_shows} — the app remembers the address of the audio and
 * the place of the listener, never a copy of the broadcast itself.</p>
 */
public class ArchiveShowRecord {

    /** The id of the episode inside its source, prefixed with the source. */
    @NotNull
    public String savedId = "";

    @NotNull
    public String source = "";

    @NotNull
    public String station = "";

    @NotNull
    public String showTitle = "";

    @Nullable
    public String dj;

    @Nullable
    public String description;

    /** The address of the audio, seekable. */
    @NotNull
    public String audioUrl = "";

    @Nullable
    public String artworkUrl;

    public long durationSeconds = 0L;

    public long broadcastDateMs = 0L;

    /** Where the requested part of the audio begins in the file, in seconds. */
    public long offsetSeconds = 0L;

    @Nullable
    public String webUrl;

    public boolean streamOnly = false;

    public boolean favorite = false;

    public long addedAtMs = 0L;

    public long lastPositionMs = 0L;

    public long lastPlayedAtMs = 0L;

    /** The row out of the JSON store. */
    @Nullable
    public static ArchiveShowRecord fromJson(@NotNull JSONObject o) {
        ArchiveShowRecord record = new ArchiveShowRecord();
        record.savedId = o.optString("savedId", "");
        if (record.savedId.isEmpty()) return null;
        record.source = o.optString("source", "");
        record.station = o.optString("station", "");
        record.showTitle = o.optString("showTitle", "");
        record.dj = nullable(o.optString("dj", ""));
        record.description = nullable(o.optString("description", ""));
        record.audioUrl = o.optString("audioUrl", "");
        record.artworkUrl = nullable(o.optString("artworkUrl", ""));
        record.durationSeconds = o.optLong("durationSeconds", 0L);
        record.broadcastDateMs = o.optLong("broadcastDateMs", 0L);
        record.offsetSeconds = o.optLong("offsetSeconds", 0L);
        record.webUrl = nullable(o.optString("webUrl", ""));
        record.streamOnly = o.optBoolean("streamOnly", false);
        record.favorite = o.optBoolean("favorite", false);
        record.addedAtMs = o.optLong("addedAtMs", 0L);
        record.lastPositionMs = o.optLong("lastPositionMs", 0L);
        record.lastPlayedAtMs = o.optLong("lastPlayedAtMs", 0L);
        return record;
    }

    /** The row into the JSON store. */
    @NotNull
    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        o.put("savedId", savedId);
        o.put("source", source);
        o.put("station", station);
        o.put("showTitle", showTitle);
        putNullable(o, "dj", dj);
        putNullable(o, "description", description);
        o.put("audioUrl", audioUrl);
        putNullable(o, "artworkUrl", artworkUrl);
        o.put("durationSeconds", durationSeconds);
        o.put("broadcastDateMs", broadcastDateMs);
        o.put("offsetSeconds", offsetSeconds);
        putNullable(o, "webUrl", webUrl);
        o.put("streamOnly", streamOnly);
        o.put("favorite", favorite);
        o.put("addedAtMs", addedAtMs);
        o.put("lastPositionMs", lastPositionMs);
        o.put("lastPlayedAtMs", lastPlayedAtMs);
        return o;
    }

    private static void putNullable(@NotNull JSONObject o, @NotNull String key, @Nullable String value) {
        if (value != null) o.put(key, value);
    }

    @Nullable
    private static String nullable(@Nullable String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
