package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Compact always-on-top mini player. It uses the same Material 3 colour
 * scheme, artwork tile and controls as the main window so the Slop Edition
 * visual identity stays intact.
 */
@Composable
fun MiniPlayerContent(state: UiState, actions: UiActions) {
    val np = state.nowPlaying
    RadioDroidTheme(state.settings.darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkBox(
                        path = np.artworkPath,
                        size = 62,
                        modifier = Modifier
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            np.title.ifBlank { if (np.stationName.isNotBlank()) np.stationName else "Nothing playing" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            nowPlayingSecondaryText(np, "Choose a station to start listening"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val dot = when {
                                np.isPlaying -> Color(0xFF6BD68B)
                                np.error != null -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Box(
                                modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50))
                                    .background(dot)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                np.playbackState,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (np.qualitySummary.isNotBlank()) {
                                Text(
                                    " · ${np.qualitySummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            actions.setMiniPlayerOpen(false)
                            actions.setNowPlayingExpanded(true)
                        },
                        enabled = np.stationKey != null
                    ) {
                        Icon(Icons.Filled.OpenInFull, contentDescription = "Open now playing details")
                    }
                    IconButton(onClick = { actions.setMiniPlayerOpen(false) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close mini player")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (state.settings.rewindInMiniPlayer && !np.recordingPlayback && !np.archivePlayback) {
                        IconButton(
                            onClick = { actions.rewindOrGoLive() },
                            enabled = np.stationKey != null
                                && (np.behindLive || state.timeshiftBufferedMillis >= 17_000L)
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = if (np.behindLive) "Go to live" else "Rewind 15 seconds"
                            )
                        }
                    }
                    val transportEnabled = np.stationKey != null &&
                        (np.isPlaying || np.isPaused || np.playbackState == "Error" || np.playbackState == "Finished") &&
                        !playbackIsTransitioning(np)
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = if (transportEnabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        IconButton(
                            onClick = { actions.togglePlayPause() },
                            enabled = transportEnabled,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                if (np.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (np.isPlaying) "Pause" else "Play",
                                tint = if (transportEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { actions.setMuted(!state.muted) }) {
                        Icon(
                            if (state.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = if (state.muted) "Unmute" else "Mute"
                        )
                    }
                    VolumeSlider(
                        volume = state.volume,
                        onVolumeChange = { actions.setVolume(it) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${state.volume}%",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(34.dp)
                    )
                    if (np.stationKey != null) {
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More playback actions")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (!np.recordingPlayback && !np.archivePlayback) {
                                    DropdownMenuItem(
                                        text = { Text("Reconnect") },
                                        leadingIcon = { Icon(Icons.Filled.Replay, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            actions.reconnect()
                                        }
                                    )
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(
                                    text = { Text("Stop") },
                                    leadingIcon = { Icon(Icons.Filled.Stop, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        actions.stopPlayback()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
