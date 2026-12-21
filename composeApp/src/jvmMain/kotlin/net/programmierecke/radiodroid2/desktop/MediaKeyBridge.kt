package net.programmierecke.radiodroid2.desktop

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.EventQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Global media-key handling.
 *
 * On Windows, RegisterHotKey binds the four hardware media keys
 * (play/pause, stop, next, previous) to the player on a dedicated message
 * thread. On macOS and Linux, media keys are handled when a RadioDroid window
 * has focus (see Main.kt) and through the menu/tray actions; a global
 * OS-level media integration on those platforms is not implemented in this
 * prototype and is reported honestly in the Settings screen.
 */
class MediaKeyBridge private constructor(
    private val worker: Thread,
    private val threadId: Int,
    private val registeredIds: List<Int>
) : AutoCloseable {

    override fun close() {
        try {
            User32.INSTANCE.PostThreadMessage(threadId, WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0))
        } catch (_: Throwable) {
        }
        worker.join(1200)
    }

    companion object {
        private const val WM_HOTKEY = 0x0312
        private const val WM_QUIT = 0x0012
        private const val MOD_NOREPEAT = 0x4000
        private const val VK_MEDIA_NEXT_TRACK = 0xB0
        private const val VK_MEDIA_PREV_TRACK = 0xB1
        private const val VK_MEDIA_STOP = 0xB2
        private const val VK_MEDIA_PLAY_PAUSE = 0xB3
        private const val HOTKEY_BASE = 0x5244

        fun start(backend: DesktopBackend): MediaKeyBridge? {
            val os = System.getProperty("os.name", "").lowercase()
            if (!os.contains("win")) return null
            val started = CountDownLatch(1)
            var threadId = 0
            var ids = emptyList<Int>()
            val worker = thread(isDaemon = true, name = "RadioDroidMediaKeys") {
                try {
                    threadId = Kernel32.INSTANCE.GetCurrentThreadId()
                    val bindings = listOf(
                        VK_MEDIA_PLAY_PAUSE to { EventQueue.invokeLater { backend.togglePlayPause() } },
                        VK_MEDIA_STOP to { EventQueue.invokeLater { backend.stopPlayback() } },
                        VK_MEDIA_NEXT_TRACK to { EventQueue.invokeLater { backend.playRelativeFavorite(1) } },
                        VK_MEDIA_PREV_TRACK to { EventQueue.invokeLater { backend.playRelativeFavorite(-1) } }
                    )
                    val handlers = LinkedHashMap<Int, () -> Unit>()
                    var index = 0
                    for ((vk, action) in bindings) {
                        val id = HOTKEY_BASE + index
                        index++
                        if (User32.INSTANCE.RegisterHotKey(null, id, MOD_NOREPEAT, vk)) {
                            handlers[id] = action
                        }
                    }
                    ids = handlers.keys.toList()
                    started.countDown()
                    if (ids.isEmpty()) return@thread
                    val message = WinUser.MSG()
                    while (true) {
                        val result = User32.INSTANCE.GetMessage(message, null, 0, 0)
                        if (result == -1 || result == 0) break
                        if (message.message == WM_HOTKEY) {
                            val id = message.wParam?.toInt() ?: continue
                            handlers[id]?.invoke()
                        }
                    }
                    for (id in handlers.keys) {
                        try {
                            User32.INSTANCE.UnregisterHotKey(null, id)
                        } catch (_: Throwable) {
                        }
                    }
                } catch (_: Throwable) {
                    started.countDown()
                }
            }
            started.await(2, TimeUnit.SECONDS)
            if (ids.isEmpty() || threadId == 0) {
                worker.join(500)
                return null
            }
            return MediaKeyBridge(worker, threadId, ids)
        }
    }
}
