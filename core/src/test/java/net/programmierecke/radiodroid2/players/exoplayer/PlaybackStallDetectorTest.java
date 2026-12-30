package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The detection of a stream that stopped delivering audio while the player
 * still believes it is playing.
 */
class PlaybackStallDetectorTest {

    private static final long THRESHOLD = 10_000;
    private static final long GRACE = 5_000;

    private PlaybackStallDetector newDetector() {
        return new PlaybackStallDetector(THRESHOLD, GRACE);
    }

    @Test
    void aStreamThatDeliversDataIsNotStalled() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);

        for (long now = 1000; now < 60_000; now += 1000) {
            detector.onBytesRead(now);
            assertFalse(detector.isStalled(now), "stalled at " + now);
        }
    }

    @Test
    void aStreamThatGoesSilentIsStalled() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onBytesRead(1_000);

        assertFalse(detector.isStalled(5_000));
        assertTrue(detector.isStalled(12_000));
    }

    @Test
    void aMovingPlaybackPositionCountsAsProgress() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);

        detector.onPositionChanged(1_000, 0);
        detector.onPositionChanged(2_000, 1000);
        detector.onPositionChanged(3_000, 2000);

        assertFalse(detector.isStalled(8_000));
    }

    @Test
    void aStationaryPlaybackPositionDoesNotCountAsProgress() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);

        detector.onPositionChanged(1_000, 0);
        detector.onPositionChanged(2_000, 0);
        detector.onPositionChanged(3_000, 0);

        assertTrue(detector.isStalled(14_000));
    }

    @Test
    void aStreamThatIsStillStartingUpIsNotStalled() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);

        // No data at all, but the startup grace period has not passed yet.
        assertFalse(detector.isStalled(GRACE - 1));
        assertTrue(detector.isStalled(GRACE + THRESHOLD));
    }

    @Test
    void aPausedStreamIsNeverStalled() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onPlaybackPaused();

        assertFalse(detector.isStalled(120_000));
    }

    @Test
    void resumingRestartsTheSilenceClock() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onBytesRead(1_000);

        assertTrue(detector.isStalled(12_000));

        detector.onPlaybackResumed(12_000);

        assertFalse(detector.isStalled(15_000));
        assertTrue(detector.isStalled(23_000));
    }

    @Test
    void theSilenceTimeIsReported() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onBytesRead(1_000);

        assertEquals(4_000, detector.getStalledForMillis(5_000));
        assertEquals(14_000, detector.getStalledForMillis(15_000));
    }

    @Test
    void aNewStreamForgetsTheOldOne() {
        PlaybackStallDetector detector = newDetector();
        detector.onStreamStarted(0);
        detector.onBytesRead(1_000);

        detector.reset();
        detector.onStreamStarted(50_000);

        assertFalse(detector.isStalled(55_000));
    }
}
