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




    @Test
    fun onlyTheNewestStartedKexpSlotIsStillRecording() {
        val now = 1_000_000L
        assertTrue(kexpNewestSlotIsInProgress(now - 1L, now, newest = true))
        assertFalse(kexpNewestSlotIsInProgress(now - 1L, now, newest = false))
        assertFalse(kexpNewestSlotIsInProgress(now + 1L, now, newest = true))
        assertFalse(kexpNewestSlotIsInProgress(0L, now, newest = true))
    }

    @Test
    fun internetArchiveDatesAreShownOnTheDateTheArchivePublished() {
        val midnightUtc = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, 10, 2, 0, 0, 0)
        }.timeInMillis
        assertEquals("2 Nov 2026", formatArchiveDate(midnightUtc, useUtc = true))
    }

    @Test
    fun theCurrentArchiveTrackIsTheLastPublishedOffsetBeforeThePlayhead() {
        val tracks = listOf(
            ArchiveTrackUi(0L, "Artist A", "Song A", ""),
            ArchiveTrackUi(600L, "Artist B", "Song B", ""),
            ArchiveTrackUi(null, "Artist C", "No timestamp", ""),
            ArchiveTrackUi(1200L, "Artist D", "Song D", "")
        )
        assertEquals(0, currentArchiveTrackIndex(tracks, 0L))
        assertEquals(0, currentArchiveTrackIndex(tracks, 1_000L))
        assertEquals(1, currentArchiveTrackIndex(tracks, 601_000L))
        assertEquals(1, currentArchiveTrackIndex(tracks, 1_199_000L),
            "a row without a timestamp must not become the seek position")
        assertEquals(3, currentArchiveTrackIndex(tracks, 1_200_000L))
    }

    @Test
    fun theCollapsedPlaylistWindowKeepsTheCurrentTrackVisible() {
        assertEquals(0, archiveTrackWindowStart(4, null))
        assertEquals(0, archiveTrackWindowStart(20, null))
        assertEquals(0, archiveTrackWindowStart(20, 0))
        assertEquals(0, archiveTrackWindowStart(20, 2))
        assertEquals(1, archiveTrackWindowStart(20, 3))
        assertEquals(10, archiveTrackWindowStart(20, 12))
        assertEquals(15, archiveTrackWindowStart(20, 19))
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
