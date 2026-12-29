package net.programmierecke.radiodroid2.desktop

/**
 * Pure position rules for the playlist of an archived broadcast. Offsets are
 * published by the station; rows without an offset are display-only and never
 * become a seek target.
 */
internal fun currentArchiveTrackIndex(tracks: List<ArchiveTrackUi>, positionMs: Long): Int? {
    var current: Int? = null
    var currentOffset = Long.MIN_VALUE
    tracks.forEachIndexed { index, track ->
        val offset = track.offsetSeconds
        if (offset != null && offset * 1000L <= positionMs && offset > currentOffset) {
            current = index
            currentOffset = offset
        }
    }
    return current
}

/**
 * First row of the collapsed playlist window. The current track is kept
 * visible, with up to two earlier rows for context and the window pinned to
 * the ends of the list.
 */
internal fun archiveTrackWindowStart(trackCount: Int, currentIndex: Int?, visibleCount: Int = 5): Int {
    if (trackCount <= visibleCount) return 0
    val current = currentIndex ?: return 0
    return (current - 2).coerceIn(0, trackCount - visibleCount)
}

/**
 * The newest KEXP schedule slot is the programme that is on air until the
 * station replaces it with the next slot. A future or malformed start is not
 * treated as an archive in progress.
 */
internal fun kexpNewestSlotIsInProgress(startMs: Long, nowMs: Long, newest: Boolean): Boolean {
    return newest && startMs > 0L && startMs <= nowMs
}
