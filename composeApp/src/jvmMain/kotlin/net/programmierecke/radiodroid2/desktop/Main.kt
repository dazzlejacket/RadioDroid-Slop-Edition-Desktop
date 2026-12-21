package net.programmierecke.radiodroid2.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    val backend = remember { DesktopBackend() }
    val state by backend.state.collectAsState()
    Window(
        onCloseRequest = {
            backend.shutdown()
            exitApplication()
        },
        title = "RadioDroid Desktop",
        state = rememberWindowState(width = 1280.dp, height = 820.dp)
    ) {
        RadioDroidApp(state, backend)
    }
}
