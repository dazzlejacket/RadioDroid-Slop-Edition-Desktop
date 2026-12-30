package net.programmierecke.radiodroid2.desktop.core;

/**
 * Decides whether audio is really reaching the output, using libVLC's
 * cumulative audio counters.
 *
 * <p>A live HTTP stream can keep the player in the playing state while its
 * socket is open but no new audio is decoded or played. Treating that state
 * as listening time would count silence toward a scrobble. This class keeps
 * the counter interpretation in one plain Java place: the output counter is
 * authoritative when libVLC reports it, while the decoder counter is only a
 * fallback for outputs that never report played buffers.</p>
 */
public final class AudioOutputActivity {

    /**
     * How long the counters may stand still before playback counts as silent.
     * libVLC reports tens of output buffers per second for a healthy stream,
     * so one missing one-second sample is already a meaningful silence signal.
     */
    public static final long DEFAULT_SILENCE_MILLIS = 1_000L;

    private final long silenceMillis;

    private long startedAtMillis = -1L;
    private long lastDecodedAudio = -1L;
    private long lastAudioBuffersPlayed = -1L;
    private long lastProgressAtMillis = -1L;
    private boolean playedCounterSeen;
    private boolean active;

    public AudioOutputActivity() {
        this(DEFAULT_SILENCE_MILLIS);
    }

    public AudioOutputActivity(long silenceMillis) {
        this.silenceMillis = Math.max(1000L, silenceMillis);
    }

    /** Starts the interpretation for a new media item or a new connection. */
    public synchronized void start(long nowMillis) {
        startedAtMillis = nowMillis;
        lastDecodedAudio = -1L;
        lastAudioBuffersPlayed = -1L;
        lastProgressAtMillis = -1L;
        playedCounterSeen = false;
        active = false;
    }

    /** Playback no longer claims to be audible, for example after pause or stop. */
    public synchronized void pause() {
        active = false;
    }

    /**
     * Records a sample of libVLC's cumulative counters.
     *
     * @param nowMillis          the time of the sample
     * @param decodedAudio       the cumulative number of decoded audio blocks
     * @param audioBuffersPlayed the cumulative number of buffers reaching the output
     * @return whether audio currently counts as audible
     */
    public synchronized boolean sample(long nowMillis, long decodedAudio, long audioBuffersPlayed) {
        if (startedAtMillis < 0L) {
            start(nowMillis);
        }

        boolean progress = false;
        if (lastAudioBuffersPlayed < 0L || lastDecodedAudio < 0L) {
            // A positive output counter in the first sample proves that the
            // output has started. A positive decoder counter alone does not:
            // libVLC decodes some audio while prerolling even when the stream
            // then freezes before the listener hears anything.
            progress = audioBuffersPlayed > 0L;
        } else if (audioBuffersPlayed > lastAudioBuffersPlayed) {
            progress = true;
        } else if (!playedCounterSeen && decodedAudio > lastDecodedAudio) {
            // Some output implementations never report played buffers. The
            // decoder counter is the only remaining audible-progress signal
            // there, but it is not used once a real output counter exists:
            // decoding ahead must not count as listening when the output is
            // stuck.
            progress = true;
        }

        if (audioBuffersPlayed > 0L) {
            playedCounterSeen = true;
        }

        // libVLC's counters are cumulative. A decrease means that the media
        // object was replaced underneath us; treat it as a new baseline, not
        // as forward progress.
        boolean countersReset = lastDecodedAudio >= 0L && decodedAudio < lastDecodedAudio
                || lastAudioBuffersPlayed >= 0L && audioBuffersPlayed < lastAudioBuffersPlayed;
        lastDecodedAudio = decodedAudio;
        lastAudioBuffersPlayed = audioBuffersPlayed;

        if (progress && !countersReset) {
            lastProgressAtMillis = nowMillis;
            active = true;
        } else if (active && lastProgressAtMillis >= 0L
                && nowMillis - lastProgressAtMillis >= silenceMillis) {
            active = false;
        }
        return active;
    }

    /** Whether audio currently counts as audible. */
    public synchronized boolean isActive(long nowMillis) {
        if (active && lastProgressAtMillis >= 0L
                && nowMillis - lastProgressAtMillis >= silenceMillis) {
            active = false;
        }
        return active;
    }

    /** Whether the output counter has ever been reported by this media. */
    public synchronized boolean hasPlayedCounter() {
        return playedCounterSeen;
    }
}
