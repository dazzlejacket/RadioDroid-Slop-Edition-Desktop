package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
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
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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

        if (show("Playback", "volume sleep timer audio backend vlc")) {
            SettingsCard("Playback", Icons.Filled.MusicNote) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (state.vlcAvailable) Icons.Filled.Check else Icons.Filled.Error,
                        contentDescription = null,
                        tint = if (state.vlcAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(state.vlcBackend, style = MaterialTheme.typography.bodyMedium)
                        state.vlcError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                        Text("Playback uses libVLC (VLCJ); stream recovery is owned by RadioDroid's ReconnectController.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { actions.setMuted(!state.muted) }) {
                        Icon(if (state.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = if (state.muted) "Unmute" else "Mute")
                    }
                    Slider(value = state.volume.toFloat(), onValueChange = { actions.setVolume(it.toInt()) },
                        valueRange = 0f..100f, modifier = Modifier.weight(1f))
                    Text("${state.volume}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(42.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text("Sleep timer", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (state.sleepTimerRemainingSeconds > 0) "Stops playback in ${formatDuration(state.sleepTimerRemainingSeconds)}"
                    else "Stops playback after the chosen time",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    listOf(15, 30, 60).forEach { minutes ->
                        FilledTonalButton(onClick = { actions.setSleepTimer(minutes) }, shape = RoundedCornerShape(50)) {
                            Text("$minutes min")
                        }
                    }
                    if (state.sleepTimerRemainingSeconds > 0) {
                        OutlinedButton(onClick = { actions.setSleepTimer(0) }, shape = RoundedCornerShape(50)) { Text("Off") }
                    }
                }
                if (state.platformNote.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(state.platformNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Equalizer", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.equalizerEnabled) "The ten-band equalizer is active."
                            else "A ten-band equalizer for the playback (off by default, as on Android).",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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

        if (show("Metadata", "scrobblradio discovery last.fm listenbrainz artwork lyrics separators scrobbling")) {
            SettingsCard("Metadata", Icons.Filled.Album) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Use Last.fm for album artwork", style = MaterialTheme.typography.titleSmall)
                        Text("Falls back to MusicBrainz Cover Art Archive when Last.fm has no cover.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.useLastFmArtwork,
                        onCheckedChange = { actions.updateSettings(settings.copy(useLastFmArtwork = it)) })
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Suzuki Recognition", style = MaterialTheme.typography.titleSmall)
                        Text(
                            when {
                                !state.srmEngineAvailable ->
                                    "The bundled recognition engine is not available in this build. Recognition Only stations stay without track names; stream and channel metadata are never substituted."
                                settings.srmEnabled ->
                                    "Recognition Only (SRM_ONLY) stations fingerprint the built-in player's audio and ask the Shazam catalogue. It uses no microphone. A track is shown only after two independent 12-second windows agree."
                                else ->
                                    "Recognition Only (SRM_ONLY) stations fingerprint the built-in player's audio and ask the Shazam catalogue. It uses no microphone. Turn this on to run recognition for those stations."
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.srmEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(srmEnabled = it)) },
                        enabled = state.srmEngineAvailable)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Look up the lyrics of the current track", style = MaterialTheme.typography.titleSmall)
                        Text("The lookup is done in the background and only for the track that is playing",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.lyricsEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(lyricsEnabled = it)) })
                }
                Spacer(Modifier.height(4.dp))
                Text("Lyrics source: LRCLIB (https://lrclib.net), the open lyrics API RadioDroid asks; a candidate is accepted only when artist and title both match exactly.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ScrobbleRadio station connectors", style = MaterialTheme.typography.titleSmall)
                        Text("Automatic mode uses the bundled 119-station catalogue (exact stream URL or unambiguous homepage host) with its metadata cleaning and filter words. The KEXP connector follows the station's 5-play timeline synchronized with the buffered audio.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.scrobbleRadioEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(scrobbleRadioEnabled = it)) })
                }
                Spacer(Modifier.height(10.dp))
                Text("Scrobble after ${settings.minimumListeningSeconds} seconds of a track",
                    style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = settings.minimumListeningSeconds.toFloat(),
                    onValueChange = { value ->
                        val rounded = ((value.toInt() + 2) / 5) * 5
                        actions.updateSettings(settings.copy(minimumListeningSeconds = rounded.coerceIn(15, 120)))
                    },
                    valueRange = 15f..120f,
                    steps = 20
                )
                Text("The ported RadioDroid scrobble policy also requires at least half the track length when a service reports one.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsCard("Last.fm scrobbling", Icons.Filled.LibraryMusic) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (auth.lastFmConnected) "Connected as ${auth.lastFmUsername.ifBlank { "Last.fm user" }}" else "Not connected",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (auth.lastFmHasApiKey) "Last.fm API key is configured in this build."
                            else "No Last.fm API key configured. Provide LASTFM_API_KEY or local.properties.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.lastFmEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(lastFmEnabled = it)) },
                        enabled = auth.lastFmConnected || settings.lastFmEnabled)
                }
                if (!auth.lastFmConnected) {
                    Spacer(Modifier.height(8.dp))
                    LastFmLoginForm(auth, actions)
                } else {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text("Session key stored in ${auth.vaultDescription.ifBlank { "the local credential vault" }}.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { actions.disconnectLastFm() }, enabled = !auth.busy) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Disconnect")
                        }
                    }
                }
                if (auth.lastFmNote.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(auth.lastFmNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SettingsCard("ListenBrainz", Icons.Filled.Public) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (auth.listenBrainzConnected) "Connected${if (auth.listenBrainzUsername.isNotBlank()) " as ${auth.listenBrainzUsername}" else ""}"
                            else "Not connected",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text("Submit now-playing and single listens using a ListenBrainz user token.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.listenBrainzEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(listenBrainzEnabled = it)) },
                        enabled = auth.listenBrainzConnected || settings.listenBrainzEnabled)
                }
                if (!auth.listenBrainzConnected) {
                    Spacer(Modifier.height(8.dp))
                    ListenBrainzLoginForm(auth, actions)
                } else {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text("User token stored in ${auth.vaultDescription.ifBlank { "the local credential vault" }}.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { actions.disconnectListenBrainz() }, enabled = !auth.busy) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Disconnect")
                        }
                    }
                }
                if (auth.listenBrainzNote.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(auth.listenBrainzNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SettingsCard("Scrobble activity", Icons.Filled.Check) {
                if (state.scrobbles.isEmpty()) {
                    Text("No now-playing or scrobble requests have been sent yet.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Most recent ${minOf(state.scrobbles.size, 12)} of ${state.scrobbles.size} requests",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { actions.clearScrobbles() }) { Text("Clear") }
                    }
                    state.scrobbles.take(12).forEach { record ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (record.status == "accepted") Icons.Filled.Check else Icons.Filled.Error,
                                contentDescription = null, modifier = Modifier.size(16.dp),
                                tint = if (record.status == "accepted") Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${record.service} · ${record.action} · ${record.status}", style = MaterialTheme.typography.labelMedium)
                                Text("${record.artist} - ${record.title}", style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (record.detail.isNotBlank()) {
                                    Text(record.detail, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(formatTimestamp(record.timestampMillis), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (show("Imports & Stations", "backup import folders imported add station playlist")) {
            SettingsCard("Imports & Stations", Icons.Filled.FileDownload) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Text("Android and desktop migration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Export a RadioDroid portable backup (.rdbackup): favorites and metadata source settings plus desktop settings and history, readable by RadioDroid on Android. Passwords, session keys and tokens are never exported; Android's encrypted credential section is not imported, so sign in again on a new device.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Spacer(Modifier.height(8.dp))
                // 1. Name format
                Text("Name format", style = MaterialTheme.typography.titleSmall)
                Text("The pattern of the file name when the station reports no artist and track.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val formats = listOf(
                    "\${station}_\${artist}_\${track}_\${date}_\${time}" to "Station, artist, track, date, time",
                    "\${station}_\${artist}_\${track}" to "Station, artist, track",
                    "\${station}_\${date}_\${time}" to "Station, date, time",
                    "\${index}_\${station}_\${date}" to "Index, station, date"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                Spacer(Modifier.height(8.dp))
                // 2. Pre recording
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pre recording", style = MaterialTheme.typography.titleSmall)
                        Text("The number of seconds before the start of the recording that are written into the file. It needs the rewind to be switched on",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedTextField(
                        value = settings.prerecordSeconds.toString(),
                        onValueChange = { text ->
                            val seconds = text.filter(Char::isDigit).take(3).toIntOrNull() ?: 0
                            actions.updateSettings(settings.copy(prerecordSeconds = seconds.coerceIn(0, 600)))
                        },
                        singleLine = true,
                        modifier = Modifier.width(90.dp),
                        label = { Text("s") }
                    )
                }
                Spacer(Modifier.height(8.dp))
                // 3. Enable rewind
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable rewind", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.rewindEnabled) "A −15 s rewind / back-to-live button is available while listening to live radio (uses a small audio buffer)"
                            else "No rewind buffer is kept; saves a little memory",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.rewindEnabled,
                        onCheckedChange = { actions.updateSettings(settings.copy(rewindEnabled = it)) })
                }
                // 4. Rewind button in mini player
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Rewind button in mini player", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.rewindInMiniPlayer) "The rewind / back-to-live button is shown in the collapsed mini player"
                            else "The rewind / back-to-live button is only shown in the full player",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.rewindInMiniPlayer,
                        onCheckedChange = { actions.updateSettings(settings.copy(rewindInMiniPlayer = it)) },
                        enabled = settings.rewindEnabled)
                }
                Spacer(Modifier.height(8.dp))
                // 5. Time shift buffer
                Text("Time shift buffer", style = MaterialTheme.typography.titleSmall)
                Text("How much of the stream is kept on disk so a part of it can be saved (Settings apply to the next station).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Switched off", 1 to "1 minute", 5 to "5 minutes",
                        10 to "10 minutes", 15 to "15 minutes", 30 to "30 minutes").forEach { (minutes, label) ->
                        FilterChip(
                            selected = settings.timeshiftMinutes == minutes,
                            onClick = { actions.updateSettings(settings.copy(timeshiftMinutes = minutes)) },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("The desktop records progressive streams (MP3, AAC, Ogg, FLAC) and HLS playlists (TS, fMP4, AAC) into the recordings/ folder with a .cue.txt track timeline, plays recordings back through libVLC, keeps a rolling on-disk time shift for the −15 s rewind and 'Save part of the stream', and writes the pre-recorded seconds in front of a recording.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(state.osSchedulingNote.ifBlank { "Scheduled recordings persist and run while the app is running." },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        if (show("Appearance", "theme dark light colors wallpaper")) {
            SettingsCard("Appearance", Icons.Filled.Tune) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark theme", style = MaterialTheme.typography.titleSmall)
                        Text("Follow RadioDroid Slop Edition's light (default) or dark Material 3 palette. Wallpaper dynamic colors are Android-only.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.darkTheme,
                        onCheckedChange = { actions.updateSettings(settings.copy(darkTheme = it)) })
                }
            }
        }

        if (show("Android Auto", "car cast android auto")) {
            SettingsCard("Android Auto", Icons.Filled.Info) {
                Text("Android Auto, Google Cast and the home-screen widget are Android platform integrations and are not available on desktop. The desktop app provides a native menu bar, tray/menu-bar icon, mini player and media keys instead.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (show("Advanced", "custom metadata srm suzuki recognition lyrics equalizer storage statistics log")) {
            SettingsCard("Advanced", Icons.Filled.Tune) {
                Text("Each station can use Automatic (ICY/ID3 plus bundled ScrobbleRadio connectors), CUSTOM (a JSON, XML or plain-text endpoint), or SRM_ONLY (Suzuki Recognition). SRM_ONLY fingerprints the built-in player's audio when the engine and the setting are available, and never substitutes stream or channel metadata.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Statistics", style = MaterialTheme.typography.titleSmall)
                        Text("The support metrics of the community directory.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { actions.openStatistics() }, shape = RoundedCornerShape(50)) {
                        Text("Statistics")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show log", style = MaterialTheme.typography.titleSmall)
                        Text("Read the log of the app. Privacy: the log can contain the name of the station and the title of the song. It stays on this device unless you share it yourself.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { actions.openDiagnostics() }, shape = RoundedCornerShape(50)) {
                        Text("Show log")
                    }
                }
            }
        }
    }
}

@Composable
private fun LastFmLoginForm(auth: AuthUi, actions: UiActions) {
    var username by remember { mutableStateOf(auth.lastFmUsername) }
    var password by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = username, onValueChange = { username = it },
            label = { Text("Last.fm username") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = password, onValueChange = { password = it },
            label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f))
        Button(
            onClick = { actions.connectLastFm(username.trim(), password); password = "" },
            enabled = !auth.busy && username.isNotBlank() && password.isNotEmpty()
        ) {
            if (auth.busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text("Connect")
        }
    }
}

@Composable
private fun ListenBrainzLoginForm(auth: AuthUi, actions: UiActions) {
    var username by remember { mutableStateOf(auth.listenBrainzUsername) }
    var token by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = username, onValueChange = { username = it },
            label = { Text("Username (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(value = token, onValueChange = { token = it },
            label = { Text("User token") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f))
        Button(
            onClick = { actions.connectListenBrainz(username.trim(), token.trim()); token = "" },
            enabled = !auth.busy && token.isNotBlank()
        ) {
            if (auth.busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text("Connect")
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
                modifier = Modifier.width(560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable the equalizer", style = MaterialTheme.typography.titleSmall)
                    }
                    Switch(checked = enabled, onCheckedChange = {
                        enabled = it
                        persist()
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pre-amplification", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(150.dp))
                    Slider(
                        value = preamp.toFloat(),
                        onValueChange = { preamp = it.toInt() },
                        onValueChangeFinished = { persist() },
                        valueRange = -range.toFloat()..range.toFloat()
                    )
                    Text(
                        (if (preamp >= 0) "+" else "") + "%.1f dB".format(preamp / 100.0),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(64.dp)
                    )
                }
                for (band in 0 until bands) {
                    val level = levels.getOrElse(band) { 0 }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (band < frequencies.size) {
                                val hz = frequencies[band]
                                if (hz >= 1000.0) {
                                    val khz = hz / 1000.0
                                    if (khz == khz.toLong().toDouble()) "${khz.toLong()} kHz" else "$khz kHz"
                                } else "${hz.toLong()} Hz"
                            } else "Band ${band + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(150.dp)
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
                            enabled = enabled
                        )
                        Text(
                            (if (level >= 0) "+" else "") + "%.1f".format(level / 100.0),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(64.dp)
                        )
                    }
                }
                Text("The levels are stored in millibel like on Android; the ten bands are the frequencies libVLC's equalizer offers.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
