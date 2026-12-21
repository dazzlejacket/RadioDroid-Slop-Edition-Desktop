/*
 * Ported from RadioDroid (radiodroid-modern) players/exoplayer/RetryPolicy.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.players.exoplayer;

/**
 * The retry policy of the playback.
 *
 * <p>A stream that dies must not be retried for ever, and it must not be
 * retried in a tight loop either. The policy therefore grows the delay
 * between the attempts and stops after a bounded number of attempts.</p>
 *
 * <p>The class is pure, so the delays can be checked in a unit test instead
 * of being discovered on a flaky network.</p>
 */
public final class RetryPolicy {

    /** The default number of attempts before the playback gives up. */
    public static final int DEFAULT_MAX_ATTEMPTS = 5;

    /** The default delay after the first failed attempt, in milliseconds. */
    public static final long DEFAULT_BASE_DELAY_MILLIS = 1000L;

    /** The longest delay between two attempts, in milliseconds. */
    public static final long DEFAULT_MAX_DELAY_MILLIS = 30_000L;

    /**
     * The delay before the first periodic attempt, in milliseconds.
     *
     * <p>The normal attempts are quick: the stream is opened again after a
     * second, after two seconds and so on. When they are used up, the
     * stream is not abandoned. It is tried again once a minute, so that a
     * station which comes back is picked up again - and the server of the
     * station is asked only once a minute, which is no hammering.</p>
     */
    public static final long DEFAULT_PERIODIC_DELAY_MILLIS = 60_000L;

    /**
     * The longest delay between two periodic attempts, in milliseconds.
     *
     * <p>The delay of the periodic attempts doubles with every attempt, so
     * a station that stays down is asked less and less often.</p>
     */
    public static final long DEFAULT_MAX_PERIODIC_DELAY_MILLIS = 15 * 60_000L;

    private final int maxAttempts;
    private final long baseDelayMillis;
    private final long maxDelayMillis;
    private final long periodicDelayMillis;
    private final long maxPeriodicDelayMillis;

    public RetryPolicy() {
        this(DEFAULT_MAX_ATTEMPTS, DEFAULT_BASE_DELAY_MILLIS, DEFAULT_MAX_DELAY_MILLIS);
    }

    public RetryPolicy(int maxAttempts, long baseDelayMillis, long maxDelayMillis) {
        this(maxAttempts, baseDelayMillis, maxDelayMillis,
                DEFAULT_PERIODIC_DELAY_MILLIS, DEFAULT_MAX_PERIODIC_DELAY_MILLIS);
    }

    public RetryPolicy(int maxAttempts, long baseDelayMillis, long maxDelayMillis,
                       long periodicDelayMillis, long maxPeriodicDelayMillis) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.baseDelayMillis = Math.max(0, baseDelayMillis);
        this.maxDelayMillis = Math.max(1, maxDelayMillis);
        this.periodicDelayMillis = Math.max(1, periodicDelayMillis);
        this.maxPeriodicDelayMillis = Math.max(this.periodicDelayMillis, maxPeriodicDelayMillis);
    }

    /** The number of attempts before the playback gives up. */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * True while another attempt is allowed.
     *
     * @param attempt the number of the attempt that just failed, starting
     *                at 0.
     */
    public boolean shouldRetry(int attempt) {
        return attempt + 1 < maxAttempts;
    }

    /**
     * Whether the attempt is a periodic one, that is one that is made after
     * the normal attempts were used up.
     *
     * @param attempt the number of the attempt that just failed, starting
     *                at 0.
     */
    public boolean isPeriodicAttempt(int attempt) {
        return attempt >= maxAttempts - 1;
    }

    /**
     * The delay before a periodic attempt.
     *
     * <p>The delay starts at the periodic delay and doubles with every
     * further attempt, until it reaches the maximum. A station that stays
     * down is therefore asked less and less often, so that the server of
     * the station is not hammered.</p>
     *
     * @param attempt the number of the attempt that just failed, starting
     *                at 0.
     */
    public long delayForPeriodicAttempt(int attempt) {
        int over = attempt - (maxAttempts - 1);
        if (over <= 0) {
            return periodicDelayMillis;
        }
        // Shift instead of Math.pow, so that a large attempt number cannot
        // overflow into a negative delay.
        int shift = Math.min(over, 30);
        long delay = periodicDelayMillis << shift;
        if (delay < 0 || delay > maxPeriodicDelayMillis) {
            return maxPeriodicDelayMillis;
        }
        return delay;
    }

    /** The delay before the first periodic attempt. */
    public long getPeriodicDelayMillis() {
        return periodicDelayMillis;
    }

    /** The longest delay between two periodic attempts. */
    public long getMaxPeriodicDelayMillis() {
        return maxPeriodicDelayMillis;
    }

    /**
     * The delay before the next attempt.
     *
     * <p>The delay doubles with every attempt and never grows beyond the
     * maximum, so a broken stream cannot keep the radio busy.</p>
     *
     * @param attempt the number of the attempt that just failed, starting
     *                at 0.
     */
    public long delayForAttempt(int attempt) {
        if (attempt < 0) {
            attempt = 0;
        }
        if (baseDelayMillis == 0) {
            return 0;
        }
        // Shift instead of Math.pow, so that a large attempt number cannot
        // overflow into a negative delay.
        int shift = Math.min(attempt, 30);
        long delay = baseDelayMillis << shift;
        if (delay < 0 || delay > maxDelayMillis) {
            return maxDelayMillis;
        }
        return delay;
    }
}
