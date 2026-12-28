package net.programmierecke.radiodroid2.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArchivesScreenLogicTest {
    @Test
    fun archiveDurationsUseMinutesAndHours() {
        assertEquals("0:00", formatArchiveTime(0L))
        assertEquals("1:01", formatArchiveTime(61_000L))
        assertEquals("1:01:01", formatArchiveTime(3_661_000L))
    }

    @Test
    fun theBrowseFilterMatchesNamesHostsStationsAndYears() {
        val episode = episode(
            showTitle = "Wake with Clay Pigeon",
            dj = "Clay Pigeon",
            station = "WFMU",
            broadcastDateMs = java.util.GregorianCalendar(2026, 0, 15).timeInMillis
        )
        assertTrue(archiveEpisodeMatches(episode, "wake"))
        assertTrue(archiveEpisodeMatches(episode, "pigeon"))
        assertTrue(archiveEpisodeMatches(episode, "wfmu"))
        assertTrue(archiveEpisodeMatches(episode, "2026"))
        assertFalse(archiveEpisodeMatches(episode, "night people"))
        assertTrue(archiveEpisodeMatches(episode, "  "))
    }

    private fun episode(
        showTitle: String,
        dj: String,
        station: String,
        broadcastDateMs: Long
    ) = ArchiveEpisodeUi(
        savedId = "test:1",
        source = "wfmu",
        station = station,
        showTitle = showTitle,
        dj = dj,
        description = "",
        audioUrl = "",
        artworkUrl = "",
        durationSeconds = 0L,
        broadcastDateMs = broadcastDateMs,
        offsetSeconds = 0L,
        webUrl = "",
        streamOnly = false
    )
}
