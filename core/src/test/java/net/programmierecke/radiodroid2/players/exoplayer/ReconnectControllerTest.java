package net.programmierecke.radiodroid2.players.exoplayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Checks the reused RadioDroid reconnect budget and backoff decisions. */
class ReconnectControllerTest {

    @Test
    void offlineFailureWaitsWithoutBurningAttempts() {
        ReconnectController controller = new ReconnectController(
                new RetryPolicy(3, 1_000L, 30_000L, 60_000L, 900_000L));
        controller.onPlaybackStarted();
        assertEquals(ReconnectController.Decision.WAIT_FOR_NETWORK,
                controller.onStreamFailure(false));
        assertEquals(0, controller.getAttempt());
        assertEquals(0, controller.getDelayMillis());
    }

    @Test
    void normalAttemptsThenPeriodicBackoff() {
        ReconnectController controller = new ReconnectController(
                new RetryPolicy(3, 1_000L, 30_000L, 60_000L, 900_000L));
        controller.onPlaybackStarted();

        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
        assertEquals(1, controller.getAttempt());
        assertEquals(1_000L, controller.getDelayMillis());

        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
        assertEquals(2, controller.getAttempt());
        assertEquals(2_000L, controller.getDelayMillis());

        assertEquals(ReconnectController.Decision.RETRY_PERIODIC, controller.onStreamFailure(true));
        assertEquals(3, controller.getAttempt());
        assertTrue(controller.isInPeriodicPhase());
        assertEquals(60_000L, controller.getDelayMillis());

        assertEquals(ReconnectController.Decision.RETRY_PERIODIC, controller.onStreamFailure(true));
        assertEquals(120_000L, controller.getDelayMillis());
    }

    @Test
    void userPauseStopAndManualReconnectRules() {
        ReconnectController controller = new ReconnectController(new RetryPolicy());
        controller.onPlaybackStarted();
        controller.onStreamFailure(true);
        controller.onUserPaused();
        assertTrue(controller.isPausedByUser());
        assertEquals(ReconnectController.Decision.IGNORE, controller.onStreamFailure(true));

        controller.onUserStopped();
        assertEquals(ReconnectController.Decision.IGNORE, controller.onStreamFailure(true));

        controller.onManualReconnectRequested();
        assertFalse(controller.isPausedByUser());
        assertEquals(0, controller.getAttempt());
        assertEquals(ReconnectController.Decision.RECONNECT, controller.onStreamFailure(true));
    }

    @Test
    void stablePlaybackAndRestoredNetworkRefreshBudget() {
        ReconnectController controller = new ReconnectController(
                new RetryPolicy(3, 1_000L, 30_000L, 60_000L, 900_000L));
        controller.onPlaybackStarted();
        controller.onStreamFailure(true);
        controller.onStreamFailure(true);
        controller.onStreamFailure(true);
        assertTrue(controller.isInPeriodicPhase());

        controller.onNetworkRestored();
        assertEquals(0, controller.getAttempt());

        controller.onStreamFailure(true);
        controller.onStreamFailure(true);
        controller.onAudioProgress(1_000L);
        controller.onAudioProgress(31_500L);
        assertEquals(0, controller.getAttempt());
    }
}
