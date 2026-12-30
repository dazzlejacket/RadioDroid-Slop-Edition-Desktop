package net.programmierecke.radiodroid2.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NowPlayingTextTest {
    @Test
    fun programmeHostSurvivesWhenTheTitleIsTheProgramme() {
        val text = nowPlayingSecondaryText(
            NowPlayingUi(
                stationName = "WFMU",
                title = "Freeform Jazz Dance",
                showName = "Freeform Jazz Dance",
                showHost = "Jason Isaac"
            ),
            "Nothing"
        )

        assertEquals("Jason Isaac · WFMU", text)
    }

    @Test
    fun musicKeepsArtistProgrammeAndStationInOrder() {
        val text = nowPlayingSecondaryText(
            NowPlayingUi(
                stationName = "WFMU",
                title = "Stay",
                artist = "The Artist",
                showName = "Garbage Time"
            ),
            "Nothing"
        )

        assertEquals("The Artist · Garbage Time · WFMU", text)
    }


    @Test
    fun bufferingCountsAsAPlaybackTransition() {
        assertEquals(true, playbackIsTransitioning(NowPlayingUi(playbackState = "Buffering")))
        assertEquals(true, playbackIsTransitioning(NowPlayingUi(playbackState = "Connecting")))
        assertEquals(true, playbackIsTransitioning(NowPlayingUi(playbackState = "Reconnecting in 3s...")))
        assertEquals(false, playbackIsTransitioning(NowPlayingUi(playbackState = "Playing")))
        assertEquals(false, playbackIsTransitioning(NowPlayingUi(playbackState = "Error")))
    }

    @Test
    fun finitePlaybackProgressIsBoundedAndAbsentWithoutDuration() {
        assertNull(finitePlaybackProgress(10L, 0L))
        assertEquals(0.5f, finitePlaybackProgress(500L, 1000L))
        assertEquals(0f, finitePlaybackProgress(-10L, 1000L))
        assertEquals(1f, finitePlaybackProgress(1500L, 1000L))
    }

    @Test
    fun theInternalListeningClockDoesNotPublishEverySecond() {
        assertEquals(false, shouldPublishListenedSeconds(0, 0, 240))
        assertEquals(false, shouldPublishListenedSeconds(0, 1, 240))
        assertEquals(true, shouldPublishListenedSeconds(4, 5, 240))
        assertEquals(true, shouldPublishListenedSeconds(239, 240, 240),
            "crossing the scrobble threshold remains visible to validation")
        assertEquals(true, shouldPublishListenedSeconds(120, 0, 240),
            "a new track resets the published clock")
    }


    @Test
    fun aPlayingStationWithoutSongTextDoesNotSayChooseAStation() {
        val text = nowPlayingSecondaryText(
            NowPlayingUi(
                stationKey = "station",
                stationName = "Classic Vinyl HD",
                title = "Classic Vinyl HD"
            ),
            "Choose a station to start listening"
        )

        assertEquals("", text)
    }

    @Test
    fun duplicatePartsAreNotRepeated() {
        val text = nowPlayingSecondaryText(
            NowPlayingUi(
                stationName = "WFMU",
                title = "Song",
                showName = "WFMU",
                showHost = "WFMU"
            ),
            "Nothing"
        )

        assertEquals("WFMU", text)
    }
}
