/*
 * Ported from RadioDroid (radiodroid-modern) radiobrowser/MirrorCircuit.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.radiobrowser;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The memory of the mirrors of the radio browser that did not answer.
 *
 * <p>The directory of the radio browser is a free service of other people. It
 * may be down, or its host may be blocked on the way of the user, or the
 * network of the user may be gone. A mirror that did not answer must not be
 * asked again and again: every question of the app would pay the whole timeout
 * of the network again, and a list of stations is asked for up to a hundred
 * times in a row when a playlist is imported.</p>
 *
 * <p>This class remembers for every mirror how often it failed in a row and
 * how long it is to be left alone. The pause grows with every failure, so a
 * mirror that stays broken is asked less and less often, and a mirror that
 * comes back is picked up again after the pause is over.</p>
 *
 * <p>The class is pure Java without any Android dependency, so the rules can
 * be checked in a unit test instead of being discovered on a broken
 * network.</p>
 */
public final class MirrorCircuit {

    /** How many failures in a row let the app believe that a mirror is broken. */
    public static final int DEFAULT_FAILURE_THRESHOLD = 2;

    /** How long a broken mirror is left alone after it was opened the first time. */
    public static final long DEFAULT_BASE_COOLDOWN_MILLIS = 30_000L;

    /** The longest pause between two questions of the same mirror. */
    public static final long DEFAULT_MAX_COOLDOWN_MILLIS = 15L * 60L * 1000L;

    /** How often every mirror failed in a row. */
    private final Map<String, Integer> failures = new HashMap<>();

    /** The moment until which every mirror is to be left alone. */
    private final Map<String, Long> openUntil = new HashMap<>();

    private final int failureThreshold;
    private final long baseCooldownMillis;
    private final long maxCooldownMillis;

    public MirrorCircuit() {
        this(DEFAULT_FAILURE_THRESHOLD, DEFAULT_BASE_COOLDOWN_MILLIS,
                DEFAULT_MAX_COOLDOWN_MILLIS);
    }

    /**
     * @param failureThreshold    how many failures in a row open a mirror
     * @param baseCooldownMillis  the pause after the first opening
     * @param maxCooldownMillis   the longest pause between two questions
     */
    public MirrorCircuit(int failureThreshold, long baseCooldownMillis,
                         long maxCooldownMillis) {
        this.failureThreshold = Math.max(1, failureThreshold);
        this.baseCooldownMillis = Math.max(0L, baseCooldownMillis);
        this.maxCooldownMillis = Math.max(this.baseCooldownMillis, maxCooldownMillis);
    }

    /**
     * May the mirror be asked now?
     *
     * @param mirror the host name of the mirror.
     * @param now    the time of the app in milliseconds.
     * @return true when the mirror may be asked.
     */
    public synchronized boolean allows(@NotNull String mirror, long now) {
        Long until = openUntil.get(mirror);
        return until == null || now >= until;
    }

    /**
     * The mirror answered, so it is healthy again.
     *
     * @param mirror the host name of the mirror.
     * @param now    the time of the app in milliseconds.
     */
    public synchronized void onSuccess(@NotNull String mirror, long now) {
        failures.remove(mirror);
        openUntil.remove(mirror);
    }

    /**
     * The mirror did not answer.
     *
     * <p>The pause grows with every failure in a row, so a mirror that stays
     * broken is asked less and less often.</p>
     *
     * @param mirror the host name of the mirror.
     * @param now    the time of the app in milliseconds.
     */
    public synchronized void onFailure(@NotNull String mirror, long now) {
        int count = failureCount(mirror) + 1;
        failures.put(mirror, count);
        if (count < failureThreshold) {
            return;
        }
        openUntil.put(mirror, now + cooldownFor(count));
    }

    /**
     * How long a mirror is to be left alone after it failed so often.
     *
     * @param failuresInARow how often the mirror failed in a row.
     * @return the pause in milliseconds.
     */
    public synchronized long cooldownFor(int failuresInARow) {
        int steps = failuresInARow - failureThreshold;
        long cooldown = baseCooldownMillis;
        for (int i = 0; i < steps; i++) {
            if (cooldown >= maxCooldownMillis) {
                break;
            }
            if (cooldown > maxCooldownMillis / 2) {
                cooldown = maxCooldownMillis;
            } else {
                cooldown = cooldown * 2;
            }
        }
        return Math.min(cooldown, maxCooldownMillis);
    }

    /**
     * How often the mirror failed in a row.
     *
     * @param mirror the host name of the mirror.
     * @return the number of the failures.
     */
    public synchronized int failureCount(@NotNull String mirror) {
        Integer count = failures.get(mirror);
        return count == null ? 0 : count;
    }

    /**
     * The moment until which the mirror is to be left alone.
     *
     * @param mirror the host name of the mirror.
     * @return the moment, or 0 when the mirror is healthy.
     */
    public synchronized long openUntil(@NotNull String mirror) {
        Long until = openUntil.get(mirror);
        return until == null ? 0L : until;
    }

    /**
     * The mirrors in the order they should be asked.
     *
     * <p>The mirrors that may be asked now come first, the mirrors that are in
     * their pause come last. The order of the mirrors is kept otherwise, so
     * the mirror that worked the last time is asked first.</p>
     *
     * @param mirrors the mirrors of the directory.
     * @param now     the time of the app in milliseconds.
     * @return the mirrors in the order they should be asked.
     */
    @NotNull
    public synchronized List<String> order(@NotNull List<String> mirrors, long now) {
        List<String> usable = new ArrayList<>();
        List<String> cooling = new ArrayList<>();
        for (String mirror : mirrors) {
            if (mirror == null || mirror.isEmpty()) {
                continue;
            }
            if (allows(mirror, now)) {
                usable.add(mirror);
            } else {
                cooling.add(mirror);
            }
        }
        usable.addAll(cooling);
        return usable;
    }
}
