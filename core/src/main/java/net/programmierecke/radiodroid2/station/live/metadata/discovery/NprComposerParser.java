/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/NprComposerParser.java.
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

import java.util.Locale;

/**
 * Parses NPR Composer widget tracklist JSON responses
 * ({@code https://api.composer.nprstations.org/v1/widget/{id}/tracks?format=json&limit=2...}).
 *
 * <p>Connector endpoint pattern and field mapping adapted from ScrobbleRadio
 * (https://github.com/jbwharris/scrobblerad.io, MIT License, Copyright (c) 2025 James Harris).
 * Plain Java without Android dependencies.</p>
 */
final class NprComposerParser {
    private NprComposerParser() {
    }

    @Nullable
    static DiscoveryTrack parse(@Nullable JSONObject config, @Nullable String body, long now) {
        if (body == null || body.isEmpty() || body.length() > 524_288) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONObject song = null;
            JSONObject onNow = root.optJSONObject("onNow");
            if (onNow != null) {
                song = onNow.optJSONObject("song");
            }
            if (song == null || song.optString("trackName", "").trim().isEmpty()) {
                JSONObject tracklist = root.optJSONObject("tracklist");
                JSONArray results = tracklist == null ? null : tracklist.optJSONArray("results");
                if (results != null && results.length() > 0) {
                    JSONObject first = results.optJSONObject(0);
                    if (first != null) {
                        song = first.optJSONObject("song");
                    }
                }
            }
            if (song == null) {
                return null;
            }

            String artist = clean(ScrobbleTextCleaner.cleanArtist(song.optString("artistName", "")));
            String title = clean(ScrobbleTextCleaner.cleanTitle(song.optString("trackName", "")));
            String album = clean(ScrobbleTextCleaner.cleanAlbum(song.optString("collectionName", "")));
            if (artist.isEmpty() || title.isEmpty()) {
                return null;
            }
            if (ScrobbleTextCleaner.isNonMusicRecord(title, artist, album)) {
                return null;
            }
            JSONArray filters = config == null ? null : config.optJSONArray("filters");
            if (matchesFilter(artist, title, album, filters)) {
                return null;
            }

            String timezone = config == null ? "" : config.optString("timezone", "");
            String startRaw = song.optString("_start_time", "").trim();
            String endRaw = song.optString("_end_time", "").trim();
            long durationMs = parseDurationMillis(song.opt("_duration"));

            long stamp = startRaw.isEmpty() ? 0 : JsonPathStationParser.parseTimestamp(startRaw, timezone);
            long endStamp = endRaw.isEmpty() ? 0 : JsonPathStationParser.parseTimestamp(endRaw, timezone);
            if (stamp <= 0 && endStamp > 0) {
                stamp = durationMs > 0 ? endStamp - durationMs : endStamp;
            }
            if (stamp <= 0) {
                return null;
            }
            if (stamp > now + 30_000L) {
                return null;
            }

            long lease = DiscoveryTrack.CURRENT_SONG_LEASE_MS;
            if (durationMs > 0) {
                lease = Math.max(lease, durationMs);
            }
            long deadline = stamp + lease;
            if (endStamp > deadline) {
                deadline = endStamp;
            }
            if (now > deadline) {
                return null;
            }

            String artwork = firstHttpsUrl(
                    song.optString("artworkUrl100", ""),
                    song.optString("artworkUrl60", ""),
                    song.optString("artworkUrl30", ""));

            return new DiscoveryTrack(artist, title, stamp, false, deadline).withAlbum(album, artwork);
        } catch (Exception malformed) {
            return null;
        }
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
            // NPR Composer reports _duration in milliseconds (e.g. 150298).
            long millis = value < 14_400L ? value * 1000L : value;
            return millis <= 4L * 60 * 60 * 1000L ? millis : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    @NotNull
    private static String firstHttpsUrl(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null) {
                String trimmed = candidate.trim();
                if (trimmed.matches("https://[^\\s]+")) {
                    return trimmed;
                }
            }
        }
        return "";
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
