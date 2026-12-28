package net.programmierecke.radiodroid2.desktop

/**
 * Sends volume writes to libVLC on one worker. The first write goes out
 * immediately, writes during a drag are coalesced to a small interval, and
 * the newest position is always written as the trailing edge. This keeps the
 * Compose thread out of libVLC's audio-output lock without making the user
 * wait for the mouse button to go up.
 */
internal class VolumeUpdateDispatcher(
    private val intervalMs: Long = 32L,
    private val apply: (Int) -> Unit
) {
    private val lock = Any()
    private var pending = -1
    private var running = false

    fun submit(volume: Int) {
        synchronized(lock) {
            pending = volume.coerceIn(0, 100)
            if (running) return
            running = true
        }
        Thread({ drain() }, "RadioDroid-volume").apply {
            isDaemon = true
            start()
        }
    }

    private fun drain() {
        while (true) {
            val volume = synchronized(lock) {
                val current = pending
                pending = -1
                current
            }
            if (volume >= 0) {
                try {
                    apply(volume)
                } catch (_: Throwable) {
                }
            }
            Thread.sleep(intervalMs)
            synchronized(lock) {
                if (pending < 0) {
                    running = false
                    return
                }
            }
        }
    }
}
