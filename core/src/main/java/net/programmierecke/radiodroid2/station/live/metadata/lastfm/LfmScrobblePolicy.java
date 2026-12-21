/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/lastfm/LfmScrobblePolicy.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.lastfm;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The rules that decide when a track may be scrobbled to Last.fm.
 *
 * <p>The class is the heart of the scrobbling and it is deliberately free of
 * Android and of network access, so that every rule can be unit tested:</p>
 *
 * <ul>
 *   <li>A track is only scrobbled when it was really heard. The time that
 *       the player was actually playing is counted, and the time that the
 *       player was paused does not count.</li>
 *   <li>A track is only scrobbled once. A reconnect or a pause does not
 *       produce a second scrobble.</li>
 *   <li>A track without an artist or without a title is never scrobbled.
 *       Guessing would put wrong entries into the profile of the user.</li>
 *   <li>The minimum listening time is configurable, because a radio station
 *       that reports the same track every few minutes should not flood the
 *       profile.</li>
 * </ul>
 */
public final class LfmScrobblePolicy {

    /** The default minimum time that a track must have been heard. */
    public static final int DEFAULT_MINIMUM_LISTENING_SECONDS = 30;

    /** How many tracks are remembered as "already scrobbled". */
    private static final int MAX_REMEMBERED_TRACKS = 200;

    /** The outcome of the evaluation of the policy. */
    public enum Decision {
        /** Nothing to do. */
        NONE,
        /** The station did not report an artist or a title. */
        NO_METADATA,
        /** The track was not heard long enough. */
        NOT_LISTENED_LONG_ENOUGH,
        /** The track was scrobbled already. */
        ALREADY_SCROBBLED,
        /** The track may be scrobbled now. */
        READY
    }

    private final int minimumListeningSeconds;
    private final Set<String> scrobbledTracks = new LinkedHashSet<>();

    private String currentArtist = "";
    private String currentTitle = "";
    private String broadcastId = "";
    private long listeningMillis = 0;
    private long lastTickMillis = 0;
    private boolean playing = false;

    public LfmScrobblePolicy() {
        this(DEFAULT_MINIMUM_LISTENING_SECONDS);
    }

    public LfmScrobblePolicy(int minimumListeningSeconds) {
        this.minimumListeningSeconds = Math.max(1, minimumListeningSeconds);
    }

    /** The minimum time that a track must have been heard, in seconds. */
    public int getMinimumListeningSeconds() {
        return minimumListeningSeconds;
    }

    /**
     * The track that is playing right now.
     *
     * @param artist    the artist as reported by the station.
     * @param title     the track title as reported by the station.
     * @param nowMillis the current time.
     */
    public void onTrackChanged(@Nullable String artist, @Nullable String title, long nowMillis) {
        onTrackChanged(artist, title, "", nowMillis);
    }

    public void onTrackChanged(@Nullable String artist, @Nullable String title,
                               @NotNull String broadcast, long nowMillis) {
        accumulate(nowMillis);

        String newArtist = artist == null ? "" : artist.trim();
        String newTitle = title == null ? "" : title.trim();

        // A reconnect reports the same track again. In that case the time
        // that was already heard has to be kept, otherwise the track would
        // never reach the minimum.
        if (broadcast.equals(broadcastId) && key(newArtist, newTitle).equals(key(currentArtist, currentTitle))) {
            return;
        }

        currentArtist = newArtist;
        currentTitle = newTitle;
        broadcastId = broadcast;
        listeningMillis = 0;
    }

    /**
     * The playback state changed.
     *
     * @param playing   true while the player is playing.
     * @param nowMillis the current time.
     */
    public void onPlaybackChanged(boolean playing, long nowMillis) {
        accumulate(nowMillis);
        this.playing = playing;
    }

    /**
     * Decides whether the current track may be scrobbled.
     */
    @NotNull
    public Decision evaluate() {
        if (currentArtist.isEmpty() || currentTitle.isEmpty()) {
            return Decision.NO_METADATA;
        }
        if (scrobbledTracks.contains(currentKey())) {
            return Decision.ALREADY_SCROBBLED;
        }
        if (listeningMillis < minimumListeningSeconds * 1000L) {
            return Decision.NOT_LISTENED_LONG_ENOUGH;
        }
        return Decision.READY;
    }

    /**
     * Evaluates the policy at a known moment. While the player stays playing,
     * the time since the last check is accumulated here, so continuous
     * playback reaches the minimum listening time without a pause/resume.
     */
    @NotNull
    public Decision evaluate(long nowMillis) {
        accumulate(nowMillis);
        return evaluate();
    }

    /**
     * Records that the current track was scrobbled.
     */
    public void markScrobbled() {
        if (currentArtist.isEmpty() || currentTitle.isEmpty()) {
            return;
        }
        String key = currentKey();
        scrobbledTracks.add(key);
        while (scrobbledTracks.size() > MAX_REMEMBERED_TRACKS) {
            String oldest = scrobbledTracks.iterator().next();
            scrobbledTracks.remove(oldest);
        }
    }

    /** The artist of the track that is playing. */
    @NotNull
    public String getCurrentArtist() {
        return currentArtist;
    }

    /** The title of the track that is playing. */
    @NotNull
    public String getCurrentTitle() {
        return currentTitle;
    }

    /** The time that the current track was heard, in seconds. */
    public long getListenedSeconds() {
        return listeningMillis / 1000L;
    }

    /** Forgets the track that is playing. */
    public void reset() {
        currentArtist = "";
        currentTitle = "";
        broadcastId = "";
        listeningMillis = 0;
        playing = false;
    }

    /**
     * Adds the time that passed since the last tick, but only while the
     * player was playing.
     */
    private void accumulate(long nowMillis) {
        if (playing && lastTickMillis > 0 && nowMillis > lastTickMillis) {
            listeningMillis += nowMillis - lastTickMillis;
        }
        lastTickMillis = nowMillis;
    }

    /**
     * The key of a track, so that the same track is only scrobbled once.
     */
    @NotNull
    private String currentKey() {
        return broadcastId + '\u0000' + key(currentArtist, currentTitle);
    }

    private static String key(@NotNull String artist, @NotNull String title) {
        return artist.toLowerCase(Locale.US) + "|" + title.toLowerCase(Locale.US);
    }
}
