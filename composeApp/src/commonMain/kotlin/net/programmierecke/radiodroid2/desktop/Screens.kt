package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val DAY_MON = 1
private const val DAY_TUE = 2
private const val DAY_WED = 4
private const val DAY_THU = 8
private const val DAY_FRI = 16
private const val DAY_SAT = 32
private const val DAY_SUN = 64
private const val DAY_EVERY = 127

private val DAY_OPTIONS = listOf(
    DAY_MON to "Mon", DAY_TUE to "Tue", DAY_WED to "Wed", DAY_THU to "Thu",
    DAY_FRI to "Fri", DAY_SAT to "Sat", DAY_SUN to "Sun"
)

private fun dayMaskText(mask: Int): String {
    val names = DAY_OPTIONS.filter { (mask and it.first) != 0 }.map { it.second }
    return if (names.isEmpty()) "No days" else names.joinToString(", ")
}

private fun stationChoices(state: UiState): List<StationUi> {
    val result = LinkedHashMap<String, StationUi>()
    for (s in state.favorites) result[s.key] = s
    for (s in state.importedStations) result[s.key] = s
    val np = state.nowPlaying
    if (!np.stationKey.isNullOrBlank() && !result.containsKey(np.stationKey)) {
        result[np.stationKey!!] = StationUi(key = np.stationKey, name = np.stationName.ifBlank { "Current station" }, subtitle = "")
    }
    return result.values.toList()
}

@Composable
private fun StationSelector(
    label: String,
    choices: List<StationUi>,
    selectedKey: String,
    onSelect: (StationUi?) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val selected = choices.firstOrNull { it.key == selectedKey }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(selected?.name ?: "Manual station / stream URL", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Manual station / stream URL") }, onClick = { onSelect(null); open = false })
                choices.forEach { station ->
                    DropdownMenuItem(text = { Text(station.name) }, onClick = { onSelect(station); open = false })
                }
            }
        }
    }
}

@Composable
private fun DayChips(mask: Int, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Days", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DAY_OPTIONS.forEach { (bit, label) ->
                FilterChip(
                    selected = (mask and bit) != 0,
                    onClick = { onChange(mask xor bit) },
                    label = { Text(label) }
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Alarm

@Composable
internal fun AlarmScreen(state: UiState, actions: UiActions) {
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AlarmUi?>(null) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(plural(state.alarms.size, "alarm", "alarms"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { editing = null; editorOpen = true }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add alarm")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Radio alarms start the chosen station at the set time while RadioDroid Desktop is running.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        if (state.alarms.isEmpty()) {
            EmptyState(Icons.Filled.AccessAlarm, "No alarms yet",
                "Add a radio alarm to wake up or tune in to a station at a chosen time.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(state.alarms, key = { it.id }) { alarm ->
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.AccessAlarm, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${pad2(alarm.hour)}:${pad2(alarm.minute)}",
                                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text(alarm.stationName.ifBlank { alarm.streamUrl },
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (if (!alarm.repeating) "Once" else if (alarm.weekDays == 0 || alarm.weekDays == DAY_EVERY) "Every day" else dayMaskText(alarm.weekDays)) +
                                        if (alarm.nextFireAtMillis > 0L) " · next ${formatTimestamp(alarm.nextFireAtMillis)}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = alarm.enabled, onCheckedChange = { actions.toggleAlarm(alarm.id, it) })
                            IconButton(onClick = { editing = alarm; editorOpen = true }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit alarm")
                            }
                            IconButton(onClick = { actions.deleteAlarm(alarm.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete alarm")
                            }
                        }
                    }
                }
            }
        }
    }
    if (editorOpen) {
        AlarmEditorDialog(state, actions, editing, onDismiss = { editorOpen = false; editing = null })
    }
}

@Composable
private fun AlarmEditorDialog(state: UiState, actions: UiActions, existing: AlarmUi?, onDismiss: () -> Unit) {
    val choices = remember(state.favorites, state.importedStations, state.nowPlaying.stationKey) { stationChoices(state) }
    var stationKey by remember { mutableStateOf(existing?.stationKey ?: "") }
    var manualName by remember { mutableStateOf(if (existing != null && choices.none { it.key == existing.stationKey }) existing.stationName else "") }
    var manualUrl by remember { mutableStateOf(if (existing != null && choices.none { it.key == existing.stationKey }) existing.streamUrl else "") }
    var hour by remember { mutableStateOf((existing?.hour ?: 7).toString()) }
    var minute by remember { mutableStateOf((existing?.minute ?: 0).toString()) }
    var repeating by remember { mutableStateOf(existing?.repeating ?: true) }
    var mask by remember { mutableStateOf(existing?.weekDays?.takeIf { it != 0 } ?: DAY_EVERY) }
    val selectedStation = choices.firstOrNull { it.key == stationKey }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add alarm" else "Edit alarm") },
        text = {
            Column(modifier = Modifier.width(520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StationSelector("Station", choices, stationKey) {
                    stationKey = it?.key ?: ""
                }
                if (selectedStation == null) {
                    OutlinedTextField(value = manualName, onValueChange = { manualName = it },
                        label = { Text("Station name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = manualUrl, onValueChange = { manualUrl = it },
                        label = { Text("Stream URL (http/https)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = hour, onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour (0-23)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = minute, onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text("Minute (0-59)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Repeat", style = MaterialTheme.typography.titleSmall)
                        Text(if (repeating) "Weekly on the selected days" else "One time only",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = repeating, onCheckedChange = { repeating = it })
                }
                if (repeating) DayChips(mask) { mask = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = (hour.toIntOrNull() ?: 7).coerceIn(0, 23)
                    val m = (minute.toIntOrNull() ?: 0).coerceIn(0, 59)
                    actions.saveAlarm(AlarmUi(
                        id = existing?.id ?: 0,
                        stationKey = selectedStation?.key ?: "",
                        stationName = selectedStation?.name ?: manualName.trim(),
                        streamUrl = manualUrl.trim(),
                        hour = h,
                        minute = m,
                        repeating = repeating,
                        weekDays = if (repeating) mask else 0,
                        enabled = existing?.enabled ?: true
                    ))
                    onDismiss()
                },
                enabled = (selectedStation != null) || (manualName.isNotBlank() && manualUrl.isNotBlank())
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// -------------------------------------------------------------- Recordings

@Composable
internal fun RecordingsScreen(state: UiState, actions: UiActions) {
    var programTitle by remember { mutableStateOf("") }
    var saveMenuOpen by remember { mutableStateOf(false) }
    val buffered = state.timeshiftBufferedMillis
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Stream recording", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                if (state.recordingActive) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFE53935)))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(state.recordingTitle.ifBlank { state.recordingStationName },
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatDuration(state.recordingElapsedSeconds)} · ${formatBytes(state.recordingBytes)} · ${state.recordingNote}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = { actions.stopRecording() }) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop")
                        }
                    }
                } else {
                    val canRecord = state.nowPlaying.stationKey != null && !state.nowPlaying.recordingPlayback
                    Text(
                        if (canRecord)
                            "Ready to record: ${state.nowPlaying.stationName}"
                        else "Play a live station to start recording.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = programTitle,
                            onValueChange = { programTitle = it },
                            label = { Text("Programme name (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (!canRecord) {
                            FilledTonalButton(onClick = { actions.selectTab(AppTab.STATIONS) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Browse stations")
                            }
                        }
                        Button(
                            onClick = { actions.startRecording(programTitle.trim()); programTitle = "" },
                            enabled = canRecord
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Record")
                        }
                    }
                    if (state.recordingNote.isNotBlank()) {
                        Text(state.recordingNote, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("Saved in recordings/ with a .cue.txt track timeline.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        // The time shift panel, as the Recordings page of the Android player.
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Time shift", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    if (!state.timeshiftOn) "The buffer of the time shift is switched off"
                    else if (buffered >= 1000L) "${formatTimeshift(buffered)} in the buffer"
                    else "Nothing in the buffer yet",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.timeshiftOn && buffered >= 30_000L) {
                    Box {
                        OutlinedButton(onClick = { saveMenuOpen = true }, shape = RoundedCornerShape(50)) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save part of the stream")
                        }
                        DropdownMenu(expanded = saveMenuOpen, onDismissRequest = { saveMenuOpen = false }) {
                            for (minutes in listOf(5, 10, 15)) {
                                if (buffered >= minutes * 60_000L) {
                                    DropdownMenuItem(
                                        text = { Text("Save the last $minutes min") },
                                        onClick = {
                                            saveMenuOpen = false
                                            actions.saveTimeshiftClip(minutes)
                                        }
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Save everything in the buffer (${formatTimeshift(buffered)})") },
                                onClick = {
                                    saveMenuOpen = false
                                    actions.saveTimeshiftClip(0)
                                }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (state.recordings.isEmpty()) {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyState(Icons.Filled.Mic, "No recordings yet",
                    "Start a station to record live audio, or open Scheduled recordings to record automatically.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { actions.selectTab(AppTab.STATIONS) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browse stations")
                    }
                    OutlinedButton(onClick = { actions.selectTab(AppTab.SCHEDULED) }) {
                        Text("Scheduled recordings")
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(state.recordings, key = { it.id }) { recording ->
                    RecordingCard(recording, state, actions)
                }
            }
        }
    }
}

internal fun formatTimeshift(millis: Long): String {
    val totalSeconds = millis / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return when {
        minutes >= 1L && seconds == 0L -> "${minutes} min"
        else -> "${minutes}:${pad2(seconds.toInt())}"
    }
}

@Composable
private fun RecordingCard(recording: RecordingUi, state: UiState, actions: UiActions) {
    var expanded by remember(recording.id) { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(recording.fileName.ifBlank { recording.title },
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${recording.stationName} · ${formatTimestamp(recording.startedAtMillis)} · ${formatBytes(recording.sizeBytes)} · ${recording.status.lowercase()}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (recording.detail.isNotBlank() && recording.status != "RECORDED") {
                        Text(recording.detail, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (recording.playing) {
                    IconButton(onClick = { actions.stopPlayback() }) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop recording playback")
                    }
                } else {
                    IconButton(onClick = { actions.playRecording(recording.id) }, enabled = recording.exists) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play recording")
                    }
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Filled.Close else Icons.Filled.Info, contentDescription = "Recording timeline")
                }
                IconButton(onClick = { actions.deleteRecording(recording.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete recording")
                }
            }
            if (expanded) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        if (recording.timeline.isEmpty()) {
                            Text("No track markers in the cue sheet.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            recording.timeline.forEach { entry ->
                                Text(entry.text, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------- scheduled recordings

@Composable
internal fun ScheduledScreen(state: UiState, actions: UiActions) {
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ScheduleUi?>(null) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(plural(state.schedules.size, "schedule", "schedules"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { editing = null; editorOpen = true }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add schedule")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Schedule daily, weekly, or one-time recordings of your favorite stations.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.osSchedulingNote.isNotBlank()) {
            Text(
                state.osSchedulingNote,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        if (state.schedules.isEmpty()) {
            EmptyState(Icons.Filled.Mic, "No scheduled recordings",
                "Schedule a daily, weekly or one-time recording of your favorite stations.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(state.schedules, key = { it.uid }) { schedule ->
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.AccessAlarm, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(schedule.stationName.ifBlank { schedule.streamUrl },
                                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(schedule.summary, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (schedule.inProgress) {
                                    Text("Recording now...", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error)
                                }
                            }
                            TextButton(onClick = { actions.runScheduleNow(schedule.uid) }, enabled = !schedule.inProgress) {
                                Text("Record now")
                            }
                            Switch(checked = schedule.enabled, onCheckedChange = { actions.toggleSchedule(schedule.uid, it) })
                            IconButton(onClick = { editing = schedule; editorOpen = true }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit schedule")
                            }
                            IconButton(onClick = { actions.deleteSchedule(schedule.uid) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete schedule")
                            }
                        }
                    }
                }
            }
        }
    }
    if (editorOpen) {
        ScheduleEditorDialog(state, actions, editing, onDismiss = { editorOpen = false; editing = null })
    }
}

@Composable
private fun ScheduleEditorDialog(state: UiState, actions: UiActions, existing: ScheduleUi?, onDismiss: () -> Unit) {
    val choices = remember(state.favorites, state.importedStations, state.nowPlaying.stationKey) { stationChoices(state) }
    val known = existing != null && choices.any { it.key == existing.stationKey }
    var stationKey by remember { mutableStateOf(existing?.stationKey ?: "") }
    var manualName by remember { mutableStateOf(if (existing != null && !known) existing.stationName else "") }
    var manualUrl by remember { mutableStateOf(if (existing != null && !known) existing.streamUrl else "") }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: "DAILY") }
    var hour by remember { mutableStateOf((existing?.hour ?: 8).toString()) }
    var minute by remember { mutableStateOf((existing?.minute ?: 0).toString()) }
    var duration by remember { mutableStateOf((existing?.durationMinutes ?: 60).toString()) }
    var paddingBefore by remember { mutableStateOf((existing?.paddingBeforeSeconds ?: 0).toString()) }
    var paddingAfter by remember { mutableStateOf((existing?.paddingAfterSeconds ?: 0).toString()) }
    var mask by remember { mutableStateOf(existing?.daysOfWeek?.takeIf { it != 0 } ?: DAY_EVERY) }
    val selectedStation = choices.firstOrNull { it.key == stationKey }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add recording schedule" else "Edit recording schedule") },
        text = {
            Column(modifier = Modifier.width(540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StationSelector("Station", choices, stationKey) { stationKey = it?.key ?: "" }
                if (selectedStation == null) {
                    OutlinedTextField(value = manualName, onValueChange = { manualName = it },
                        label = { Text("Station name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = manualUrl, onValueChange = { manualUrl = it },
                        label = { Text("Stream URL (http/https)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = title, onValueChange = { title = it },
                    label = { Text("Programme title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("DAILY" to "Daily", "WEEKLY" to "Weekly", "ONE_TIME" to "Once").forEach { (value, label) ->
                        FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = hour, onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour (0-23)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = minute, onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text("Minute (0-59)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit).take(4) },
                        label = { Text("Minutes") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = paddingBefore, onValueChange = { paddingBefore = it.filter(Char::isDigit).take(3) },
                        label = { Text("Padding before (s)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = paddingAfter, onValueChange = { paddingAfter = it.filter(Char::isDigit).take(3) },
                        label = { Text("Padding after (s)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                if (kind == "WEEKLY") DayChips(mask) { mask = it }
                Text("A one-time schedule starts at the next occurrence of that time. Scheduled recordings run while the desktop app is open.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    actions.saveSchedule(ScheduleUi(
                        uid = existing?.uid ?: 0,
                        stationKey = selectedStation?.key ?: "",
                        stationName = selectedStation?.name ?: manualName.trim(),
                        streamUrl = manualUrl.trim(),
                        title = title.trim(),
                        kind = kind,
                        hour = (hour.toIntOrNull() ?: 8).coerceIn(0, 23),
                        minute = (minute.toIntOrNull() ?: 0).coerceIn(0, 59),
                        durationMinutes = (duration.toIntOrNull() ?: 60).coerceIn(1, 1440),
                        daysOfWeek = if (kind == "WEEKLY") mask else DAY_EVERY,
                        enabled = existing?.enabled ?: true,
                        paddingBeforeSeconds = (paddingBefore.toIntOrNull() ?: 0).coerceIn(0, 600),
                        paddingAfterSeconds = (paddingAfter.toIntOrNull() ?: 0).coerceIn(0, 600)
                    ))
                    onDismiss()
                },
                enabled = (selectedStation != null) || (manualName.isNotBlank() && manualUrl.isNotBlank())
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------- import / add ------

/** The Radio Browser directory statistics, as Android's Statistics screen. */
@Composable
internal fun StatisticsScreen(state: UiState, actions: UiActions) {
    val statistics = state.statistics
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Support metrics of the community directory", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { actions.openStatistics() }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Refresh")
            }
        }
        if (!statistics.mirror.isNullOrBlank()) {
            Text("Mirror: ${statistics.mirror}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        when {
            statistics.loading -> CircularProgressIndicator(modifier = Modifier.size(28.dp))
            statistics.error != null -> EmptyState(Icons.Filled.Error, "Radio Browser could not be reached",
                statistics.error)
            statistics.rows.isEmpty() -> EmptyState(Icons.Filled.Public, "No statistics yet",
                "Press Refresh to load the support metrics of the Radio Browser directory.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(statistics.rows, key = { it.name }) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(row.name, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f))
                        Text(row.value, style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

/** The in-app log viewer, as Android's "Show log" screen. */
@Composable
internal fun DiagnosticsScreen(state: UiState, actions: UiActions) {
    val diagnostics = state.diagnostics
    var filter by remember { mutableStateOf(diagnostics.filter) }
    val visible = remember(diagnostics.lines, filter) {
        if (filter.isBlank()) diagnostics.lines
        else diagnostics.lines.filter { it.text.contains(filter.trim(), ignoreCase = true) }
    }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("Log level", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf(
                "off" to "Off", "normal" to "Normal",
                "verbose" to "Verbose", "all" to "All"
            ).forEach { (value, label) ->
                FilterChip(
                    selected = diagnostics.level == value,
                    onClick = { actions.setDiagnosticsLevel(value) },
                    label = { Text(label) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(50),
                placeholder = { Text("Filter by tag or text") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
            )
            OutlinedButton(onClick = { actions.refreshDiagnostics() }, shape = RoundedCornerShape(50)) {
                Text("Refresh")
            }
            OutlinedButton(onClick = { actions.clearDiagnostics() }, shape = RoundedCornerShape(50)) {
                Text("Clear")
            }
            OutlinedButton(onClick = { actions.shareDiagnostics() }, shape = RoundedCornerShape(50)) {
                Text("Share")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Privacy: the log can contain the name of the station and the title of the song. It stays on this device unless you share it yourself.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        if (visible.isEmpty()) {
            EmptyState(Icons.Filled.Info,
                if (filter.isBlank()) "The log is empty.\nPlay something and come back."
                else "Nothing in the log matches the filter.",
                if (filter.isBlank()) "The lines of the app land here, redacted: no account, no key, no stream address."
                else "Try another word or clear the filter.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(visible, key = { "${it.timestampMillis}-${it.text.hashCode()}" }) { line ->
                    Text(
                        line.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (line.severity) {
                            "ERROR" -> MaterialTheme.colorScheme.error
                            "WARN" -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ImportScreen(state: UiState, actions: UiActions) {
    var url by remember { mutableStateOf("") }
    var xtreamOpen by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Import stations", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Supported sources: extended M3U/M3U8, PLS, OPML and Radio Browser JSON from a file or a URL; Xtream Codes accounts; and the four Radio Browser top lists. Stations are merged into Imported Stations without duplicates.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { actions.importFromFile() }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("File")
                    }
                    Button(onClick = { xtreamOpen = true }) {
                        Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Xtream")
                    }
                    Button(onClick = { actions.importTopCategories() }) {
                        Icon(Icons.Filled.List, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Top categories")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = url, onValueChange = { url = it },
                        label = { Text("Playlist URL (http/https)") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { actions.importFromUrl(url) }, enabled = url.isNotBlank()) { Text("Import URL") }
                }
                if (state.importNote.isNotBlank()) {
                    Text(state.importNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        Text("The Xtream account is used once for the import and is never stored. Imported stations are grouped in the folder tree under Imported Playlists; re-importing the same account refreshes them in place. 'Near me' stays an Android-only source because it needs the location of the device.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${state.importedStations.size} imported station(s)", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { actions.selectTab(AppTab.IMPORTED) }) { Text("Open Imported Stations") }
        }
    }
    if (xtreamOpen) {
        XtreamLoginDialog(actions, onDismiss = { xtreamOpen = false })
    }
}

@Composable
private fun XtreamLoginDialog(actions: UiActions, onDismiss: () -> Unit) {
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xtream") },
        text = {
            Column(modifier = Modifier.width(460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("An Xtream Codes account: the server address, the user name and the password. The live channels of the account become stations; the account is never stored.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = server, onValueChange = { server = it },
                    label = { Text("Server address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it },
                    label = { Text("User name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = password, onValueChange = { password = it },
                    label = { Text("Password") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    actions.importFromXtream(server.trim(), username.trim(), password)
                    onDismiss()
                },
                enabled = server.isNotBlank() && username.isNotBlank() && password.isNotEmpty()
            ) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun AddStationScreen(state: UiState, actions: UiActions) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var homepage by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Add a station that is not in the Radio Browser directory. It is saved under Imported Stations and can be played, favorited and edited like any other station.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Station name") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Stream URL (http/https)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = homepage, onValueChange = { homepage = it }, label = { Text("Homepage (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { actions.addStation(name, url, homepage) }, enabled = name.isNotBlank() && url.isNotBlank()) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add station")
            }
            OutlinedButton(onClick = { actions.selectTab(AppTab.IMPORTED) }) { Text("Imported Stations") }
        }
        if (state.importNote.isNotBlank()) {
            Text(state.importNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
internal fun ImportedStationsScreen(state: UiState, actions: UiActions) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${state.importedStations.size} imported", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { actions.selectTab(AppTab.ADD_STATION) }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add station")
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { actions.selectTab(AppTab.IMPORT) }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import")
            }
        }
        Spacer(Modifier.height(8.dp))
        if (state.importedStations.isEmpty()) {
            EmptyState(Icons.Filled.FileDownload, "No imported stations yet",
                "Import an M3U, PLS, OPML or JSON playlist, or add a station manually.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                itemsIndexed(state.importedStations, key = { index, item -> "imported-${item.key}#$index" }) { _, station ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) { StationCard(station, state, actions) }
                        IconButton(onClick = { actions.removeImportedStation(station.key) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove imported station")
                        }
                    }
                }
            }
        }
    }
}
