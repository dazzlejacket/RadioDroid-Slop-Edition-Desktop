/*
 * Ported from RadioDroid (radiodroid-modern)
 * station/live/metadata/discovery/KexpPlayTimeline.java (KEXP 5-play fix,
 * uncommitted working tree of 2026-12-21).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the unbuffered freshness bound uses the desktop
 * DiscoveryTrack constant; no Android dependency. Selection rules unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher;

import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.HttpUrl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses KEXP v2 play history ({@code https://api.kexp.org/v2/plays/?limit=5&format=json})
 * and selects the play that matches the listener's actual buffered audio playhead.
 *
 * <p>KEXP's API returns plays in reverse chronological order (newest first), mixing
 * {@code trackplay} entries and {@code airbreak} entries. Because the live audio stream
 * sits behind the studio clock, the newest API entry ({@code results[0]}) often names
 * the next song or an airbreak before the audio has reached it. Selecting against
 * {@code now - audioDelayMillis} from the multi-entry window keeps display, artwork
 * and scrobbling aligned with the audio.</p>
 *
 * <p>Plain Java so every rule is unit-testable.</p>
 */
public final class KexpPlayTimeline {

    /** Maximum age of an open-ended KEXP trackplay at the audio playhead before it is stale. */
    public static final long MAX_TRACK_AGE_MS = 12 * 60 * 1000L;

    /** Maximum age when only a single unbuffered play is evaluated without buffer offset. */
    public static final long SINGLE_UNBUFFERED_MAX_AGE_MS = DiscoveryTrack.MAX_AGE_MS;

    /** Maximum future clock skew accepted for an airdate timestamp. */
    public static final long MAX_FUTURE_SKEW_MS = 30_000L;

    /** Minimum lease for a long KEXP song whose next play has not been logged yet. */
    private static final long LEASE_STEP_MS = 60_000L;

    private static final String UUID_PATTERN = "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    private KexpPlayTimeline() {
    }

    /** A single parsed play from KEXP's {@code /v2/plays/} response. */
    public static final class Play {
        public final long id;
        public final String playType;
        public final long airdateMillis;
        public final String artist;
        public final String song;
        public final String album;
        public final String artworkUrl;

        public Play(long id, String playType, long airdateMillis,
                    String artist, String song, String album, String artworkUrl) {
            this.id = id;
            this.playType = playType;
            this.airdateMillis = airdateMillis;
            this.artist = artist == null ? "" : artist.trim();
            this.song = song == null ? "" : song.trim();
            this.album = album == null ? "" : album.trim();
            this.artworkUrl = artworkUrl == null ? "" : artworkUrl.trim();
        }

        public boolean isTrackPlay() {
            return "trackplay".equals(playType) && !artist.isEmpty() && !song.isEmpty();
        }

        public boolean isAirbreak() {
            return "airbreak".equals(playType);
        }

        /** Stable deduplication key for this play event. */
        public String identityKey() {
            if (id > 0) {
                return "id:" + id;
            }
            return playType + "|" + airdateMillis + "|"
                    + artist.toLowerCase(Locale.ROOT) + "|" + song.toLowerCase(Locale.ROOT);
        }
    }

    /** Outcome of selecting the play matching the listener's audio playhead. */
    public enum Status {
        /** A fresh trackplay is active at the audio playhead. */
        TRACK,
        /** An airbreak is active at the audio playhead (valid API response, not an error). */
        AIRBREAK,
        /** All returned plays are ahead of the buffered audio playhead; waiting to catch up. */
        WAITING_FOR_AUDIO,
        /** The active trackplay is too old or the payload had no usable plays. */
        STALE
    }

    /** Result of evaluating a KEXP play list at a given wall clock and audio delay. */
    public static final class Selection {
        public final Status status;
        public final Play activePlay;
        public final DiscoveryTrack track;
        /** Wall-clock epoch ms when the next chronological play will reach the playhead, or 0. */
        public final long nextTransitionMillis;

        Selection(Status status, Play activePlay, DiscoveryTrack track, long nextTransitionMillis) {
            this.status = status;
            this.activePlay = activePlay;
            this.track = track;
            this.nextTransitionMillis = nextTransitionMillis;
        }
    }

    /**
     * Parses KEXP's {@code /v2/plays/} JSON body into a deduplicated, chronologically sorted
     * list of plays (oldest first, newest last).
     */
    public static List<Play> parsePlays(String body) throws Exception {
        JSONArray rows = new JSONObject(body).getJSONArray("results");
        if (rows.length() == 0) {
            return Collections.emptyList();
        }
        Map<String, Play> unique = new LinkedHashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            long airdate = DiscoveryParsers.timestamp(row.optString("airdate", ""));
            if (airdate <= 0) continue;
            long id = row.optLong("id", 0L);
            String playType = DiscoveryParsers.text(row, "play_type").trim().toLowerCase(Locale.ROOT);
            if (playType.isEmpty()) continue;
            String artist = DiscoveryParsers.text(row, "artist");
            String song = DiscoveryParsers.text(row, "song");
            String album = DiscoveryParsers.text(row, "album");
            String artwork = extractArtwork(row, album);
            Play play = new Play(id, playType, airdate, artist, song, album, artwork);
            String key = play.identityKey();
            if (!unique.containsKey(key)) {
                unique.put(key, play);
            }
        }
        List<Play> sorted = new ArrayList<>(unique.values());
        Collections.sort(sorted, new Comparator<Play>() {
            @Override
            public int compare(Play a, Play b) {
                int cmp = Long.compare(a.airdateMillis, b.airdateMillis);
                if (cmp != 0) return cmp;
                return Long.compare(a.id, b.id);
            }
        });
        return sorted;
    }

    /**
     * Selects the play active at the listener's audio playhead ({@code nowMillis - audioDelayMillis}).
     */
    public static Selection selectAt(List<Play> chronologicalPlays,
                                     long nowMillis,
                                     long audioDelayMillis) {
        if (chronologicalPlays == null || chronologicalPlays.isEmpty()) {
            return new Selection(Status.STALE, null, null, 0L);
        }
        long clampedDelay = Math.max(0L, audioDelayMillis);
        long playheadMillis = nowMillis - clampedDelay;

        // Filter out plays with implausibly far-future timestamps (clock skew / bad data).
        List<Play> valid = new ArrayList<>(chronologicalPlays.size());
        for (Play play : chronologicalPlays) {
            if (play.airdateMillis <= nowMillis + MAX_FUTURE_SKEW_MS) {
                valid.add(play);
            }
        }
        if (valid.isEmpty()) {
            return new Selection(Status.STALE, null, null, 0L);
        }

        // Allow small future skew tolerance ONLY when unbuffered (audioDelayMillis == 0).
        long cutoff = clampedDelay == 0L ? playheadMillis + MAX_FUTURE_SKEW_MS : playheadMillis;

        int activeIndex = -1;
        for (int i = 0; i < valid.size(); i++) {
            if (valid.get(i).airdateMillis <= cutoff) {
                activeIndex = i;
            } else {
                break;
            }
        }

        if (activeIndex < 0) {
            // Every returned play is still ahead of the listener's audio playhead.
            Play earliest = valid.get(0);
            long transition = earliest.airdateMillis + clampedDelay;
            return new Selection(Status.WAITING_FOR_AUDIO, null, null, transition);
        }

        Play active = valid.get(activeIndex);
        Play next = activeIndex + 1 < valid.size() ? valid.get(activeIndex + 1) : null;
        long nextTransition = next != null ? next.airdateMillis + clampedDelay : 0L;

        if (active.isAirbreak() || !active.isTrackPlay()) {
            return new Selection(Status.AIRBREAK, active, null, nextTransition);
        }

        long maxAge = (valid.size() == 1 && clampedDelay == 0L)
                ? SINGLE_UNBUFFERED_MAX_AGE_MS
                : MAX_TRACK_AGE_MS;
        long ageAtPlayhead = playheadMillis - active.airdateMillis;
        if (ageAtPlayhead > maxAge) {
            return new Selection(Status.STALE, active, null, nextTransition);
        }

        long deadline;
        if (next != null) {
            deadline = Math.max(nowMillis + 1_000L, next.airdateMillis + clampedDelay);
        } else {
            long maxEnd = active.airdateMillis + clampedDelay + maxAge;
            deadline = Math.min(nowMillis + LEASE_STEP_MS, maxEnd);
        }

        DiscoveryTrack track = new DiscoveryTrack(
                active.artist,
                active.song,
                active.airdateMillis,
                false,
                deadline)
                .withAlbum(active.album, active.artworkUrl);

        return new Selection(Status.TRACK, active, track, nextTransition);
    }

    /**
     * Extracts the best direct HTTPS cover art URL from a KEXP play object.
     *
     * <p>KEXP v2 returns direct HTTPS image URLs on {@code *.archive.org} in
     * {@code image_uri} and {@code thumbnail_uri}. Using {@code image_uri}
     * directly avoids 307 redirects from {@code coverartarchive.org}.</p>
     */
    static String extractArtwork(JSONObject row, String album) {
        String image = sanitizeImageUrl(DiscoveryParsers.text(row, "image_uri"));
        if (!image.isEmpty()) {
            return image;
        }
        String thumbnail = sanitizeImageUrl(DiscoveryParsers.text(row, "thumbnail_uri"));
        if (!thumbnail.isEmpty()) {
            return thumbnail;
        }
        if (album.trim().isEmpty()) {
            return "";
        }
        String groupId = DiscoveryParsers.text(row, "release_group_id").trim();
        if (groupId.matches(UUID_PATTERN)) {
            return "https://coverartarchive.org/release-group/" + groupId + "/front-500";
        }
        return "";
    }

    private static String sanitizeImageUrl(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || TrackMetadataSearcher.isPlaceholder(trimmed)) {
            return "";
        }
        HttpUrl parsed = HttpUrl.parse(trimmed);
        if (parsed == null || !parsed.isHttps()
                || !parsed.username().isEmpty() || !parsed.password().isEmpty()
                || !DiscoverySecurity.allowedHost(parsed)) {
            return "";
        }
        return parsed.toString();
    }
}
