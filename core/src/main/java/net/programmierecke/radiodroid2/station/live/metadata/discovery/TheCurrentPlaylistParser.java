package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;
import net.programmierecke.radiodroid2.station.live.metadata.ShowTitleGuard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Station-specific metadata adapter for The Current (89.3 KCMP / MPR).
 *
 * <p>Parses the official structured playlist published at
 * {@code https://www.thecurrent.org/playlist}, which embeds a timestamped
 * {@code "plays":[...]} JSON array (with {@code played_at}, {@code duration},
 * {@code song.title}, {@code song.artist}, {@code song.album}, and
 * {@code song.art_url}). Also provides a safe ICY fallback parser for The
 * Current's reversed {@code Song-Artist} ICY format.</p>
 */
public final class TheCurrentPlaylistParser {

    /** Grace window after a song's declared duration before treating the slot as DJ chatter/airbreak. */
    static final long DURATION_GRACE_MS = 90_000L;
    /** Default lease when duration is missing from the play record. */
    static final long DEFAULT_SONG_LEASE_MS = 6 * 60 * 1000L;

    private static final Pattern DURATION_MMSS = Pattern.compile("^(\\d{1,2}):(\\d{2})$");

    public static final class PlayRecord {
        public final long playId;
        public final long playedAtMs;
        public final long durationMs;
        @NotNull public final String title;
        @NotNull public final String artist;
        @NotNull public final String album;
        @NotNull public final String artworkUrl;
        @NotNull public final String songType;

        public PlayRecord(long playId, long playedAtMs, long durationMs,
                          @NotNull String title, @NotNull String artist,
                          @NotNull String album, @NotNull String artworkUrl,
                          @NotNull String songType) {
            this.playId = playId;
            this.playedAtMs = playedAtMs;
            this.durationMs = durationMs;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.artworkUrl = artworkUrl;
            this.songType = songType;
        }
    }

    private TheCurrentPlaylistParser() {
    }

    /**
     * Parses the current live song from {@code https://www.thecurrent.org/playlist}
     * (either Next.js RSC HTML or direct JSON). Returns {@code null} during DJ
     * chatter, ads, or when the latest play has already ended.
     */
    @Nullable
    public static DiscoveryTrack parseCurrent(@Nullable String body, long nowMs) {
        List<PlayRecord> plays = parsePlays(body);
        if (plays.isEmpty()) {
            return null;
        }
        // Plays are ordered newest-first; pick the most recent valid music play that is still active.
        for (PlayRecord play : plays) {
            if (play.title.isEmpty() || play.artist.isEmpty()) {
                continue;
            }
            if (ScrobbleTextCleaner.isNonMusicRecord(play.title, play.artist, play.album)) {
                continue;
            }
            if (ShowTitleGuard.detectShowAnnouncement(play.title, play.artist, "The Current") != null) {
                continue;
            }
            if (play.playedAtMs <= 0L) {
                continue;
            }
            if (play.playedAtMs > nowMs + 60_000L) {
                // Future scheduled play — skip until it airs.
                continue;
            }
            long lease = play.durationMs > 0L
                    ? play.durationMs + DURATION_GRACE_MS
                    : DEFAULT_SONG_LEASE_MS;
            long deadline = play.playedAtMs + lease;
            if (nowMs > deadline) {
                // Latest song has already ended -> DJ chatter / underwriting / station ID.
                return null;
            }
            return new DiscoveryTrack(play.artist, play.title, play.playedAtMs, false, deadline)
                    .withAlbum(play.album, play.artworkUrl)
                    .withAuthoritativeNowPlaying();
        }
        return null;
    }

    /** Extracts all timestamped {@link PlayRecord}s from the HTML or JSON payload. */
    @NotNull
    public static List<PlayRecord> parsePlays(@Nullable String body) {
        if (body == null || body.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String jsonArrayText = extractPlaysArrayJson(body);
        if (jsonArrayText == null) {
            return Collections.emptyList();
        }
        List<PlayRecord> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(jsonArrayText);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) continue;
                JSONObject song = item.optJSONObject("song");
                if (song == null) continue;

                String title = ScrobbleTextCleaner.cleanTitle(song.optString("title", "")).trim();
                String artist = ScrobbleTextCleaner.cleanArtist(song.optString("artist", "")).trim();
                String album = ScrobbleTextCleaner.cleanAlbum(song.optString("album", "")).trim();
                String art = song.optString("art_url", "").trim();
                String songType = song.optString("song_type", "").trim();
                long playId = item.optLong("play_id", 0L);
                long playedAt = DiscoveryParsers.timestamp(item.optString("played_at", "").trim());
                long durationMs = parseDurationMs(song.optString("duration", ""));

                out.add(new PlayRecord(playId, playedAt, durationMs, title, artist, album, art, songType));
            }
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
        return out;
    }

    /**
     * Parses The Current's ICY {@code StreamTitle} fallback format
     * ({@code "Song-Artist"}, e.g. {@code "Rock Me-Sister Rosetta Tharpe"}).
     * Returns {@code [songTitle, artist]} or {@code null} if not in that format.
     */
    @Nullable
    public static String[] parseReversedIcyTitle(@Nullable String rawIcy) {
        if (rawIcy == null) return null;
        String trimmed = rawIcy.trim();
        if (trimmed.isEmpty() || trimmed.contains(" - ")) {
            return null;
        }
        int hyphen = trimmed.indexOf('-');
        if (hyphen <= 1 || hyphen >= trimmed.length() - 2) {
            return null;
        }
        // Only split on a single unambiguous hyphen between two title/artist segments.
        if (trimmed.indexOf('-', hyphen + 1) >= 0) {
            return null;
        }
        String song = trimmed.substring(0, hyphen).trim();
        String artist = trimmed.substring(hyphen + 1).trim();
        if (song.length() < 2 || artist.length() < 2) {
            return null;
        }
        if (ScrobbleTextCleaner.isNonMusicRecord(song, artist, "")) {
            return null;
        }
        return new String[] {song, artist};
    }

    public static boolean isTheCurrentStation(@Nullable String stationName) {
        if (stationName == null) return false;
        String lower = stationName.toLowerCase(Locale.ROOT);
        return lower.contains("the current") || lower.contains("kcmp");
    }

    @Nullable
    static String extractPlaysArrayJson(@NotNull String body) {
        // Case 1: Direct JSON object containing "plays":[...]
        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            try {
                JSONObject root = new JSONObject(trimmed);
                JSONArray plays = root.optJSONArray("plays");
                if (plays == null && root.optJSONObject("data") != null) {
                    plays = root.optJSONObject("data").optJSONArray("plays");
                }
                if (plays != null) return plays.toString();
            } catch (Exception ignored) {
            }
        }

        // Case 2: Next.js RSC escaped payload containing \"plays\":[{...}]
        int escapedIdx = body.indexOf("\\\"plays\\\":[");
        if (escapedIdx >= 0) {
            int start = escapedIdx + "\\\"plays\\\":".length();
            String unescaped = unescapeBracketedArray(body, start);
            if (unescaped != null) {
                return unescaped;
            }
        }

        // Case 3: Unescaped inline JSON "plays":[{...}]
        int plainIdx = body.indexOf("\"plays\":[");
        if (plainIdx >= 0) {
            int start = plainIdx + "\"plays\":".length();
            return extractBalancedArray(body, start);
        }
        return null;
    }

    @Nullable
    private static String unescapeBracketedArray(@NotNull String src, int arrayStart) {
        // Read up to 200 KB of the escaped RSC string, unescaping \" and \\, stopping at balanced ].
        int limit = Math.min(src.length(), arrayStart + 200_000);
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        boolean inString = false;
        for (int i = arrayStart; i < limit; i++) {
            char c = src.charAt(i);
            if (c == '\\' && i + 1 < limit) {
                char next = src.charAt(i + 1);
                if (next == '"') {
                    sb.append('"');
                    i++;
                    inString = !inString;
                    continue;
                } else if (next == '\\') {
                    // Escaped backslash inside RSC string
                    if (i + 2 < limit && src.charAt(i + 2) == '"') {
                        sb.append("\\\"");
                        i += 2;
                        continue;
                    }
                    sb.append('\\');
                    i++;
                    continue;
                } else if (next == 'u' && i + 5 < limit) {
                    sb.append(c);
                    continue;
                }
            }
            sb.append(c);
            if (!inString) {
                if (c == '[') depth++;
                else if (c == ']') {
                    depth--;
                    if (depth == 0) {
                        return sb.toString();
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    private static String extractBalancedArray(@NotNull String src, int arrayStart) {
        int limit = Math.min(src.length(), arrayStart + 200_000);
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = arrayStart; i < limit; i++) {
            char c = src.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && inString) {
                escaped = true;
                continue;
            }
            if (c == '"') {
                inString = !inString;
            } else if (!inString) {
                if (c == '[') depth++;
                else if (c == ']') {
                    depth--;
                    if (depth == 0) {
                        return src.substring(arrayStart, i + 1);
                    }
                }
            }
        }
        return null;
    }

    static long parseDurationMs(@Nullable String duration) {
        if (duration == null) return 0L;
        Matcher m = DURATION_MMSS.matcher(duration.trim());
        if (!m.matches()) return 0L;
        long mins = Long.parseLong(m.group(1));
        long secs = Long.parseLong(m.group(2));
        return (mins * 60L + secs) * 1000L;
    }
}
