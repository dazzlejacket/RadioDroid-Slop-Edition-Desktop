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

internal fun archiveTrackBroadcastId(episodeSavedId: String, trackIndex: Int, track: ArchiveTrackUi): String {
    val position = track.offsetSeconds?.let { "at$it" } ?: "row$trackIndex"
    return "archive:$episodeSavedId#$position"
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

/** How the action of one archive row relates to the playback that is active. */
internal enum class ArchiveRowPlayback {
    INACTIVE, OPENING, PLAYING, PAUSED, ENDED
}

/**
 * A row that represents the broadcast already loaded in the player must not
 * offer a second "Play" that silently resolves and restarts the same file.
 * It exposes the real transport state instead.
 */
internal fun archiveRowPlayback(
    episodeSavedId: String,
    playingSavedId: String?,
    nowPlaying: NowPlayingUi
): ArchiveRowPlayback {
    if (!nowPlaying.archivePlayback || playingSavedId != episodeSavedId) return ArchiveRowPlayback.INACTIVE
    if (nowPlaying.isPlaying) return ArchiveRowPlayback.PLAYING
    if (nowPlaying.isPaused) return ArchiveRowPlayback.PAUSED
    if (playbackIsTransitioning(nowPlaying)) return ArchiveRowPlayback.OPENING
    return ArchiveRowPlayback.ENDED
}
