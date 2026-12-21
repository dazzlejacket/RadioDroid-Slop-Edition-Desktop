package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF7CC4FA),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF0A4C6E),
    onPrimaryContainer = Color(0xFFCDE8FF),
    secondary = Color(0xFFF2B84B),
    onSecondary = Color(0xFF3F2A00),
    secondaryContainer = Color(0xFF5A4100),
    onSecondaryContainer = Color(0xFFFFDF9E),
    background = Color(0xFF0E1318),
    onBackground = Color(0xFFE2E6EB),
    surface = Color(0xFF151B22),
    onSurface = Color(0xFFE2E6EB),
    surfaceVariant = Color(0xFF202832),
    onSurfaceVariant = Color(0xFFB7C2CE),
    outline = Color(0xFF5A6673),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF00658F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC9E7FF),
    onPrimaryContainer = Color(0xFF001E2E),
    secondary = Color(0xFF7A5900),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDF9E),
    onSecondaryContainer = Color(0xFF271900),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF181C20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181C20),
    surfaceVariant = Color(0xFFE4EAF0),
    onSurfaceVariant = Color(0xFF41484F),
    outline = Color(0xFF71787F),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

@Composable
fun RadioDroidTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkScheme else LightScheme, content = content)
}

@Composable
fun RadioDroidApp(state: UiState, actions: UiActions) {
    RadioDroidTheme(state.settings.darkTheme) {
        Scaffold(
            topBar = { AppTopBar(state, actions) },
            bottomBar = { NowPlayingBar(state, actions) }
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                AppNavigationRail(state, actions)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.tab) {
                        AppTab.BROWSE -> BrowseScreen(state, actions)
                        AppTab.FAVORITES -> FavoritesScreen(state, actions)
                        AppTab.HISTORY -> HistoryScreen(state, actions)
                        AppTab.SETTINGS -> SettingsScreen(state, actions)
                    }
                }
            }
        }
        if (state.nowPlayingExpanded) {
            NowPlayingDialog(state, actions)
        }
        if (state.customMetadata.open) {
            CustomMetadataDialog(state.customMetadata, actions)
        }
    }
}

@Composable
private fun AppTopBar(state: UiState, actions: UiActions) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("RadioDroid", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Live internet radio - Radio Browser directory",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.weight(1f))
            val status = state.statusMessage
            if (!status.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            status,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Dismiss message",
                            modifier = Modifier.size(16.dp).clickable { actions.clearStatus() },
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavigationRail(state: UiState, actions: UiActions) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        header = {
            Spacer(Modifier.height(6.dp))
        }
    ) {
        RailItem(AppTab.BROWSE, Icons.Filled.LibraryMusic, state, actions)
        RailItem(AppTab.FAVORITES, Icons.Filled.Favorite, state, actions)
        RailItem(AppTab.HISTORY, Icons.Filled.History, state, actions)
        RailItem(AppTab.SETTINGS, Icons.Filled.Settings, state, actions)
    }
}

@Composable
private fun RailItem(tab: AppTab, icon: ImageVector, state: UiState, actions: UiActions) {
    NavigationRailItem(
        selected = state.tab == tab,
        onClick = { actions.selectTab(tab) },
        icon = { Icon(icon, contentDescription = tab.label) },
        label = { Text(tab.label) }
    )
}

@Composable
private fun BrowseScreen(state: UiState, actions: UiActions) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { actions.search(it) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search live stations by name, genre, country...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { actions.search("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            keyboardOptions = KeyboardOptions.Default,
            keyboardActions = KeyboardActions(onSearch = { actions.search(state.searchQuery) })
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrowseChip(BrowseKind.TOP_CLICK, Icons.Filled.Whatshot, state, actions)
            BrowseChip(BrowseKind.TOP_VOTE, Icons.Filled.TrendingUp, state, actions)
            BrowseChip(BrowseKind.TRENDING, Icons.Filled.Public, state, actions)
            Spacer(Modifier.weight(1f))
            if (!state.stationsMirror.isNullOrBlank()) {
                Text(
                    (if (state.stationsFromCache) "Cached result from " else "Live from ") + state.stationsMirror,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { actions.browse(state.browseKind) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload stations")
            }
        }
        if (state.stationsLoading) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        val error = state.stationsError
        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(10.dp))
                    Text(error, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    FilledTonalButton(onClick = {
                        if (state.browseKind == BrowseKind.SEARCH) actions.search(state.searchQuery)
                        else actions.browse(state.browseKind)
                    }) { Text("Try again") }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (state.stations.isEmpty() && !state.stationsLoading) {
            EmptyState(
                icon = Icons.Filled.Radio,
                title = if (state.searchQuery.isNotBlank()) "No stations match your search" else "No stations loaded yet",
                text = "Search the live Radio Browser directory or pick one of the top lists above."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                itemsIndexed(state.stations, key = { index, item -> "${item.key}#$index" }) { _, station ->
                    StationCard(station, state, actions)
                }
            }
        }
    }
}

@Composable
private fun BrowseChip(kind: BrowseKind, icon: ImageVector, state: UiState, actions: UiActions) {
    FilterChip(
        selected = state.browseKind == kind,
        onClick = { actions.browse(kind) },
        label = { Text(kind.label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
    )
}

@Composable
private fun FavoritesScreen(state: UiState, actions: UiActions) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Favourites", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Text(
                "${state.favorites.size} saved",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        if (state.favorites.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.FavoriteBorder,
                title = "No favourites yet",
                text = "Tap the heart on a station in Browse to keep it here."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                itemsIndexed(state.favorites, key = { index, item -> "fav-${item.key}#$index" }) { _, station ->
                    StationCard(station, state, actions)
                }
            }
        }
    }
}

@Composable
private fun StationCard(station: StationUi, state: UiState, actions: UiActions) {
    val isCurrent = state.nowPlaying.stationKey == station.key
    val isPlayingThis = isCurrent && state.nowPlaying.isPlaying
    val favorite = station.key in state.favoriteKeys
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = if (isCurrent) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isCurrent) Icons.Filled.MusicNote else Icons.Filled.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    station.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (station.subtitle.isNotBlank()) {
                    Text(
                        station.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (station.hls) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        "HLS",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            IconButton(onClick = { actions.toggleFavorite(station.key) }) {
                Icon(
                    if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (favorite) "Remove favourite" else "Add favourite",
                    tint = if (favorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { actions.openMetadataEditor(station.key) }) {
                Icon(
                    Icons.Filled.Tune,
                    contentDescription = "Metadata source",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(2.dp))
            Button(
                onClick = {
                    if (isCurrent && (state.nowPlaying.isPlaying || state.nowPlaying.isPaused)) {
                        actions.togglePlayPause()
                    } else {
                        actions.selectStation(station.key)
                    }
                },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    if (isPlayingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isPlayingThis) "Pause" else if (isCurrent && state.nowPlaying.isPaused) "Resume" else "Play")
            }
        }
    }
}

@Composable
private fun HistoryScreen(state: UiState, actions: UiActions) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Listening history", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Text(
                "${state.history.size} tracks",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            if (state.history.isNotEmpty()) {
                OutlinedButton(onClick = { actions.clearHistory() }) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear history")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (state.history.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.History,
                title = "Nothing heard yet",
                text = "Tracks recognised while listening are recorded here with their metadata source."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                itemsIndexed(state.history, key = { index, item -> "hist-$index-${item.startedAtMillis}" }) { _, item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (item.title.isNotBlank() && item.artist.isNotBlank()) "${item.title} - ${item.artist}"
                                    else item.title.ifBlank { item.artist.ifBlank { "Unknown track" } },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        if (item.stationName.isNotBlank()) append(item.stationName)
                                        if (item.source.isNotBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(item.source)
                                        }
                                        if (item.rule.isNotBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(item.rule)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                formatTimestamp(item.startedAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(state: UiState, actions: UiActions) {
    val settings = state.settings
    val auth = state.auth
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)

        SettingsCard("Appearance", Icons.Filled.Tune) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dark theme", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Use the dark Material 3 colour scheme.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.darkTheme,
                    onCheckedChange = { actions.updateSettings(settings.copy(darkTheme = it)) }
                )
            }
        }

        SettingsCard("Audio backend", Icons.Filled.MusicNote) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (state.vlcAvailable) Icons.Filled.Check else Icons.Filled.Error,
                    contentDescription = null,
                    tint = if (state.vlcAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(state.vlcBackend, style = MaterialTheme.typography.bodyMedium)
                    state.vlcError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        "Playback goes through libVLC (VLCJ); stream recovery is owned by RadioDroid's ReconnectController.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (state.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.clickable { actions.setMuted(!state.muted) }
                )
                Spacer(Modifier.width(8.dp))
                Slider(
                    value = state.volume.toFloat(),
                    onValueChange = { actions.setVolume(it.toInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
                Text("${state.volume}%", style = MaterialTheme.typography.labelMedium)
            }
            if (state.platformNote.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    state.platformNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SettingsCard("Last.fm scrobbling", Icons.Filled.LibraryMusic) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (auth.lastFmConnected) "Connected as ${auth.lastFmUsername.ifBlank { "Last.fm user" }}"
                        else "Not connected",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        if (auth.lastFmHasApiKey) "Last.fm API key is configured in this build."
                        else "No Last.fm API key configured. Provide LASTFM_API_KEY or local.properties.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.lastFmEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(lastFmEnabled = it)) },
                    enabled = auth.lastFmConnected || settings.lastFmEnabled
                )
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
                    Text(
                        "Session key stored in ${auth.vaultDescription.ifBlank { "the local credential vault" }}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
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
                    Text(
                        "Submit now-playing and single listens using a ListenBrainz user token.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.listenBrainzEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(listenBrainzEnabled = it)) },
                    enabled = auth.listenBrainzConnected || settings.listenBrainzEnabled
                )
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
                    Text(
                        "User token stored in ${auth.vaultDescription.ifBlank { "the local credential vault" }}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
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

        SettingsCard("Track matching, artwork & connectors", Icons.Filled.Album) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Use Last.fm for album artwork", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Falls back to MusicBrainz Cover Art Archive when Last.fm has no cover.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.useLastFmArtwork,
                    onCheckedChange = { actions.updateSettings(settings.copy(useLastFmArtwork = it)) }
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ScrobbleRadio station connectors", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Automatic mode uses the bundled 119-station catalogue (exact stream URL or " +
                            "unambiguous homepage host) with its metadata cleaning and filter words when " +
                            "the stream's ICY data is missing or stale. SRM_ONLY is disabled and never " +
                            "falls back to channel metadata.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.scrobbleRadioEnabled,
                    onCheckedChange = { actions.updateSettings(settings.copy(scrobbleRadioEnabled = it)) }
                )
            }
            Spacer(Modifier.height(10.dp))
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
                steps = 20
            )
            Text(
                "The ported RadioDroid scrobble policy also requires at least half the track length when a service reports one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsCard("Scrobble activity", Icons.Filled.Check) {
            if (state.scrobbles.isEmpty()) {
                Text(
                    "No now-playing or scrobble requests have been sent yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                            tint = if (record.status == "accepted") Color(0xFF6BD68B)
                            else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${record.service} · ${record.action} · ${record.status}",
                                style = MaterialTheme.typography.labelMedium
                            )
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
                        Text(
                            formatTimestamp(record.timestampMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        SettingsCard("Android and desktop migration", Icons.Filled.FileDownload) {
            Text(
                "Export a RadioDroid portable backup (.rdbackup): favourites and metadata source settings " +
                    "plus desktop settings and history, readable by RadioDroid on Android. Passwords, " +
                    "session keys and tokens are never exported; Android's encrypted credential section " +
                    "is not imported, so sign in again on a new device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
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
                Text(
                    state.backupNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        SettingsCard("Custom station metadata", Icons.Filled.Tune) {
            Text(
                "Each station can use Automatic (its stream's ICY/ID3 metadata plus bundled ScrobbleRadio " +
                    "connectors when matched), CUSTOM (a JSON, XML or plain-text endpoint), or SRM_ONLY. " +
                    "SRM_ONLY (Suzuki Recognition) is disabled in this desktop build and never substitutes " +
                    "stream or channel metadata. Open the tune icon on a station or the Now playing panel " +
                    "to configure it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LastFmLoginForm(auth: AuthUi, actions: UiActions) {
    var username by remember { mutableStateOf(auth.lastFmUsername) }
    var password by remember { mutableStateOf("") }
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
        Button(
            onClick = {
                actions.connectLastFm(username.trim(), password)
                password = ""
            },
            enabled = !auth.busy && username.isNotBlank() && password.isNotEmpty()
        ) {
            if (auth.busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Text("Connect")
            }
        }
    }
}

@Composable
private fun ListenBrainzLoginForm(auth: AuthUi, actions: UiActions) {
    var username by remember { mutableStateOf(auth.listenBrainzUsername) }
    var token by remember { mutableStateOf("") }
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
        Button(
            onClick = {
                actions.connectListenBrainz(username.trim(), token.trim())
                token = ""
            },
            enabled = !auth.busy && token.isNotBlank()
        ) {
            if (auth.busy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Text("Connect")
            }
        }
    }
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
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun NowPlayingBar(state: UiState, actions: UiActions) {
    val np = state.nowPlaying
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            np.error?.let { error ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Error, contentDescription = null, modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkBox(
                    path = np.artworkPath,
                    size = 64,
                    modifier = Modifier.clickable(enabled = np.stationKey != null) {
                        actions.setNowPlayingExpanded(true)
                    }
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
                        buildString {
                            if (np.artist.isNotBlank()) append(np.artist)
                            if (np.stationName.isNotBlank() && np.stationName != np.title) {
                                if (isNotEmpty()) append(" · ")
                                append(np.stationName)
                            }
                            if (isEmpty()) append("Choose a station to start listening")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val playingColor = when {
                            np.isPlaying -> Color(0xFF6BD68B)
                            np.playbackState.startsWith("Reconnecting") || np.playbackState == "Connecting" -> MaterialTheme.colorScheme.secondary
                            np.error != null -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(playingColor))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            np.playbackState,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (np.source.isNotBlank()) {
                            Text(
                                " · ${np.source}" + if (np.freshness.isNotBlank()) " (${np.freshness})" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (np.stationKey != null && np.minimumSeconds > 0) {
                            Text(
                                " · ${np.listenedSeconds}s / ${np.minimumSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { actions.togglePlayPause() },
                    enabled = np.stationKey != null && np.playbackState != "Stopped"
                ) {
                    Icon(
                        if (np.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (np.isPlaying) "Pause" else "Play"
                    )
                }
                IconButton(onClick = { actions.stopPlayback() }, enabled = np.stationKey != null) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop")
                }
                IconButton(onClick = { actions.reconnect() }, enabled = np.stationKey != null) {
                    Icon(Icons.Filled.Replay, contentDescription = "Reconnect")
                }
                Spacer(Modifier.width(6.dp))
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
                    modifier = Modifier.width(110.dp)
                )
                Text("${state.volume}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(38.dp))
                IconButton(
                    onClick = { actions.setMiniPlayerOpen(true) },
                    enabled = np.stationKey != null
                ) {
                    Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Open mini player")
                }
                IconButton(
                    onClick = { actions.setNowPlayingExpanded(true) },
                    enabled = np.stationKey != null
                ) {
                    Icon(Icons.Filled.Info, contentDescription = "Now playing details")
                }
            }
        }
    }
}

@Composable
internal fun ArtworkBox(path: String?, size: Int, modifier: Modifier = Modifier) {
    val bitmap = rememberImageFromFile(path)
    Box(
        modifier = modifier.size(size.dp).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Album artwork",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                Icons.Filled.Album,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size((size * 0.5f).dp)
            )
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, text: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NowPlayingDialog(state: UiState, actions: UiActions) {
    val np = state.nowPlaying
    Dialog(onDismissRequest = { actions.setNowPlayingExpanded(false) }) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.width(560.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArtworkBox(path = np.artworkPath, size = 220)
                Spacer(Modifier.height(14.dp))
                Text(
                    np.title.ifBlank { np.stationName.ifBlank { "Nothing playing" } },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (np.artist.isNotBlank()) {
                    Text(np.artist, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (np.album.isNotBlank()) {
                    Text("Album: ${np.album}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    buildString {
                        append(if (np.stationName.isNotBlank()) np.stationName else "No station selected")
                        append(" · ${np.playbackState}")
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetaBadge("Source", np.source.ifBlank { "none" })
                    MetaBadge("Freshness", np.freshness.ifBlank { "unknown" })
                    MetaBadge("Rule", np.rule.ifBlank { "none" })
                }
                if (np.artworkNote.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(np.artworkNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (np.streamTitle.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Stream title: ${np.streamTitle}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (np.metadataNote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(np.metadataNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(12.dp))
                if (np.minimumSeconds > 0) {
                    val fraction = (np.listenedSeconds.toFloat() / np.minimumSeconds.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Listened ${np.listenedSeconds}s of the ${np.minimumSeconds}s scrobble minimum",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (np.reconnectAttempt > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Reconnect attempt ${np.reconnectAttempt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val key = np.stationKey
                            if (key != null) {
                                actions.setNowPlayingExpanded(false)
                                actions.openMetadataEditor(key)
                            }
                        },
                        enabled = np.stationKey != null
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Metadata source")
                    }
                    OutlinedButton(onClick = { actions.refreshMetadata() }, enabled = np.stationKey != null) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Refresh metadata")
                    }
                    OutlinedButton(onClick = { actions.reconnect() }, enabled = np.stationKey != null) {
                        Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reconnect")
                    }
                    OutlinedButton(onClick = { actions.setMiniPlayerOpen(true) }, enabled = np.stationKey != null) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mini player")
                    }
                    OutlinedButton(onClick = { actions.stopPlayback() }, enabled = np.stationKey != null) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop")
                    }
                    TextButton(onClick = { actions.setNowPlayingExpanded(false) }) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun MetaBadge(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CustomMetadataDialog(metadata: CustomMetadataUi, actions: UiActions) {
    var mode by remember(metadata.stationKey) { mutableStateOf(metadata.mode) }
    var format by remember(metadata.stationKey) { mutableStateOf(metadata.format) }
    var url by remember(metadata.stationKey) { mutableStateOf(metadata.url) }
    var artist by remember(metadata.stationKey) { mutableStateOf(metadata.artist) }
    var title by remember(metadata.stationKey) { mutableStateOf(metadata.title) }
    var album by remember(metadata.stationKey) { mutableStateOf(metadata.album) }
    var artwork by remember(metadata.stationKey) { mutableStateOf(metadata.artwork) }
    var timestamp by remember(metadata.stationKey) { mutableStateOf(metadata.timestamp) }
    var refresh by remember(metadata.stationKey) { mutableStateOf(metadata.refreshSeconds.toString()) }
    var maxAge by remember(metadata.stationKey) { mutableStateOf(metadata.maxAgeSeconds.toString()) }

    AlertDialog(
        onDismissRequest = { actions.closeMetadataEditor() },
        title = { Text("Metadata source - ${metadata.stationName.ifBlank { "station" }}") },
        text = {
            Column(
                modifier = Modifier.width(560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Automatic uses the stream's own ICY/ID3 metadata and, when matched exactly, a " +
                        "bundled ScrobbleRadio station connector. CUSTOM polls a JSON, XML or text endpoint " +
                        "(the same parser as RadioDroid). SRM_ONLY (Suzuki Recognition) is disabled in this " +
                        "desktop build and never substitutes stream or channel metadata.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Mode", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTOMATIC", "CUSTOM", "SRM_ONLY").forEach { option ->
                        FilterChip(
                            selected = mode == option,
                            onClick = { if (option != "SRM_ONLY") mode = option },
                            enabled = option != "SRM_ONLY",
                            label = { Text(if (option == "SRM_ONLY") "SRM_ONLY unavailable" else option) }
                        )
                    }
                }
                if (mode == "SRM_ONLY") {
                    Text(
                        "SRM_ONLY is disabled: no recognition is performed and no channel metadata is used. Choose AUTOMATIC or CUSTOM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (mode == "CUSTOM") {
                    Text("Format", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("JSON", "XML", "TEXT").forEach { option ->
                            FilterChip(
                                selected = format == option,
                                onClick = { format = option },
                                label = { Text(option) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it.trim() },
                        label = { Text("Endpoint URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = artist,
                            onValueChange = { artist = it },
                            label = { Text("Artist path") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Title path") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = album,
                            onValueChange = { album = it },
                            label = { Text("Album path (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = artwork,
                            onValueChange = { artwork = it },
                            label = { Text("Artwork URL path") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = timestamp,
                        onValueChange = { timestamp = it },
                        label = { Text("Timestamp path (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        if (format == "TEXT") "For plain text, the artist and title paths are the left/right delimiter used to split one line (for example \" - \")."
                        else "Paths are dotted keys or slash-separated XML element names, as in RadioDroid.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = refresh,
                            onValueChange = { refresh = it.filter(Char::isDigit) },
                            label = { Text("Refresh seconds (15-360)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxAge,
                            onValueChange = { maxAge = it.filter(Char::isDigit) },
                            label = { Text("Max age seconds") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (metadata.note.isNotBlank()) {
                    Text(metadata.note, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    actions.saveCustomMetadata(
                        metadata.copy(
                            mode = mode.trim().ifBlank { "AUTOMATIC" }.uppercase(),
                            format = format.trim().ifBlank { "JSON" }.uppercase(),
                            url = url.trim(),
                            artist = artist.trim(),
                            title = title.trim(),
                            album = album.trim(),
                            artwork = artwork.trim(),
                            timestamp = timestamp.trim(),
                            refreshSeconds = refresh.toIntOrNull() ?: 60,
                            maxAgeSeconds = maxAge.toIntOrNull() ?: 90
                        )
                    )
                },
                enabled = mode != "SRM_ONLY" && (mode != "CUSTOM" || url.isNotBlank())
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (metadata.configured) {
                    TextButton(onClick = { actions.removeCustomMetadata(metadata.stationKey) }) {
                        Text("Remove")
                    }
                }
                TextButton(onClick = { actions.closeMetadataEditor() }) { Text("Cancel") }
            }
        }
    )
}
