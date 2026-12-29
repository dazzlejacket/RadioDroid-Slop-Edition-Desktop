package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import java.awt.Dimension
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import kotlin.system.exitProcess
import androidx.compose.ui.window.rememberWindowState

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    parseDataDir(args)?.let { System.setProperty("radiodroid.dataDir", it) }
    StartupLog.installUncaughtHandler()
    StartupLog.info(
        "main() start: os=${System.getProperty("os.name")} ${System.getProperty("os.version")} " +
            "arch=${System.getProperty("os.arch")} java=${System.getProperty("java.version")} " +
            "logFile=${StartupLog.logFile().absolutePath}"
    )
    // Headless capture mode: an OS-scheduled recording task launches the
    // packaged executable with --headless-record <uid>. No window opens; the
    // process records the schedule, writes the file, the cue sheet and the
    // result, and exits.
    val headlessUid = parseHeadlessUid(args)
    if (headlessUid != null) {
        StartupLog.info("Entering --headless-record mode uid=$headlessUid")
        exitProcess(HeadlessRecorder.run(headlessUid))
    }
    if (args.contains("--verify-bundle")) {
        StartupLog.info("Entering --verify-bundle mode")
        exitProcess(runBundleSelfTest(requireLastFm = args.contains("--require-lastfm")))
    }
    try {
    StartupLog.info("Entering Compose application {}")
    application {
    val backend = remember {
        StartupLog.info("Creating DesktopBackend...")
        try {
            DesktopBackend().also { StartupLog.info("DesktopBackend created successfully") }
        } catch (t: Throwable) {
            StartupLog.error("DesktopBackend initialization failed", t)
            StartupLog.writeCrashReport("DesktopBackend init", t)
            throw t
        }
    }
    val state by backend.state.collectAsState()
    var mainVisible by remember { mutableStateOf(true) }
    var closeDialogOpen by remember { mutableStateOf(false) }
    var closeDialogRemember by remember { mutableStateOf(false) }
    var closeDialogChoice by remember { mutableStateOf("minimize") }
    val traySupported = try { java.awt.SystemTray.isSupported() } catch (_: Throwable) { false }
    val livePlayback = state.nowPlaying.playbackKind == "live"
    val fallbackIcon = rememberVectorPainter(Icons.Filled.Radio)
    val icon = remember {
        loadAppIconPainter() ?: fallbackIcon
    }
    val trayState = rememberTrayState()

    fun quit() {
        backend.shutdown()
        exitApplication()
    }

    fun requestMainWindowClose() {
        when (state.settings.closeAction) {
            "minimize" -> if (traySupported) mainVisible = false else quit()
            "quit" -> quit()
            else -> {
                closeDialogChoice = if (traySupported) "minimize" else "quit"
                closeDialogRemember = false
                closeDialogOpen = true
            }
        }
    }

    DisposableEffect(Unit) {
        val mediaKeys = MediaKeyBridge.start(backend)
        val note = when {
            mediaKeys != null && traySupported ->
                "Media keys and the menu bar are available."
            mediaKeys != null ->
                "Media keys are available."
            else ->
                "Media keys work while a RadioDroid window has focus."
        }
        backend.setPlatformIntegration(note)
        onDispose { mediaKeys?.close() }
    }

    val keyHandler: (KeyEvent) -> Boolean = { handleMediaKey(it, backend) }

    if (traySupported) {
        Tray(
            icon = icon,
            state = trayState,
            tooltip = "RadioDroid Desktop",
            onAction = { mainVisible = true },
            menu = {
                Item("Show RadioDroid", onClick = {
                    mainVisible = true
                    backend.setMiniPlayerOpen(false)
                })
                Separator()
                Item(
                    if (state.nowPlaying.isPlaying) "Pause" else "Play",
                    enabled = state.nowPlaying.stationKey != null,
                    onClick = { backend.togglePlayPause() }
                )
                Item("Stop", enabled = state.nowPlaying.stationKey != null, onClick = { backend.stopPlayback() })
                Item("Reconnect", enabled = livePlayback && state.nowPlaying.stationKey != null, onClick = { backend.reconnect() })
                Item("Next favourite", onClick = { backend.playRelativeFavorite(1) })
                Item("Previous favourite", onClick = { backend.playRelativeFavorite(-1) })
                Separator()
                Item(
                    if (state.miniPlayerOpen) "Close mini player" else "Open mini player",
                    onClick = { backend.setMiniPlayerOpen(!state.miniPlayerOpen) }
                )
                Separator()
                Item("Quit RadioDroid", onClick = { quit() })
            }
        )
    }

    Window(
        onCloseRequest = { requestMainWindowClose() },
        state = rememberWindowState(width = 1280.dp, height = 820.dp),
        visible = mainVisible,
        title = "RadioDroid Desktop",
        icon = icon,
        onPreviewKeyEvent = keyHandler
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(900, 620)
            applyWindowIconImages(window)
        }
        MenuBar {
            Menu("File") {
                Item("Export backup...", onClick = { backend.exportBackup() })
                Item("Import backup or settings...", onClick = { backend.importBackup() })
                Separator()
                Item("Quit", shortcut = KeyShortcut(Key.Q, ctrl = true), onClick = { quit() })
            }
            Menu("Playback") {
                Item(
                    if (state.nowPlaying.isPlaying) "Pause" else "Play",
                    enabled = state.nowPlaying.stationKey != null,
                    shortcut = KeyShortcut(Key.Spacebar, ctrl = true),
                    onClick = { backend.togglePlayPause() }
                )
                Item(
                    "Stop",
                    enabled = state.nowPlaying.stationKey != null,
                    onClick = { backend.stopPlayback() }
                )
                Item(
                    "Reconnect",
                    enabled = livePlayback && state.nowPlaying.stationKey != null,
                    onClick = { backend.reconnect() }
                )
                Separator()
                Item("Next favourite", onClick = { backend.playRelativeFavorite(1) })
                Item("Previous favourite", onClick = { backend.playRelativeFavorite(-1) })
            }
            Menu("View") {
                Menu("Section") {
                    Item("Stations", shortcut = KeyShortcut(Key.One, ctrl = true), onClick = { backend.selectTab(AppTab.STATIONS) })
                    Item("Favorites", shortcut = KeyShortcut(Key.Two, ctrl = true), onClick = { backend.selectTab(AppTab.FAVORITES) })
                    Item("History", shortcut = KeyShortcut(Key.Three, ctrl = true), onClick = { backend.selectTab(AppTab.HISTORY) })
                    Item("Alarm", shortcut = KeyShortcut(Key.Five, ctrl = true), onClick = { backend.selectTab(AppTab.ALARM) })
                    Item("Recordings", onClick = { backend.selectTab(AppTab.RECORDINGS) })
                    Item("Scheduled recordings", onClick = { backend.selectTab(AppTab.SCHEDULED) })
                    Item("Folders", onClick = { backend.selectTab(AppTab.FOLDERS) })
                    Item("Import", onClick = { backend.selectTab(AppTab.IMPORT) })
                    Item("Settings", shortcut = KeyShortcut(Key.Four, ctrl = true), onClick = { backend.selectTab(AppTab.SETTINGS) })
                }
                Item(
                    if (state.miniPlayerOpen) "Close mini player" else "Open mini player",
                    shortcut = KeyShortcut(Key.M, ctrl = true),
                    onClick = { backend.setMiniPlayerOpen(!state.miniPlayerOpen) }
                )
                Item(
                    "Now playing details",
                    enabled = state.nowPlaying.stationKey != null,
                    shortcut = KeyShortcut(Key.I, ctrl = true),
                    onClick = { backend.setNowPlayingExpanded(true) }
                )
                Item("Refresh song info", enabled = livePlayback && state.nowPlaying.stationKey != null, onClick = { backend.refreshMetadata() })
            }
        }
        RadioDroidApp(state, backend)

        if (closeDialogOpen) {
            AlertDialog(
                onDismissRequest = { closeDialogOpen = false },
                title = { Text("Close RadioDroid?") },
                text = {
                    Column {
                        Text(
                            "RadioDroid can keep playing in the system tray or shut down completely.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = closeDialogChoice == "minimize",
                                enabled = traySupported,
                                onClick = { closeDialogChoice = "minimize" }
                            )
                            Text("Keep playing in the tray")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = closeDialogChoice == "quit",
                                onClick = { closeDialogChoice = "quit" }
                            )
                            Text("Quit completely")
                        }
                        if (!traySupported) {
                            Text(
                                "The system tray is not available on this desktop, so minimizing is not offered.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = closeDialogRemember,
                                onCheckedChange = { closeDialogRemember = it }
                            )
                            Text("Remember my choice")
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        if (closeDialogRemember) backend.setCloseAction(closeDialogChoice)
                        closeDialogOpen = false
                        if (closeDialogChoice == "minimize" && traySupported) {
                            mainVisible = false
                        } else {
                            quit()
                        }
                    }) {
                        Text(if (closeDialogChoice == "minimize" && traySupported) "Keep playing" else "Quit")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { closeDialogOpen = false }) { Text("Cancel") }
                }
            )
        }
    }

    if (state.miniPlayerOpen) {
        val miniState = rememberWindowState(
            width = 460.dp,
            height = 168.dp,
            position = WindowPosition(Alignment.BottomEnd)
        )
        Window(
            onCloseRequest = { backend.setMiniPlayerOpen(false) },
            state = miniState,
            title = "RadioDroid Mini Player",
            icon = icon,
            resizable = false,
            alwaysOnTop = true,
            onPreviewKeyEvent = keyHandler
        ) {
            LaunchedEffect(window) {
                applyWindowIconImages(window)
            }
            MiniPlayerContent(state, backend)
        }
    }
    }
    } catch (t: Throwable) {
        StartupLog.error("Fatal error in main/application", t)
        StartupLog.writeCrashReport("main/application", t)
        throw t
    }
}

private fun applyWindowIconImages(window: java.awt.Window) {
    // Only touch AWT Window.iconImages on Windows/Linux after Compose creates the window;
    // macOS uses Contents/Resources/RadioDroid.icns from Info.plist.
    val os = System.getProperty("os.name", "").lowercase()
    if (os.contains("mac")) return
    try {
        val bytes = DesktopBackend::class.java.getResourceAsStream("/radiodroid-icon.png")?.use { it.readBytes() }
            ?: return
        val base = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(bytes)) ?: return
        val sizes = listOf(16, 24, 32, 48, 64, 128)
        val scaled = sizes.map { s -> base.getScaledInstance(s, s, java.awt.Image.SCALE_SMOOTH) }
        window.iconImages = scaled
    } catch (t: Throwable) {
        StartupLog.error("Failed to set window iconImages", t)
    }
}

private fun loadAppIconPainter(): BitmapPainter? {
    return try {
        val bytes = DesktopBackend::class.java.getResourceAsStream("/radiodroid-icon.png")?.use { it.readBytes() }
            ?: return null
        val skiaImage = org.jetbrains.skia.Image.makeFromEncoded(bytes)
        BitmapPainter(skiaImage.toComposeImageBitmap())
    } catch (t: Throwable) {
        StartupLog.error("Failed to load /radiodroid-icon.png", t)
        null
    }
}

private fun runBundleSelfTest(requireLastFm: Boolean): Int {
    println("=== RadioDroid Desktop Bundle Self-Test ===")
    val player = VlcAudioPlayer(object : VlcAudioPlayer.Listener {
        override fun onVlcState(generation: Long, state: VlcAudioPlayer.VlcState) {}
        override fun onVlcError(generation: Long, message: String) {}
        override fun onVlcTime(generation: Long, positionMs: Long) {}
    })
    val vlcOk = player.initialize()
    println(player.initializationDiagnostics)
    println("vlc.available=$vlcOk backend='${player.backendDescription}' error=${player.initializationError}")
    player.release()
    val hasLastFmKey = net.programmierecke.radiodroid2.desktop.core.DesktopBuildConfig.lastFmApiKey().isNotBlank()
    val hasLastFmSecret = net.programmierecke.radiodroid2.desktop.core.DesktopBuildConfig.lastFmApiSecret().isNotBlank()
    println("lastfm.configured=${hasLastFmKey && hasLastFmSecret} (keyPresent=$hasLastFmKey secretPresent=$hasLastFmSecret)")
    val iconPresent = DesktopBackend::class.java.getResourceAsStream("/radiodroid-icon.png")?.use { it.readBytes().isNotEmpty() } == true
    println("app.iconPresent=$iconPresent")
    println("startup.logFile=${StartupLog.logFile().absolutePath}")
    if (!vlcOk) {
        System.err.println("SELF-TEST FAILED: VLC failed to initialize.")
        return 1
    }
    if (!iconPresent) {
        System.err.println("SELF-TEST FAILED: radiodroid-icon.png resource missing.")
        return 1
    }
    if (requireLastFm && (!hasLastFmKey || !hasLastFmSecret)) {
        System.err.println("SELF-TEST FAILED: Required Last.fm API credentials are missing from bundle.")
        return 1
    }
    println("=== Bundle Self-Test PASSED ===")
    return 0
}

private fun parseHeadlessUid(args: Array<String>): Int? {
    for (index in args.indices) {
        if (args[index] == "--headless-record" && index + 1 < args.size) {
            return args[index + 1].toIntOrNull()
        }
    }
    return null
}

private fun parseDataDir(args: Array<String>): String? {
    for (index in args.indices) {
        if (args[index] == "--data-dir" && index + 1 < args.size) {
            return args[index + 1]
        }
    }
    return null
}

private fun handleMediaKey(event: KeyEvent, backend: DesktopBackend): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when (event.key) {
        Key.MediaPlayPause, Key.MediaPlay -> {
            backend.togglePlayPause()
            true
        }
        Key.MediaPause -> {
            if (backend.state.value.nowPlaying.isPlaying) backend.togglePlayPause()
            true
        }
        Key.MediaStop -> {
            backend.stopPlayback()
            true
        }
        Key.MediaNext, Key.MediaFastForward -> {
            backend.playRelativeFavorite(1)
            true
        }
        Key.MediaPrevious, Key.MediaRewind -> {
            backend.playRelativeFavorite(-1)
            true
        }
        else -> false
    }
}
