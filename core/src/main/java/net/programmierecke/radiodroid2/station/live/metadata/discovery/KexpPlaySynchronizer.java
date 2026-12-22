/*
 * Ported from RadioDroid (radiodroid-modern)
 * station/live/metadata/discovery/KexpPlaySynchronizer.java (KEXP 5-play fix,
 * uncommitted working tree of 2026-12-21).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the effective delay clamps a libVLC-sized player buffer
 * instead of ExoPlayer's; the monotonic rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.util.Collections;
import java.util.List;

/**
 * Stateful, monotonic synchronizer that aligns KEXP's play timeline with the
 * listener's actual buffered audio and prevents jumping titles, backward
 * regressions, duplicate emissions and stale tracks.
 *
 * <p>Guarantees:</p>
 * <ul>
 *   <li><strong>Buffer synchronization:</strong> Evaluates KEXP's 5-play timeline at
 *       {@code now - (bufferedAudioMillis + streamLatencyMillis)} so titles change when the
 *       audio actually reaches the listener's ears.</li>
 *   <li><strong>Monotonic progression (no jumping backwards):</strong> Once a play with
 *       {@code (airdate, playId)} has been emitted, buffer-fill jitter cannot regress the
 *       display or scrobbler back to an earlier song.</li>
 *   <li><strong>Exact transition scheduling:</strong> Computes when an already-fetched next
 *       play will cross the playhead so updates fire on time without waiting for the next
 *       HTTP poll.</li>
 *   <li><strong>Clean airbreak handling:</strong> Transitions to a cleared track on
 *       airbreaks without marking the KEXP API as failed.</li>
 * </ul>
 *
 * <p>Plain Java so every edge case is unit-testable.</p>
 */
public final class KexpPlaySynchronizer {

    /**
     * Typical broadcast + StreamGuys AAC/MP3 CDN transport latency behind KEXP's studio log.
     * Added on top of the player's live buffered position.
     */
    public static final long DEFAULT_STREAM_LATENCY_MS = 15_000L;

    /** Maximum player buffer delay considered (libVLC network caching is far below this). */
    public static final long MAX_PLAYER_BUFFER_MS = 90_000L;

    /** Normal KEXP API polling interval in milliseconds. */
    public static final long POLL_INTERVAL_MS = 20_000L;

    private final long streamLatencyMillis;

    private List<KexpPlayTimeline.Play> cachedPlays = Collections.emptyList();
    private long lastEmittedAirdateMillis = 0L;
    private long lastEmittedPlayId = 0L;
    private KexpPlayTimeline.Play lastEmittedPlay = null;
    private boolean lastEmittedAirbreak = false;

    public KexpPlaySynchronizer() {
        this(DEFAULT_STREAM_LATENCY_MS);
    }

    public KexpPlaySynchronizer(long streamLatencyMillis) {
        this.streamLatencyMillis = Math.max(0L, streamLatencyMillis);
    }

    /** Resets all state when switching stations or stopping playback. */
    public synchronized void reset() {
        cachedPlays = Collections.emptyList();
        lastEmittedAirdateMillis = 0L;
        lastEmittedPlayId = 0L;
        lastEmittedPlay = null;
        lastEmittedAirbreak = false;
    }

    /**
     * Ingests a freshly fetched list of chronological KEXP plays and evaluates the
     * play active at the listener's buffered audio playhead.
     */
    public synchronized KexpPlayTimeline.Selection ingest(List<KexpPlayTimeline.Play> plays,
                                                          long nowMillis,
                                                          long playerBufferedMillis) {
        if (plays != null && !plays.isEmpty()) {
            this.cachedPlays = plays;
        }
        return evaluate(nowMillis, playerBufferedMillis);
    }

    /**
     * Re-evaluates the cached KEXP timeline at {@code nowMillis} without a network call.
     */
    public synchronized KexpPlayTimeline.Selection evaluate(long nowMillis, long playerBufferedMillis) {
        long effectiveDelay = effectiveDelayMillis(playerBufferedMillis);
        KexpPlayTimeline.Selection raw = KexpPlayTimeline.selectAt(cachedPlays, nowMillis, effectiveDelay);

        // Monotonic anti-jump guard: if the buffer estimate shrank right after a
        // transition, never regress backwards to an older play we already moved past.
        if (raw.activePlay != null && isRegression(raw.activePlay)) {
            if (lastEmittedAirbreak) {
                return new KexpPlayTimeline.Selection(
                        KexpPlayTimeline.Status.AIRBREAK, lastEmittedPlay, null, raw.nextTransitionMillis);
            }
            if (lastEmittedPlay != null && lastEmittedPlay.isTrackPlay()) {
                long playheadMillis = nowMillis - effectiveDelay;
                long age = playheadMillis - lastEmittedPlay.airdateMillis;
                if (age <= KexpPlayTimeline.MAX_TRACK_AGE_MS) {
                    long deadline = Math.min(nowMillis + 60_000L,
                            lastEmittedPlay.airdateMillis + effectiveDelay + KexpPlayTimeline.MAX_TRACK_AGE_MS);
                    DiscoveryTrack held = new DiscoveryTrack(
                            lastEmittedPlay.artist,
                            lastEmittedPlay.song,
                            lastEmittedPlay.airdateMillis,
                            false,
                            deadline)
                            .withAlbum(lastEmittedPlay.album, lastEmittedPlay.artworkUrl);
                    return new KexpPlayTimeline.Selection(
                            KexpPlayTimeline.Status.TRACK, lastEmittedPlay, held, raw.nextTransitionMillis);
                }
            }
        }

        // Also guard against WAITING_FOR_AUDIO regressing an already-emitted track.
        if (raw.status == KexpPlayTimeline.Status.WAITING_FOR_AUDIO && lastEmittedPlay != null) {
            if (lastEmittedAirbreak) {
                return new KexpPlayTimeline.Selection(
                        KexpPlayTimeline.Status.AIRBREAK, lastEmittedPlay, null, raw.nextTransitionMillis);
            }
            long playheadMillis = nowMillis - effectiveDelay;
            if (playheadMillis - lastEmittedPlay.airdateMillis <= KexpPlayTimeline.MAX_TRACK_AGE_MS
                    && lastEmittedPlay.isTrackPlay()) {
                long deadline = Math.min(nowMillis + 60_000L,
                        lastEmittedPlay.airdateMillis + effectiveDelay + KexpPlayTimeline.MAX_TRACK_AGE_MS);
                DiscoveryTrack held = new DiscoveryTrack(
                        lastEmittedPlay.artist,
                        lastEmittedPlay.song,
                        lastEmittedPlay.airdateMillis,
                        false,
                        deadline)
                        .withAlbum(lastEmittedPlay.album, lastEmittedPlay.artworkUrl);
                return new KexpPlayTimeline.Selection(
                        KexpPlayTimeline.Status.TRACK, lastEmittedPlay, held, raw.nextTransitionMillis);
            }
        }

        if (raw.status == KexpPlayTimeline.Status.TRACK && raw.activePlay != null) {
            recordWatermark(raw.activePlay, false);
        } else if (raw.status == KexpPlayTimeline.Status.AIRBREAK && raw.activePlay != null) {
            recordWatermark(raw.activePlay, true);
        }

        return raw;
    }

    /**
     * Computes how many milliseconds until the next local timeline transition or HTTP poll.
     */
    public synchronized long nextCheckDelayMillis(KexpPlayTimeline.Selection selection,
                                                   long nowMillis) {
        long delay = POLL_INTERVAL_MS;
        if (selection != null && selection.nextTransitionMillis > nowMillis) {
            long untilTransition = selection.nextTransitionMillis - nowMillis + 250L;
            if (untilTransition < delay) {
                delay = Math.max(1_000L, untilTransition);
            }
        }
        return delay;
    }

    public long effectiveDelayMillis(long playerBufferedMillis) {
        long clampedBuffer = Math.max(0L, Math.min(MAX_PLAYER_BUFFER_MS, playerBufferedMillis));
        return clampedBuffer + streamLatencyMillis;
    }

    private boolean isRegression(KexpPlayTimeline.Play candidate) {
        if (lastEmittedAirdateMillis <= 0L) {
            return false;
        }
        if (candidate.airdateMillis < lastEmittedAirdateMillis) {
            return true;
        }
        return candidate.airdateMillis == lastEmittedAirdateMillis
                && candidate.id > 0L && lastEmittedPlayId > 0L
                && candidate.id < lastEmittedPlayId;
    }

    private void recordWatermark(KexpPlayTimeline.Play play, boolean isAirbreak) {
        if (play.airdateMillis > lastEmittedAirdateMillis
                || (play.airdateMillis == lastEmittedAirdateMillis && play.id >= lastEmittedPlayId)) {
            lastEmittedAirdateMillis = play.airdateMillis;
            if (play.id > 0L) {
                lastEmittedPlayId = play.id;
            }
            lastEmittedPlay = play;
            lastEmittedAirbreak = isAirbreak;
        }
    }
}
