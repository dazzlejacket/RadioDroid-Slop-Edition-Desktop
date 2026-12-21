package net.programmierecke.radiodroid2.desktop

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HISTORY_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm:ss").withZone(ZoneId.systemDefault())

actual fun formatTimestamp(millis: Long): String {
    if (millis <= 0) return ""
    return try {
        HISTORY_FORMAT.format(Instant.ofEpochMilli(millis))
    } catch (_: Throwable) {
        ""
    }
}
