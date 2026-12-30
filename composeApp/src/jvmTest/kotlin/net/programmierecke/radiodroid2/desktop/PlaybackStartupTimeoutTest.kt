package net.programmierecke.radiodroid2.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackStartupTimeoutTest {
    @Test
    fun connectingPastGraceTimesOut() {
        assertTrue(playbackStartupTimedOut("Connecting", 1_000L, 0L, 21_000L))
        assertTrue(playbackStartupTimedOut("Buffering", 1_000L, 0L, 21_000L))
    }

    @Test
    fun startedPlaybackOrOtherStatesDoNotTimeOut() {
        assertFalse(playbackStartupTimedOut("Connecting", 1_000L, 2_000L, 60_000L))
        assertFalse(playbackStartupTimedOut("Playing", 1_000L, 0L, 60_000L))
        assertFalse(playbackStartupTimedOut("Connecting", 1_000L, 0L, 10_000L))
    }
}
