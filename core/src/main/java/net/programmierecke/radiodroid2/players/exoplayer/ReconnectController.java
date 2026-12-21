/*
 * Ported from RadioDroid (radiodroid-modern) players/exoplayer/ReconnectController.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * The single authority that decides whether a broken stream is retried.
 *
 * <p>Before this class existed the playback had three independent places that
 * could try to rescue a dead stream: the Media3 load error policy, the
 * "stop after the network did not come back" watchdog and the network
 * monitor callback. They each had their own budget, so a stream could be
 * stopped by one of them while another one was still retrying it.</p>
 *
 * <p>Now every retry decision goes through this class. It keeps the state
 * that matters for the decision (is the user still listening, is the network
 * up, how many attempts are left) and answers with a single
 * {@link Decision}. The delays come from the {@link RetryPolicy}, so the
 * backoff is bounded and grows with every attempt.</p>
 *
 * <p>The class is pure Java without any Android dependency, so the behaviour
 * can be checked in a unit test instead of being discovered on a flaky
 * network.</p>
 */
public final class ReconnectController {

    /** What the playback should do after a stream failure. */
    public enum Decision {
        /** Open the stream again after {@link #getDelayMillis()}. */
        RECONNECT,
        /**
         * The normal attempts are used up. The stream is not abandoned, but
         * it is tried again only after a long delay, so that a station which
         * comes back is picked up again and the server of the station is not
         * hammered.
         */
        RETRY_PERIODIC,
        /**
         * There is no network, so the attempt waits for the network to come
         * back. The attempt budget is not touched by such a failure.
         */
        WAIT_FOR_NETWORK,
        /**
         * The user paused or stopped the playback, so the failure is not
         * ours to fix.
         */
        IGNORE
    }

    private RetryPolicy policy;

    private static final long STABLE_PLAYBACK_MS = 30_000;
    private long stableSince = -1;
    private int attempt;
    private boolean pausedByUser;
    private boolean stoppedByUser;

    public ReconnectController(RetryPolicy policy) {
        this.policy = (policy != null) ? policy : new RetryPolicy();
    }

    /**
     * Replaces the policy, so that the settings of the user shape the backoff.
     *
     * @param policy the new policy. A null value keeps the current one.
     */
    public void setPolicy(RetryPolicy policy) {
        if (policy != null) {
            this.policy = policy;
        }
    }

    /** A fresh stream is starting, so the attempt budget is restored. */
    public void onPlaybackStarted() {
        onAudioInterrupted();
        attempt = 0;
        pausedByUser = false;
        stoppedByUser = false;
    }

    /** The user paused the playback, so a failure must not undo that. */
    public void onUserPaused() {
        pausedByUser = true;
    }

    /** The user resumed the playback, so a failure may be retried again. */
    public void onUserResumed() {
        pausedByUser = false;
    }

    /** The user stopped the playback, so nothing may restart it. */
    public void onUserStopped() {
        stoppedByUser = true;
        pausedByUser = true;
    }

    /**
     * The network came back. The stream that failed because of the missing
     * network gets a fresh attempt budget, because the stream itself was
     * probably fine.
     */
    public void onNetworkRestored() {
        attempt = 0;
    }

    /**
     * The user asked for a manual reconnect. The budget is restored, so a
     * manual retry always gets a fair chance even after the automatic
     * attempts were used up.
     */
    public void onManualReconnectRequested() {
        attempt = 0;
        pausedByUser = false;
        stoppedByUser = false;
    }

    /** Restore the existing budget after sustained audible playback. */
    public void onAudioProgress(long elapsedRealtime) {
        if (stableSince < 0) stableSince = elapsedRealtime;
        if (elapsedRealtime - stableSince >= STABLE_PLAYBACK_MS) attempt = 0;
    }

    public void onAudioInterrupted() {
        stableSince = -1;
    }

    /**
     * A stream failure has to be handled.
     *
     * @param networkAvailable whether the device currently has a network
     *                         connection.
     * @return what the playback should do.
     */
    public Decision onStreamFailure(boolean networkAvailable) {
        onAudioInterrupted();
        if (stoppedByUser || pausedByUser) {
            return Decision.IGNORE;
        }

        if (!networkAvailable) {
            // An offline failure says nothing about the stream, so it must
            // not burn an attempt. The stream is retried as soon as the
            // network is back.
            return Decision.WAIT_FOR_NETWORK;
        }

        int failedAttempt = attempt;
        attempt++;
        if (policy.shouldRetry(failedAttempt)) {
            return Decision.RECONNECT;
        }
        // The normal attempts are used up. The stream is not abandoned: it is
        // tried again later, with a delay that grows, so that a station that
        // comes back is picked up again and the server of the station is not
        // hammered.
        return Decision.RETRY_PERIODIC;
    }

    /**
     * The delay before the next attempt.
     *
     * @return the delay in milliseconds, or 0 when there is nothing to wait
     *         for.
     */
    public long getDelayMillis() {
        if (attempt <= 0) {
            return 0;
        }
        int index = attempt - 1;
        if (policy.isPeriodicAttempt(index)) {
            return policy.delayForPeriodicAttempt(index);
        }
        return policy.delayForAttempt(index);
    }

    /**
     * Whether the normal attempts are used up and the stream is only tried
     * again after a long delay.
     */
    public boolean isInPeriodicPhase() {
        return attempt > 0 && policy.isPeriodicAttempt(attempt - 1);
    }

    /** The number of attempts that were made since the stream started. */
    public int getAttempt() {
        return attempt;
    }

    /** The number of attempts that are allowed in total. */
    public int getMaxAttempts() {
        return policy.getMaxAttempts();
    }

    /** Whether the user asked for the playback to stop or pause. */
    public boolean isPausedByUser() {
        return pausedByUser || stoppedByUser;
    }

    /** The policy that produces the delays. */
    public RetryPolicy getPolicy() {
        return policy;
    }
}
