package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(state: UiState, actions: UiActions) {
    val settings = state.settings
    val auth = state.auth
    var filter by remember { mutableStateOf("") }
    var equalizerOpen by remember { mutableStateOf(false) }
    fun show(title: String, keywords: String = ""): Boolean {
        if (filter.isBlank()) return true
        val q = filter.trim().lowercase()
        return title.lowercase().contains(q) || keywords.lowercase().contains(q)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(50),
            placeholder = { Text("Search settings...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
        )

        if (show("Playback", "volume mute sleep timer equalizer audio media keys")) {
            SettingsCard("Playback", Icons.Filled.MusicNote) {
                if (!state.vlcAvailable) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audio engine unavailable", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            state.vlcError?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = { actions.openDiagnostics() }, shape = RoundedCornerShape(50)) {
                            Text("Show log")
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { actions.setMuted(!state.muted) }) {
                        Icon(
                            if (state.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = if (state.muted) "Unmute" else "Mute"
                        )
                    }
                    Slider(
                        value = state.volume.toFloat(),
                        onValueChange = { actions.setVolume(it.toInt()) },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${state.volume}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(44.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("Sleep timer", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (state.sleepTimerRemainingSeconds > 0) "Stops playback in ${formatDuration(state.sleepTimerRemainingSeconds)}"
                    else "Stops playback after the chosen time",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    listOf(15, 30, 60).forEach { minutes ->
                        FilledTonalButton(onClick = { actions.setSleepTimer(minutes) }, shape = RoundedCornerShape(50)) {
                            Text("$minutes min")
                        }
                    }
                    if (state.sleepTimerRemainingSeconds > 0) {
                        OutlinedButton(onClick = { actions.setSleepTimer(0) }, shape = RoundedCornerShape(50)) {
                            Text("Off")
                        }
                    }
                }
                if (state.platformNote.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        state.platformNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Preferred stream quality", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Prefers higher- or lower-bandwidth streams when a station offers choices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    listOf(
                        "auto" to "Auto",
                        "highest" to "Highest",
                        "balanced" to "Balanced (192k)",
                        "data_saver" to "Data saver (96k)"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = settings.preferredQuality == key,
                            onClick = { actions.updateSettings(settings.copy(preferredQuality = key)) },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Equalizer", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.equalizerEnabled) "Ten-band equalizer is active."
                            else "Ten-band audio equalizer (off by default).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = { equalizerOpen = true }, shape = RoundedCornerShape(50)) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Equalizer")
                    }
                }
            }
        }

        if (equalizerOpen) {
            EqualizerDialog(settings, actions, onDismiss = { equalizerOpen = false })
        }

        if (show("Songs & Scrobbling", "scrobblradio discovery last.fm listenbrainz artwork lyrics recognition scrobbling save data cache")) {
            SettingsCard("Songs & Artwork", Icons.Filled.Album) {
                SettingsToggleRow(
                    title = "Use Last.fm for album artwork",
                    subtitle = "Automatically searches MusicBrainz, Cover Art Archive, Last.fm and iTunes for accurate covers; falls back to station logos.",
                    checked = settings.useLastFmArtwork,
                    onCheckedChange = { actions.updateSettings(settings.copy(useLastFmArtwork = it)) }
                )
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Save Data (no external artwork lookups)",
                    subtitle = "Uses less data by skipping external artwork downloads. Cached artwork, song information, and playback continue.",
                    checked = settings.saveDataArtwork,
                    onCheckedChange = { actions.updateSettings(settings.copy(saveDataArtwork = it)) }
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Artwork cache", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Cached artwork: ${formatBytes(state.artworkCacheBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = { actions.clearArtworkCache() }, shape = RoundedCornerShape(50)) {
                        Text("Clear cache")
                    }
                }
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Identify songs",
                    subtitle = when {
                        !state.srmEngineAvailable ->
                            "Song identification is not available on this device."
                        settings.srmEnabled ->
                            "Identifies songs from the audio you hear. No microphone is used."
                        else ->
                            "Identify songs from the audio you hear when station information is unavailable."
                    },
                    checked = settings.srmEnabled,
                    enabled = state.srmEngineAvailable,
                    onCheckedChange = { actions.updateSettings(settings.copy(srmEnabled = it)) }
                )
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Song lyrics",
                    subtitle = "Looks up lyrics for the current song when they are available.",
                    checked = settings.lyricsEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(lyricsEnabled = it)) }
                )
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Automatic station connectors",
                    subtitle = "Looks up song information for supported stations when the stream does not include it.",
                    checked = settings.scrobbleRadioEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(scrobbleRadioEnabled = it)) }
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Scrobble after ${settings.minimumListeningSeconds} seconds of a track",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.minimumListeningSeconds.toFloat(),
                    onValueChange = { value ->
                        val rounded = ((value.toInt() + 2) / 5) * 5
                        actions.updateSettings(settings.copy(minimumListeningSeconds = rounded.coerceIn(15, 120)))
                    },
                    valueRange = 15f..120f,
                    steps = 20,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Also requires at least half the track duration when a service reports one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SettingsCard("Last.fm scrobbling", Icons.Filled.LibraryMusic) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (auth.lastFmConnected) "Connected as ${auth.lastFmUsername.ifBlank { "Last.fm user" }}"
                            else "Not connected",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            when {
                                auth.lastFmConnected -> "Scrobbling tracks to your Last.fm account."
                                auth.lastFmHasApiKey -> "Sign in with your Last.fm username and password to scrobble tracks."
                                else -> "Last.fm sign-in is unavailable in this build."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settings.lastFmEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(lastFmEnabled = it)) },
                        enabled = auth.lastFmConnected || settings.lastFmEnabled
                    )
                }
                if (!auth.lastFmConnected) {
                    if (auth.lastFmHasApiKey) {
                        Spacer(Modifier.height(10.dp))
                        LastFmLoginForm(auth, actions)
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Your Last.fm session is stored securely on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = { actions.disconnectLastFm() }, enabled = !auth.busy) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Disconnect")
                        }
                    }
                }
                if (auth.lastFmNote.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        auth.lastFmNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SettingsCard("ListenBrainz", Icons.Filled.Public) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (auth.listenBrainzConnected) "Connected${if (auth.listenBrainzUsername.isNotBlank()) " as ${auth.listenBrainzUsername}" else ""}"
                            else "Not connected",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Submit now-playing and listens using a ListenBrainz user token.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settings.listenBrainzEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(listenBrainzEnabled = it)) },
                        enabled = auth.listenBrainzConnected || settings.listenBrainzEnabled
                    )
                }
                if (!auth.listenBrainzConnected) {
                    Spacer(Modifier.height(10.dp))
                    ListenBrainzLoginForm(auth, actions)
                } else {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Your ListenBrainz token is stored securely on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = { actions.disconnectListenBrainz() }, enabled = !auth.busy) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Disconnect")
                        }
                    }
                }
                if (auth.listenBrainzNote.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        auth.listenBrainzNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SettingsCard("Scrobble activity", Icons.Filled.Check) {
                if (state.scrobbles.isEmpty()) {
                    Text(
                        "No now-playing or scrobble requests have been sent yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Most recent ${minOf(state.scrobbles.size, 12)} of ${state.scrobbles.size} requests",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { actions.clearScrobbles() }) { Text("Clear") }
                    }
                    state.scrobbles.take(12).forEach { record ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (record.status == "accepted") Icons.Filled.Check else Icons.Filled.Error,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (record.status == "accepted") Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${record.service} · ${record.action} · ${record.status}", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "${record.artist} - ${record.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (record.detail.isNotBlank()) {
                                    Text(
                                        record.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                formatTimestamp(record.timestampMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (show("Imports & Backup", "backup import folders imported add station playlist migration rdbackup")) {
            SettingsCard("Imports & Backup", Icons.Filled.FileDownload) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = { actions.selectTab(AppTab.IMPORT) }, shape = RoundedCornerShape(50)) {
                        Text("Import (${state.importedStations.size})")
                    }
                    OutlinedButton(onClick = { actions.selectTab(AppTab.FOLDERS) }, shape = RoundedCornerShape(50)) {
                        Text("Folders (${state.folders.size})")
                    }
                    OutlinedButton(onClick = { actions.selectTab(AppTab.IMPORTED) }, shape = RoundedCornerShape(50)) {
                        Text("Imported Stations")
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Portable backup (.rdbackup)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Export or import favorites, folders, song information settings, app settings, and track history across RadioDroid Desktop and Android. Passwords, session keys, and tokens are never exported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { actions.exportBackup() }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export backup")
                    }
                    OutlinedButton(onClick = { actions.importBackup() }) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import backup or settings")
                    }
                }
                if (state.backupNote.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(state.backupNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        if (show("Recording & Rewind", "recording rewind cue schedule timeline mic pre-recording timeshift name format")) {
            SettingsCard("Recording & Rewind", Icons.Filled.Mic) {
                Text("Name format", style = MaterialTheme.typography.titleSmall)
                Text(
                    "File name pattern when a station does not report an artist and track.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val formats = listOf(
                    "\${station}_\${artist}_\${track}_\${date}_\${time}" to "Station, artist, track, date, time",
                    "\${station}_\${artist}_\${track}" to "Station, artist, track",
                    "\${station}_\${date}_\${time}" to "Station, date, time",
                    "\${index}_\${station}_\${date}" to "Index, station, date"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    formats.forEach { (value, label) ->
                        FilterChip(
                            selected = settings.recordNameFormat == value,
                            onClick = { actions.updateSettings(settings.copy(recordNameFormat = value)) },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pre-recording", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Seconds of buffered audio written before a recording starts (requires rewind).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = settings.prerecordSeconds.toString(),
                        onValueChange = { text ->
                            val seconds = text.filter(Char::isDigit).take(3).toIntOrNull() ?: 0
                            actions.updateSettings(settings.copy(prerecordSeconds = seconds.coerceIn(0, 600)))
                        },
                        singleLine = true,
                        modifier = Modifier.width(96.dp),
                        label = { Text("sec") }
                    )
                }
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Enable rewind",
                    subtitle = if (settings.rewindEnabled) "Shows −15 s rewind and back-to-live controls while listening."
                    else "No rewind buffer is kept.",
                    checked = settings.rewindEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(rewindEnabled = it)) }
                )
                Spacer(Modifier.height(8.dp))
                SettingsToggleRow(
                    title = "Rewind button in mini player",
                    subtitle = if (settings.rewindInMiniPlayer) "Shows rewind / back-to-live controls in the mini player."
                    else "Rewind controls appear in the full player only.",
                    checked = settings.rewindInMiniPlayer,
                    enabled = settings.rewindEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(rewindInMiniPlayer = it)) }
                )
                Spacer(Modifier.height(10.dp))
                Text("Time shift buffer", style = MaterialTheme.typography.titleSmall)
                Text(
                    "How much live audio is kept on disk so you can save a clip (applies to the next station).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0 to "Off",
                        1 to "1 min",
                        5 to "5 min",
                        10 to "10 min",
                        15 to "15 min",
                        30 to "30 min"
                    ).forEach { (minutes, label) ->
                        FilterChip(
                            selected = settings.timeshiftMinutes == minutes,
                            onClick = { actions.updateSettings(settings.copy(timeshiftMinutes = minutes)) },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    state.osSchedulingNote.ifBlank { "Scheduled recordings persist and run while the app is open." },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = { actions.selectTab(AppTab.RECORDINGS) }, shape = RoundedCornerShape(50)) {
                        Text("Recordings (${state.recordings.size})")
                    }
                    OutlinedButton(onClick = { actions.selectTab(AppTab.SCHEDULED) }, shape = RoundedCornerShape(50)) {
                        Text("Scheduled (${state.schedules.size})")
                    }
                    OutlinedButton(onClick = { actions.selectTab(AppTab.ALARM) }, shape = RoundedCornerShape(50)) {
                        Text("Alarm (${state.alarms.size})")
                    }
                }
            }
        }

        if (show("Appearance", "theme dark light colors")) {
            SettingsCard("Appearance", Icons.Filled.Tune) {
                SettingsToggleRow(
                    title = "Dark theme",
                    subtitle = "Switch between light and dark themes.",
                    checked = settings.darkTheme,
                    onCheckedChange = { actions.updateSettings(settings.copy(darkTheme = it)) }
                )
                Spacer(Modifier.height(8.dp))
                Text("When the window close button is pressed", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Choose whether closing the main window asks every time, keeps RadioDroid in the tray, or quits it completely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    listOf(
                        "ask" to "Ask every time",
                        "minimize" to "Keep in tray",
                        "quit" to "Quit completely"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = settings.closeAction == key,
                            onClick = { actions.updateSettings(settings.copy(closeAction = key)) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        if (show("Troubleshooting & Diagnostics", "diagnostics log vlc backend error statistics support export")) {
            SettingsCard("Troubleshooting & Diagnostics", Icons.Filled.Build) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        if (state.vlcAvailable) Icons.Filled.Check else Icons.Filled.Error,
                        contentDescription = null,
                        tint = if (state.vlcAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(state.vlcBackend, style = MaterialTheme.typography.bodyMedium)
                        state.vlcError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Application logs include native audio engine initialization details and stay on your computer unless you export them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { actions.openDiagnostics() }, shape = RoundedCornerShape(50)) {
                        Text("Show log")
                    }
                    OutlinedButton(onClick = { actions.shareDiagnostics() }, shape = RoundedCornerShape(50)) {
                        Text("Export log")
                    }
                    OutlinedButton(onClick = { actions.openStatistics() }, shape = RoundedCornerShape(50)) {
                        Text("Directory statistics")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun LastFmLoginForm(auth: AuthUi, actions: UiActions) {
    var username by remember { mutableStateOf(auth.lastFmUsername) }
    var password by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Last.fm username") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { actions.connectLastFm(username.trim(), password); password = "" },
                enabled = !auth.busy && username.isNotBlank() && password.isNotEmpty()
            ) {
                if (auth.busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Connect to Last.fm")
            }
        }
    }
}

@Composable
private fun ListenBrainzLoginForm(auth: AuthUi, actions: UiActions) {
    var username by remember { mutableStateOf(auth.listenBrainzUsername) }
    var token by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("User token") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { actions.connectListenBrainz(username.trim(), token.trim()); token = "" },
                enabled = !auth.busy && token.isNotBlank()
            ) {
                if (auth.busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Connect to ListenBrainz")
            }
        }
    }
}

@Composable
private fun EqualizerDialog(settings: SettingsUi, actions: UiActions, onDismiss: () -> Unit) {
    val bands = net.programmierecke.radiodroid2.equalizer.DesktopEqualizer.BAND_COUNT
    val frequencies = net.programmierecke.radiodroid2.equalizer.DesktopEqualizer.BAND_FREQUENCIES_HZ
    val range = net.programmierecke.radiodroid2.equalizer.DesktopEqualizer.RANGE_MILLIBEL
    var enabled by remember { mutableStateOf(settings.equalizerEnabled) }
    var levels by remember { mutableStateOf(
        net.programmierecke.radiodroid2.equalizer.EqualizerBandLevels.fitToBands(
            net.programmierecke.radiodroid2.equalizer.EqualizerBandLevels.decode(settings.equalizerLevels),
            bands, -range, range).toList()
    ) }
    var preamp by remember { mutableStateOf(settings.equalizerPreamp.coerceIn(-range, range)) }

    fun persist() {
        actions.updateSettings(settings.copy(
            equalizerEnabled = enabled,
            equalizerLevels = net.programmierecke.radiodroid2.equalizer.EqualizerBandLevels.encode(
                levels.toIntArray()),
            equalizerPreamp = preamp
        ))
    }

    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text("Equalizer") },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 420.dp, max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Enable equalizer", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = enabled, onCheckedChange = {
                        enabled = it
                        persist()
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Pre-amp", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(84.dp))
                    Slider(
                        value = preamp.toFloat(),
                        onValueChange = { preamp = it.toInt() },
                        onValueChangeFinished = { persist() },
                        valueRange = -range.toFloat()..range.toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        (if (preamp >= 0) "+" else "") + "%.1f dB".format(preamp / 100.0),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(64.dp)
                    )
                }
                for (band in 0 until bands) {
                    val level = levels.getOrElse(band) { 0 }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (band < frequencies.size) {
                                val hz = frequencies[band]
                                if (hz >= 1000.0) {
                                    val khz = hz / 1000.0
                                    if (khz == khz.toLong().toDouble()) "${khz.toLong()} kHz" else "$khz kHz"
                                } else "${hz.toLong()} Hz"
                            } else "Band ${band + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(84.dp)
                        )
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { value ->
                                levels = levels.toMutableList().also { list ->
                                    while (list.size <= band) list.add(0)
                                    list[band] = value.toInt()
                                }
                            },
                            onValueChangeFinished = { persist() },
                            valueRange = -range.toFloat()..range.toFloat(),
                            enabled = enabled,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            (if (level >= 0) "+" else "") + "%.1f dB".format(level / 100.0),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(64.dp)
                        )
                    }
                }
                Text(
                    "Ten-band equalizer levels in decibels.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { persist(); onDismiss() }) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = {
                enabled = false
                levels = List(bands) { 0 }
                preamp = 0
                persist()
            }) { Text("Reset") }
        }
    )
}

@Composable
private fun SettingsCard(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
