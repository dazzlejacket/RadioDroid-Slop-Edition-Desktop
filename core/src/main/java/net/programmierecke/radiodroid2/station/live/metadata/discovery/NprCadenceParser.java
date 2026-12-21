/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/NprCadenceParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses NPR Cadence widget song list JSON responses
 * ({@code POST https://cadence.nprstations.org/api/cadence/widget/{id}/songs} with {@code {}}).
 *
 * <p>Connector endpoint pattern and field mapping adapted from ScrobbleRadio
 * (https://github.com/jbwharris/scrobblerad.io, MIT License, Copyright (c) 2025 James Harris).
 * Plain Java without Android dependencies.</p>
 */
final class NprCadenceParser {
    private NprCadenceParser() {
    }

    @Nullable
    static DiscoveryTrack parse(@Nullable JSONObject config, @Nullable String body, long now) {
        if (body == null || body.isEmpty() || body.length() > 524_288) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONArray songs = root.optJSONArray("songs");
            if (songs == null || songs.length() == 0) {
                return null;
            }

            String timezone = config == null ? "" : config.optString("timezone", "");
            JSONArray filters = config == null ? null : config.optJSONArray("filters");

            // Cadence returns songs chronologically; scan from newest backwards for a started track.
            for (int i = songs.length() - 1; i >= 0; i--) {
                JSONObject item = songs.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                JSONObject song = item.optJSONObject("song");
                if (song == null) {
                    continue;
                }

                long stamp = parseEdgeTime(song.optJSONObject("start"), item.optJSONObject("start"), timezone);
                if (stamp <= 0 || stamp > now + 30_000L) {
                    continue;
                }

                long endStamp = parseEdgeTime(song.optJSONObject("end"), item.optJSONObject("end"), timezone);
                long durationMs = parseDurationMillis(song.opt("duration"));
                long lease = DiscoveryTrack.CURRENT_SONG_LEASE_MS;
                if (durationMs > 0) {
                    lease = Math.max(lease, durationMs);
                }
                long deadline = stamp + lease;
                if (endStamp > deadline) {
                    deadline = endStamp;
                }
                if (now > deadline) {
                    // Since the list is chronological, older entries will also be stale.
                    return null;
                }

                String artist = clean(ScrobbleTextCleaner.cleanArtist(extractArtist(song.opt("artist"))));
                String title = clean(ScrobbleTextCleaner.cleanTitle(song.optString("title", "")));
                String album = clean(ScrobbleTextCleaner.cleanAlbum(song.optString("album", "")));
                if (artist.isEmpty() || title.isEmpty()) {
                    continue;
                }
                if (ScrobbleTextCleaner.isNonMusicRecord(title, artist, album)) {
                    return null;
                }
                if (matchesFilter(artist, title, album, filters)) {
                    return null;
                }

                String artwork = song.optString("image", "").trim();
                if (!artwork.matches("https://[^\\s]+")) {
                    artwork = "";
                }
                return new DiscoveryTrack(artist, title, stamp, false, deadline).withAlbum(album, artwork);
            }
            return null;
        } catch (Exception malformed) {
            return null;
        }
    }

    private static long parseEdgeTime(@Nullable JSONObject primary, @Nullable JSONObject fallback,
                                      @NotNull String timezone) {
        long ts = parseTimeObject(primary, timezone);
        return ts > 0 ? ts : parseTimeObject(fallback, timezone);
    }

    private static long parseTimeObject(@Nullable JSONObject timeObj, @NotNull String timezone) {
        if (timeObj == null) {
            return 0;
        }
        String utc = timeObj.optString("utc", "").trim();
        if (!utc.isEmpty()) {
            long parsed = JsonPathStationParser.parseTimestamp(utc, "UTC");
            if (parsed > 0) {
                return parsed;
            }
        }
        String local = timeObj.optString("local", "").trim();
        if (!local.isEmpty()) {
            String tz = timeObj.optString("timezone", timezone);
            return JsonPathStationParser.parseTimestamp(local, tz);
        }
        return 0;
    }

    @NotNull
    private static String extractArtist(@Nullable Object raw) {
        if (raw instanceof String) {
            return (String) raw;
        }
        if (raw instanceof JSONArray) {
            JSONArray array = (JSONArray) raw;
            List<String> parts = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                String name = array.optString(i, "").trim();
                if (!name.isEmpty()) {
                    parts.add(name);
                }
            }
            return join(", ", parts);
        }
        return "";
    }

    @NotNull
    private static String join(@NotNull String delimiter, @NotNull List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(delimiter);
            }
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    private static long parseDurationMillis(@Nullable Object raw) {
        if (raw == null || raw == JSONObject.NULL) {
            return 0;
        }
        try {
            long value = Long.parseLong(raw.toString().trim());
            if (value <= 0) {
                return 0;
            }
            long millis = value < 14_400L ? value * 1000L : value;
            return millis <= 4L * 60 * 60 * 1000L ? millis : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static boolean matchesFilter(@NotNull String artist, @NotNull String title,
                                         @NotNull String album, @Nullable JSONArray filters) {
        if (filters == null) {
            return false;
        }
        String all = (artist + "\n" + title + "\n" + album).toLowerCase(Locale.ROOT);
        for (int i = 0; i < filters.length(); i++) {
            String filter = filters.optString(i, "").trim().toLowerCase(Locale.ROOT);
            if (!filter.isEmpty() && all.contains(filter)) {
                return true;
            }
        }
        return false;
    }

    @NotNull
    private static String clean(@NotNull String text) {
        String result = text.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return result.length() > 300 ? result.substring(0, 300) : result;
    }
}
