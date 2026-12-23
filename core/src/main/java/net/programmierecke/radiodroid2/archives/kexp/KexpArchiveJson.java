/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives.kexp;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryParsers;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The reading of the answers of the streaming archive of KEXP, in one place.
 *
 * <p>The archive of KEXP is the last two weeks of the station. The address
 * of the audio comes from one endpoint that also says where the requested
 * hour begins inside the file, and the songs of the hour come from the
 * playlist of the station, with the exact moment at which every song was
 * on the air. The two together are the whole tracklist — no song time is
 * invented.</p>
 */
public final class KexpArchiveJson {

    private KexpArchiveJson() {
    }

    /** The address of the audio of an hour. */
    public static final class Streaming {
        @NotNull
        public final String url;
        @Nullable
        public final String urlNext;
        /** Where the requested hour begins inside the file, in seconds. */
        public final long offsetSeconds;

        Streaming(@NotNull String url, @Nullable String urlNext, long offsetSeconds) {
            this.url = url;
            this.urlNext = urlNext;
            this.offsetSeconds = offsetSeconds;
        }
    }

    /** Reads the answer of the endpoint of the streaming archive. */
    @Nullable
    public static Streaming parseStreamingUrl(@NotNull String json) {
        try {
            JSONObject root = new JSONObject(json);
            String url = root.optString("sg-url", "");
            // The answers of the archive carry an explicit null when no
            // chunk holds the moment; the JSON reader of Android turns such
            // a null into the text "null", which must not become an address.
            if (!url.startsWith("http")) {
                return null;
            }
            return new Streaming(url, emptyToNull(root.optString("sg-url-next", "")),
                    Math.max(0L, root.optLong("sg-offset", 0L)));
        } catch (Exception e) {
            return null;
        }
    }

    /** One program of the station, for the browse by show and by genre. */
    public static final class Program {
        public final int id;
        @NotNull
        public final String name;
        @NotNull
        public final String tags;
        @Nullable
        public final String imageUri;

        Program(int id, @NotNull String name, @NotNull String tags, @Nullable String imageUri) {
            this.id = id;
            this.name = name;
            this.tags = tags;
            this.imageUri = imageUri;
        }

        /** The genres of the program, one under the other. */
        @NotNull
        public List<String> tagList() {
            List<String> list = new ArrayList<>();
            for (String tag : tags.split(",")) {
                String trimmed = tag.trim();
                if (!trimmed.isEmpty()) {
                    list.add(trimmed);
                }
            }
            return list;
        }
    }

    /** Reads the programs of the station. */
    @NotNull
    public static List<Program> parsePrograms(@NotNull String json) {
        List<Program> programs = new ArrayList<>();
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null) {
                return programs;
            }
            for (int i = 0; i < results.length(); i++) {
                JSONObject row = results.optJSONObject(i);
                if (row == null || !row.optBoolean("is_active", false)) {
                    continue;
                }
                String name = row.optString("name", "");
                if (name.isEmpty()) {
                    continue;
                }
                programs.add(new Program(row.optInt("id", 0), name,
                        row.optString("tags", ""), emptyToNull(row.optString("image_uri", ""))));
            }
        } catch (Exception ignored) {
        }
        return programs;
    }

    /** One host of the station, for the browse by DJ. */
    public static final class Host {
        public final int id;
        @NotNull
        public final String name;
        @Nullable
        public final String imageUri;

        Host(int id, @NotNull String name, @Nullable String imageUri) {
            this.id = id;
            this.name = name;
            this.imageUri = imageUri;
        }
    }

    /** Reads the hosts of the station. */
    @NotNull
    public static List<Host> parseHosts(@NotNull String json) {
        List<Host> hosts = new ArrayList<>();
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null) {
                return hosts;
            }
            for (int i = 0; i < results.length(); i++) {
                JSONObject row = results.optJSONObject(i);
                if (row == null || !row.optBoolean("is_active", false)) {
                    continue;
                }
                String name = row.optString("name", "");
                if (name.isEmpty()) {
                    continue;
                }
                hosts.add(new Host(row.optInt("id", 0), name,
                        emptyToNull(row.optString("image_uri", ""))));
            }
        } catch (Exception ignored) {
        }
        return hosts;
    }

    /** One show that was on the air at a moment. */
    public static final class Show {
        @NotNull
        public final String programName;
        @NotNull
        public final String hostNames;
        @Nullable
        public final String tagline;
        @Nullable
        public final String imageUri;

        Show(@NotNull String programName, @NotNull String hostNames,
             @Nullable String tagline, @Nullable String imageUri) {
            this.programName = programName;
            this.hostNames = hostNames;
            this.tagline = tagline;
            this.imageUri = imageUri;
        }
    }

    /** One slot of a show in the schedule of the last days, with the moment it began. */
    public static final class ShowSlot {
        @NotNull
        public final String programName;
        @NotNull
        public final String hostNames;
        @Nullable
        public final String tagline;
        @Nullable
        public final String imageUri;
        /** The moment at which the show began. */
        public final long startMs;

        ShowSlot(@NotNull String programName, @NotNull String hostNames,
                 @Nullable String tagline, @Nullable String imageUri, long startMs) {
            this.programName = programName;
            this.hostNames = hostNames;
            this.tagline = tagline;
            this.imageUri = imageUri;
            this.startMs = startMs;
        }
    }

    /** Reads the slots of the schedule of the last days, the newest first. */
    @NotNull
    public static List<ShowSlot> parseShowSlots(@NotNull String json) {
        List<ShowSlot> slots = new ArrayList<>();
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null) {
                return slots;
            }
            for (int i = 0; i < results.length(); i++) {
                JSONObject row = results.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                String program = row.optString("program_name", "");
                long start = DiscoveryParsers.timestamp(row.optString("start_time", ""));
                if (program.isEmpty() || start <= 0L) {
                    continue;
                }
                slots.add(new ShowSlot(program, hostNames(row),
                        emptyToNull(row.optString("tagline", "")),
                        emptyToNull(row.optString("program_image_uri", "")),
                        start));
            }
        } catch (Exception ignored) {
        }
        return slots;
    }

    /** The hosts of one row of the shows, one string with the names. */
    @NotNull
    private static String hostNames(@NotNull JSONObject row) {
        JSONArray hostNames = row.optJSONArray("host_names");
        StringBuilder hosts = new StringBuilder();
        if (hostNames != null) {
            for (int i = 0; i < hostNames.length(); i++) {
                if (hosts.length() > 0) {
                    hosts.append(", ");
                }
                hosts.append(hostNames.optString(i, ""));
            }
        }
        return hosts.toString().trim();
    }

    /** Reads the first show of the answer of the list of the shows. */
    @Nullable
    public static Show parseFirstShow(@NotNull String json) {
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null || results.length() == 0) {
                return null;
            }
            JSONObject row = results.optJSONObject(0);
            if (row == null) {
                return null;
            }
            JSONArray hostNames = row.optJSONArray("host_names");
            StringBuilder hosts = new StringBuilder();
            if (hostNames != null) {
                for (int i = 0; i < hostNames.length(); i++) {
                    if (hosts.length() > 0) {
                        hosts.append(", ");
                    }
                    hosts.append(hostNames.optString(i, ""));
                }
            }
            return new Show(row.optString("program_name", ""),
                    hosts.toString().trim(),
                    emptyToNull(row.optString("tagline", "")),
                    emptyToNull(row.optString("program_image_uri", "")));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Reads the songs of a window of time. The offset of every song is the
     * moment at which it was on the air, placed inside the audio file —
     * [offsetBaseMs] is the moment the file begins at. A play outside the
     * window or before the file is left out, and a play without a time is
     * left out, so the tracklist never carries a made-up place.
     */
    @NotNull
    public static List<ArchiveTrack> parsePlays(@NotNull String json, long windowStartMs,
                                                long windowEndMs, long offsetBaseMs) {
        List<ArchiveTrack> tracks = new ArrayList<>();
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null) {
                return tracks;
            }
            for (int i = 0; i < results.length(); i++) {
                JSONObject row = results.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                String playType = row.optString("play_type", "");
                String song = row.optString("song", "");
                String artist = row.optString("artist", "");
                if (!"trackplay".equals(playType) || song.isEmpty()) {
                    continue;
                }
                long airdate = DiscoveryParsers.timestamp(row.optString("airdate", ""));
                if (airdate <= 0L || airdate < windowStartMs || airdate > windowEndMs) {
                    continue;
                }
                long offset = (airdate - offsetBaseMs) / 1000L;
                if (offset < 0L) {
                    continue;
                }
                tracks.add(new ArchiveTrack(offset, artist.trim(), song.trim(),
                        emptyToNull(row.optString("album", "")), null, null,
                        emptyToNull(row.optString("image_uri", ""))));
            }
        } catch (Exception ignored) {
        }
        return tracks;
    }

    /** The name of the genre of a program, for the chips of the browse. */
    @NotNull
    public static String firstTag(@NotNull Program program) {
        List<String> tags = program.tagList();
        return tags.isEmpty() ? "" : tags.get(0).toLowerCase(Locale.US);
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
