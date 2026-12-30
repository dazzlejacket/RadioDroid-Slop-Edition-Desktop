/*
 * Ported from RadioDroid (radiodroid-modern) players/exoplayer/PlaybackStallDetector.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the pure logic is kept verbatim; VLC network and decode
 * counters supply the byte and playback-position signals on the desktop.
 */
package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * Detects a stream that stopped delivering audio while the player still
 * believes that it is playing.
 *
 * <p>A radio stream can die without the connection being closed. The server
 * keeps the socket open, but no further bytes arrive, so the player stays in
 * the "ready" state and the user hears silence. Such a stream is not
 * reported as an error by the player, so without this detector the playback
 * would sit there silently forever.</p>
 *
 * <p>The detector watches two independent signals: bytes arriving from the
 * network and the playback position moving forward. A stream is considered
 * stalled when neither of them moved for longer than the configured
 * threshold.</p>
 *
 * <p>The class is pure Java without any Android dependency, so the
 * thresholds can be checked in a unit test.</p>
 */
public final class PlaybackStallDetector {

    /** The default time without any progress before the stream counts as stalled. */
    public static final long DEFAULT_STALL_THRESHOLD_MILLIS = 15_000L;

    /**
     * The time the detector ignores a stream after it started.
     *
     * <p>A stream that is still starting up has not delivered audio yet, and
     * that is not a stall.</p>
     */
    public static final long DEFAULT_STARTUP_GRACE_MILLIS = 20_000L;

    private final long stallThresholdMillis;
    private final long startupGraceMillis;

    private long lastBytesAtMillis = -1;
    private long lastPositionAtMillis = -1;
    private long lastPositionValue = -1;
    private long startedAtMillis = -1;
    private boolean running;

    public PlaybackStallDetector() {
        this(DEFAULT_STALL_THRESHOLD_MILLIS, DEFAULT_STARTUP_GRACE_MILLIS);
    }

    public PlaybackStallDetector(long stallThresholdMillis, long startupGraceMillis) {
        this.stallThresholdMillis = Math.max(1000, stallThresholdMillis);
        this.startupGraceMillis = Math.max(0, startupGraceMillis);
    }

    /** A new stream is starting. */
    public synchronized void onStreamStarted(long nowMillis) {
        startedAtMillis = nowMillis;
        lastBytesAtMillis = -1;
        lastPositionAtMillis = -1;
        lastPositionValue = -1;
        running = true;
    }

    /** The playback was paused, so a quiet stream is expected. */
    public synchronized void onPlaybackPaused() {
        running = false;
    }

    /** The playback continues where it left off. */
    public synchronized void onPlaybackResumed(long nowMillis) {
        running = true;
        lastBytesAtMillis = nowMillis;
        lastPositionAtMillis = nowMillis;
    }

    /** Bytes arrived from the stream. */
    public synchronized void onBytesRead(long nowMillis) {
        lastBytesAtMillis = nowMillis;
    }

    /**
     * The playback position was polled.
     *
     * @param positionMillis the current position of the player.
     */
    public synchronized void onPositionChanged(long nowMillis, long positionMillis) {
        if (lastPositionValue < 0 || positionMillis != lastPositionValue) {
            lastPositionValue = positionMillis;
            lastPositionAtMillis = nowMillis;
        }
    }

    /**
     * Whether the stream is stalled.
     *
     * @param nowMillis the current time.
     * @return true when the stream did not deliver anything for longer than
     *         the threshold.
     */
    public synchronized boolean isStalled(long nowMillis) {
        if (!running) {
            return false;
        }
        if (startedAtMillis >= 0 && nowMillis - startedAtMillis < startupGraceMillis) {
            // The stream is still starting up.
            return false;
        }

        long lastProgress = Math.max(lastBytesAtMillis, lastPositionAtMillis);
        if (lastProgress < 0) {
            // Nothing was received at all since the start. The grace period
            // above covers the beginning, so this means the stream died
            // before it ever produced audio.
            return nowMillis - startedAtMillis >= stallThresholdMillis;
        }

        return nowMillis - lastProgress >= stallThresholdMillis;
    }

    /** How long the stream has been silent, in milliseconds. */
    public synchronized long getStalledForMillis(long nowMillis) {
        long lastProgress = Math.max(lastBytesAtMillis, lastPositionAtMillis);
        if (lastProgress < 0) {
            if (startedAtMillis < 0) {
                return 0;
            }
            return Math.max(0, nowMillis - startedAtMillis);
        }
        return Math.max(0, nowMillis - lastProgress);
    }

    /** Forgets everything, so the next stream starts from scratch. */
    public synchronized void reset() {
        lastBytesAtMillis = -1;
        lastPositionAtMillis = -1;
        lastPositionValue = -1;
        startedAtMillis = -1;
        running = false;
    }
}
