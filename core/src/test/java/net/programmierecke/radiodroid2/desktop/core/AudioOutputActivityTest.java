package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The interpretation of libVLC's cumulative audio-output counters. */
class AudioOutputActivityTest {

    private static final long SILENCE = 5_000L;

    private AudioOutputActivity newActivity() {
        return new AudioOutputActivity(SILENCE);
    }

    @Test
    void frozenCountersNeverCountAsAudible() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertFalse(activity.sample(1_000, 1, 0));
        assertFalse(activity.sample(10_000, 1, 0));
        assertFalse(activity.sample(30_000, 1, 0));
    }

    @Test
    void movingOutputCounterCountsAsAudible() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertTrue(activity.sample(1_000, 20, 10));
        assertTrue(activity.sample(2_000, 42, 21));
        assertTrue(activity.isActive(6_000));
    }

    @Test
    void staleOutputCounterStopsCountingAfterTheGrace() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertTrue(activity.sample(1_000, 20, 10));
        assertTrue(activity.sample(2_000, 20, 10));
        assertTrue(activity.isActive(5_999));
        assertFalse(activity.isActive(6_000));
    }

    @Test
    void decoderCounterIsOnlyAFallbackWithoutAnOutputCounter() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertFalse(activity.sample(1_000, 1, 0));
        assertTrue(activity.sample(2_000, 10, 0));
    }

    @Test
    void decodingAheadDoesNotCountOnceTheOutputCounterExists() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertTrue(activity.sample(1_000, 20, 10));
        assertTrue(activity.sample(2_000, 40, 10));
        assertFalse(activity.isActive(7_000));
    }

    @Test
    void pauseStopsTheListeningTimeImmediately() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertTrue(activity.sample(1_000, 20, 10));
        activity.pause();
        assertFalse(activity.isActive(1_100));
    }

    @Test
    void counterRegressionIsANewBaselineNotProgress() {
        AudioOutputActivity activity = newActivity();
        activity.start(0);

        assertTrue(activity.sample(1_000, 20, 10));
        activity.pause();
        assertFalse(activity.sample(2_000, 0, 0));
        assertFalse(activity.sample(3_000, 1, 0));
    }
}
