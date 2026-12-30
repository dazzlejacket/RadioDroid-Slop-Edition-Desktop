package net.programmierecke.radiodroid2.desktop

internal fun playbackStartupTimedOut(
    playbackState: String,
    attemptStartedAt: Long,
    playbackStartedAt: Long,
    now: Long,
    timeoutMs: Long = 20_000L
): Boolean {
    if (playbackStartedAt > 0L || attemptStartedAt <= 0L) return false
    if (now - attemptStartedAt < timeoutMs) return false
    return playbackState == "Connecting" || playbackState == "Buffering"
}
