package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import net.programmierecke.radiodroid2.desktop.core.FolderManager

// Slop Edition palette, aligned with radiodroid-modern values/colors.xml and
// Material 3 Expressive surface roles.
private val LightScheme = lightColorScheme(
    primary = Color(0xFF125688),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E4FF),
    onPrimaryContainer = Color(0xFF001D34),
    secondary = Color(0xFF1D6293),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3E4FF),
    onSecondaryContainer = Color(0xFF001D34),
    background = Color(0xFFF8F7FC),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFECEAF4),
    onSurfaceVariant = Color(0xFF5F606B),
    outline = Color(0xFF7A7C86),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF5AAAE0),
    onPrimary = Color(0xFF232325),
    primaryContainer = Color(0xFF2D3039),
    onPrimaryContainer = Color(0xFFD7E8F8),
    secondary = Color(0xFF9AC8E8),
    onSecondary = Color(0xFF12212E),
    secondaryContainer = Color(0xFF2B2D36),
    onSecondaryContainer = Color(0xFFD7E8F8),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE4E2E6),
    surface = Color(0xFF1A1C22),
    onSurface = Color(0xFFE4E2E6),
    surfaceVariant = Color(0xFF2B2D36),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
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
            BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(padding)) {
                val compactNavigation = useCompactNavigation(maxWidth.value)
                Row(modifier = Modifier.fillMaxSize()) {
                    AppNavigationRail(state, actions, compactNavigation)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (state.tab) {
                            AppTab.STATIONS -> StationsScreen(state, actions)
                            AppTab.FAVORITES -> FavoritesScreen(state, actions)
                            AppTab.HISTORY -> HistoryScreen(state, actions)
                            AppTab.ALARM -> AlarmScreen(state, actions)
                            AppTab.SETTINGS -> SettingsScreen(state, actions)
                            AppTab.FOLDERS -> FoldersScreen(state, actions)
                            AppTab.RECORDINGS -> RecordingsScreen(state, actions)
                            AppTab.SCHEDULED -> ScheduledScreen(state, actions)
                            AppTab.IMPORT -> ImportScreen(state, actions)
                            AppTab.IMPORTED -> ImportedStationsScreen(state, actions)
                            AppTab.ADD_STATION -> AddStationScreen(state, actions)
                            AppTab.SEARCH -> SearchScreen(state, actions)
                            AppTab.ARCHIVES -> ArchivesScreen(state, actions)
                            AppTab.STATISTICS -> StatisticsScreen(state, actions)
                            AppTab.DIAGNOSTICS -> DiagnosticsScreen(state, actions)
                        }
                    }
                }
            }
        }
        if (state.nowPlayingExpanded) {
            NowPlayingDialog(state, actions)
        }
        if (state.customMetadata.open) {
            CustomMetadataDialog(state, actions)
        }
        if (state.lyrics.open) {
            LyricsDialog(state.lyrics, actions)
        }
    }
}

@Composable
private fun AppTopBar(state: UiState, actions: UiActions) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val appLogo = rememberAppLogo()
                if (appLogo != null) {
                    Image(
                        bitmap = appLogo,
                        contentDescription = "RadioDroid",
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Box(
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Radio, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    state.tab.label,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

private data class NavEntry(val tab: AppTab, val icon: ImageVector, val primary: Boolean)

@Composable
private fun AppNavigationRail(state: UiState, actions: UiActions, compact: Boolean) {
    // The order and the grouping mirror Android's navigation drawer
    // (menu_drawer.xml): Favorites first, Settings last in its own group.
    // "Near me" is genuinely Android-only (it needs the device location) and
    // is the one drawer item the desktop rail cannot offer; the desktop's
    // Recordings entry sits beside the recording items.
    val entries = listOf(
        NavEntry(AppTab.FAVORITES, Icons.Filled.Favorite, true),
        NavEntry(AppTab.STATIONS, Icons.Filled.List, true),
        NavEntry(AppTab.HISTORY, Icons.Filled.History, true),
        NavEntry(AppTab.ALARM, Icons.Filled.AccessAlarm, true),
        NavEntry(AppTab.SCHEDULED, Icons.Filled.LibraryMusic, false),
        NavEntry(AppTab.ADD_STATION, Icons.Filled.Add, false),
        NavEntry(AppTab.IMPORT, Icons.Filled.FileDownload, false),
        NavEntry(AppTab.IMPORTED, Icons.Filled.Storefront, false),
        NavEntry(AppTab.RECORDINGS, Icons.Filled.Mic, false),
        NavEntry(AppTab.FOLDERS, Icons.Filled.Folder, false),
        NavEntry(AppTab.SEARCH, Icons.Filled.Search, false),
        NavEntry(AppTab.ARCHIVES, Icons.Filled.Archive, false)
    )
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxHeight().width(if (compact) 72.dp else 244.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 8.dp)
        ) {
            entries.forEachIndexed { index, entry ->
                NavigationRailButton(
                    icon = entry.icon,
                    label = entry.tab.label,
                    selected = state.tab == entry.tab,
                    primary = entry.primary,
                    compact = compact,
                    onClick = { actions.selectTab(entry.tab) }
                )
                if (index == entries.size - 1) {
                    // Settings closes the drawer on Android; it closes the
                    // rail here.
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant)
                    NavigationRailButton(
                        icon = Icons.Filled.Tune,
                        label = AppTab.SETTINGS.label,
                        selected = state.tab == AppTab.SETTINGS,
                        primary = true,
                        compact = compact,
                        onClick = { actions.selectTab(AppTab.SETTINGS) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NavigationRailButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    primary: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = if (compact) 0.dp else 14.dp,
                vertical = 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (compact) Arrangement.Center else Arrangement.Start
        ) {
            Icon(
                icon,
                contentDescription = label,
                modifier = Modifier.size(if (primary) 21.dp else 19.dp),
                tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!compact) {
                Spacer(Modifier.width(12.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun countryFlag(code: String): String {
    if (code.length != 2) return ""
    val sb = StringBuilder()
    for (c in code.uppercase()) {
        if (c !in 'A'..'Z') return ""
        val cp = 0x1F1E6 + (c - 'A')
        val v = cp - 0x10000
        sb.append(((v shr 10) + 0xD800).toChar())
        sb.append(((v and 0x3FF) + 0xDC00).toChar())
    }
    return sb.toString()
}

private fun stationSecondLine(station: StationUi): String {
    val parts = ArrayList<String>()
    val place = listOf(station.state, station.country).filter { it.isNotBlank() }.joinToString(", ")
    if (place.isNotBlank()) parts.add(place)
    if (station.language.isNotBlank()) parts.add(station.language.split(",", ";").take(2).joinToString(",") { it.trim() })
    val flag = countryFlag(station.countryCode)
    return (if (flag.isNotBlank()) "$flag " else "") + parts.joinToString(", ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StationsScreen(state: UiState, actions: UiActions) {
    var codecFilter by rememberSaveable { mutableStateOf("ALL") }
    var minBitrate by rememberSaveable { mutableStateOf(0) }
    var sortMode by rememberSaveable { mutableStateOf("DEFAULT") }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val filteredStations = remember(state.stations, codecFilter, minBitrate, sortMode) {
        applyQualityFilterAndSort(state.stations, codecFilter, minBitrate, sortMode)
    }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { actions.search(it) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(50),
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
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                BrowseKind.FOR_YOU, BrowseKind.NETWORKS, BrowseKind.TOP_CLICK, BrowseKind.TOP_VOTE,
                BrowseKind.CHANGED_LATELY, BrowseKind.TRENDING, BrowseKind.LOCAL
            ).forEach { kind ->
                FilterChip(
                    selected = state.browseKind == kind,
                    onClick = { actions.browse(kind) },
                    label = { Text(kind.label, fontWeight = FontWeight.SemiBold) }
                )
            }
            if (!state.stationsMirror.isNullOrBlank()) {
                Text(
                    (if (state.stationsFromCache) "Cached · " else "Live · ") + state.stationsMirror,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
            IconButton(onClick = { actions.browse(state.browseKind) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload stations")
            }
        }
        if (state.stationsLoading) {
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        val error = state.stationsError
        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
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
        if (state.browseKind == BrowseKind.NETWORKS && state.networkCollections.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = state.selectedNetworkId == null,
                    onClick = { actions.selectNetwork(null) },
                    label = { Text("All Networks") }
                )
                state.networkCollections.forEach { col ->
                    FilterChip(
                        selected = state.selectedNetworkId == col.id,
                        onClick = { actions.selectNetwork(col.id) },
                        label = { Text("${col.name} (${col.count})") }
                    )
                }
            }
        }
        if (state.browseKind == BrowseKind.FOR_YOU && state.discoverySummary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    state.discoverySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.discoveryHiddenCount > 0) {
                    TextButton(onClick = { actions.resetDismissedDiscovery() }) {
                        Text("Reset hidden (${state.discoveryHiddenCount})")
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        QualityFilterSortBar(
            codecFilter = codecFilter,
            onCodecChange = { codecFilter = it },
            minBitrate = minBitrate,
            onMinBitrateChange = { minBitrate = it },
            sortMode = sortMode,
            onSortChange = { sortMode = it }
        )
        Spacer(Modifier.height(6.dp))
        if (filteredStations.isEmpty() && !state.stationsLoading) {
            EmptyState(
                icon = Icons.Filled.Radio,
                title = if (state.searchQuery.isNotBlank() || codecFilter != "ALL" || minBitrate > 0) "No stations match your filters" else "No stations loaded yet",
                text = "Search the live Radio Browser directory or adjust codec/bitrate filters above."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filteredStations, key = { it.key }) { station ->
                    StationCard(station, state, actions)
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(state: UiState, actions: UiActions) {
    var codecFilter by rememberSaveable { mutableStateOf("ALL") }
    var minBitrate by rememberSaveable { mutableStateOf(0) }
    var sortMode by rememberSaveable { mutableStateOf("DEFAULT") }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val filteredStations = remember(state.stations, codecFilter, minBitrate, sortMode) {
        applyQualityFilterAndSort(state.stations, codecFilter, minBitrate, sortMode)
    }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        var searchText by rememberSaveable { mutableStateOf(state.searchQuery) }
        LaunchedEffect(state.searchQuery) {
            if (searchText != state.searchQuery) searchText = state.searchQuery
        }
        OutlinedTextField(
            value = searchText,
            onValueChange = {
                searchText = it
                actions.search(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(50),
            placeholder = { Text("Search all live Radio Browser stations...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchText.isNotEmpty()) {
                    IconButton(onClick = {
                        searchText = ""
                        actions.search("")
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            keyboardActions = KeyboardActions(onSearch = { actions.search(searchText) })
        )
        Spacer(Modifier.height(8.dp))
        if (state.stationsLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (!state.stationsError.isNullOrBlank()) {
            Text(state.stationsError, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
        }
        Spacer(Modifier.height(6.dp))
        QualityFilterSortBar(
            codecFilter = codecFilter,
            onCodecChange = { codecFilter = it },
            minBitrate = minBitrate,
            onMinBitrateChange = { minBitrate = it },
            sortMode = sortMode,
            onSortChange = { sortMode = it }
        )
        Spacer(Modifier.height(6.dp))
        if (filteredStations.isEmpty() && !state.stationsLoading) {
            EmptyState(Icons.Filled.Search, "Search RadioDroid",
                "Type a station name, genre or country, or adjust codec and bitrate filters.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filteredStations, key = { "search-" + it.key }) { station ->
                    StationCard(station, state, actions)
                }
            }
        }
    }
}

@Composable
internal fun StationArtwork(station: StationUi, favorite: Boolean, size: Int = 56, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(size.dp)) {
        Box(
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = rememberImageFromFile(station.iconPath)
            val appLogo = rememberAppLogo()
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    contentScale = ContentScale.Fit
                )
            } else if (appLogo != null) {
                Image(
                    bitmap = appLogo,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    contentScale = ContentScale.Fit
                )
            } else {
                Icon(
                    Icons.Filled.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size((size * 0.5f).dp)
                )
            }
        }
        if (favorite) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = "Favorite",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        if (station.imported) {
            Box(
                modifier = Modifier.align(Alignment.BottomStart).size(18.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Storefront,
                    contentDescription = "Imported",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
internal fun StationCard(station: StationUi, state: UiState, actions: UiActions) {
    var expanded by remember(station.key) { mutableStateOf(false) }
    var compareOpen by remember(station.key) { mutableStateOf(false) }
    val isCurrent = state.nowPlaying.stationKey == station.key
    val isPlayingThis = isCurrent && state.nowPlaying.isPlaying
    val favorite = station.key in state.favoriteKeys
    val secondLine = stationSecondLine(station)
    val verifiedQ = state.verifiedQualities[station.key]
    val qualityBadge = verifiedQ?.concise?.ifBlank { null }
        ?: formatReportedConciseQuality(station.codec, station.bitrate, station.hls)
    val qualityDetails = verifiedQ?.detailed?.ifBlank { null } ?: ""
    val currentTransitioning = isCurrent && playbackIsTransitioning(state.nowPlaying)
    val playOrPause = {
        if (currentTransitioning) {
            // Re-selecting the same stream here would throw away the connection
            // that is already being built and start again from zero.
        } else if (isCurrent && (state.nowPlaying.isPlaying || state.nowPlaying.isPaused)) {
            actions.togglePlayPause()
        } else {
            actions.selectStation(station.key)
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = playOrPause),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StationArtwork(station, favorite)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        station.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (station.recommendationReason.isNotBlank()) {
                        Text(
                            station.recommendationReason,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (secondLine.isNotBlank()) {
                        Text(
                            secondLine,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (station.tags.isNotBlank()) {
                        Text(
                            station.tags.replace(",", ", "),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (qualityBadge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            qualityBadge,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                if (state.browseKind == BrowseKind.FOR_YOU && station.recommendationReason.isNotBlank()) {
                    IconButton(onClick = { actions.dismissDiscoveryStation(station.key) }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Not interested",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { actions.toggleFavorite(station.key) }) {
                    Icon(
                        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (favorite) "Remove favorite" else "Add favorite",
                        tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = playOrPause, enabled = !currentTransitioning) {
                    Icon(
                        if (isPlayingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlayingThis) "Pause" else if (isCurrent && state.nowPlaying.isPaused) "Resume" else "Play",
                        tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Hide details" else "Show station details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (expanded) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().padding(start = 66.dp, end = 8.dp, bottom = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (qualityDetails.isNotBlank()) {
                            Text("Stream details: $qualityDetails", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                        if (station.country.isNotBlank()) Text("Country: ${station.country}", style = MaterialTheme.typography.bodySmall)
                        if (station.language.isNotBlank()) Text("Language: ${station.language}", style = MaterialTheme.typography.bodySmall)
                        if (station.tags.isNotBlank()) Text("Tags: ${station.tags}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { actions.openMetadataEditor(station.key) }) {
                                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Song information")
                            }
                            OutlinedButton(onClick = { compareOpen = true }) {
                                Text("Compare streams")
                            }
                            OutlinedButton(onClick = { actions.toggleFavorite(station.key) }) {
                                Icon(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (favorite) "Remove favorite" else "Add favorite")
                            }
                        }
                    }
                }
            }
        }
    }
    if (compareOpen) {
        CompareStreamsDialog(station, state, actions, onDismiss = { compareOpen = false })
    }
}

private fun normalizeCodecUi(raw: String): String {
    val c = raw.trim().lowercase()
    if (c.isEmpty() || c == "unknown") return ""
    return when {
        c.contains("aac+") || c.contains("he-aac") || c.contains("aacp") -> "AAC+"
        c.contains("aac") || c.contains("mp4a") -> "AAC"
        c.contains("opus") -> "OPUS"
        c.contains("flac") -> "FLAC"
        c.contains("ogg") || c.contains("vorb") -> "OGG"
        c.contains("mp3") || c.contains("mpeg") -> "MP3"
        c.contains("wma") -> "WMA"
        else -> raw.trim().uppercase().take(10)
    }
}

private fun formatReportedConciseQuality(codec: String, bitrate: Int, hls: Boolean): String {
    val norm = normalizeCodecUi(codec)
    val parts = ArrayList<String>()
    if (norm.isNotEmpty()) parts.add(norm) else if (hls) parts.add("HLS")
    if (bitrate > 0) parts.add("$bitrate kbps")
    return parts.joinToString(" ")
}

private val STATION_GROUP_SUFFIX_REGEX = Regex(
    "(?i)(?:\\s*[\\[(]\\s*(?:\\d{2,4}\\s*k(?:bps)?|aac\\+?|mp3|ogg|opus|flac|hls|hq|lq|hd|sd|low|high|mobile|stream\\s*\\d*)\\s*[\\])]|\\s*[-–—]\\s*(?:\\d{2,4}\\s*k(?:bps)?|aac\\+?|mp3|ogg|opus|flac|hls|hq|lq|hd|high|low)\\s*$)+"
)

private fun normalizeGroupNameUi(name: String): String {
    return STATION_GROUP_SUFFIX_REGEX.replace(name.trim(), "").trim().replace(Regex("\\s+"), " ").lowercase()
}

private fun scoreForPreferredQuality(preferredKey: String, codec: String, bitrate: Int, verified: Boolean): Int {
    val norm = normalizeCodecUi(codec)
    val codecBonus = when (norm) {
        "FLAC" -> 25
        "AAC+", "OPUS" -> 20
        "AAC" -> 15
        "OGG" -> 12
        "MP3" -> 8
        else -> 0
    }
    val verifiedBonus = if (verified) 30 else 0
    return when (preferredKey.lowercase()) {
        "highest" -> verifiedBonus + codecBonus + bitrate * 2
        "data_saver" -> if (bitrate <= 0) verifiedBonus + codecBonus
            else if (bitrate <= 96) verifiedBonus + codecBonus + 200 - kotlin.math.abs(64 - bitrate)
            else verifiedBonus + codecBonus + maxOf(0, 120 - (bitrate - 96))
        "balanced" -> if (bitrate <= 0) verifiedBonus + codecBonus
            else if (bitrate <= 192) verifiedBonus + codecBonus + 200 - kotlin.math.abs(128 - bitrate)
            else verifiedBonus + codecBonus + maxOf(0, 180 - (bitrate - 192) / 2)
        else -> verifiedBonus + codecBonus + minOf(bitrate, 320)
    }
}

private fun applyQualityFilterAndSort(
    stations: List<StationUi>,
    codecFilter: String,
    minBitrate: Int,
    sortMode: String
): List<StationUi> {
    val filtered = stations.filter { s ->
        if (minBitrate > 0 && s.bitrate < minBitrate) return@filter false
        when (codecFilter) {
            "ALL" -> true
            "HLS" -> s.hls
            "AAC" -> {
                val n = normalizeCodecUi(s.codec)
                n == "AAC" || n == "AAC+"
            }
            "OGG" -> {
                val n = normalizeCodecUi(s.codec)
                n == "OGG" || n == "OPUS"
            }
            else -> normalizeCodecUi(s.codec) == codecFilter
        }
    }
    return when (sortMode) {
        "BITRATE_DESC" -> filtered.sortedWith(compareByDescending<StationUi> { it.bitrate }.thenBy { it.name.lowercase() })
        "BITRATE_ASC" -> filtered.sortedWith(compareBy<StationUi> { if (it.bitrate <= 0) Int.MAX_VALUE else it.bitrate }.thenBy { it.name.lowercase() })
        "CODEC" -> filtered.sortedWith(compareBy<StationUi> { normalizeCodecUi(it.codec).ifEmpty { "ZZZ" } }.thenByDescending { it.bitrate })
        "NAME" -> filtered.sortedBy { it.name.lowercase() }
        else -> filtered
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityFilterSortBar(
    codecFilter: String,
    onCodecChange: (String) -> Unit,
    minBitrate: Int,
    onMinBitrateChange: (Int) -> Unit,
    sortMode: String,
    onSortChange: (String) -> Unit
) {
    val codecLabels = linkedMapOf(
        "ALL" to "All", "AAC" to "AAC", "MP3" to "MP3",
        "OGG" to "OGG/Opus", "FLAC" to "FLAC", "HLS" to "HLS"
    )
    val bitrateLabels = linkedMapOf(
        0 to "Any", 64 to "64+", 128 to "128+", 192 to "192+", 256 to "256+"
    )
    val sortLabels = linkedMapOf(
        "DEFAULT" to "Default", "BITRATE_DESC" to "Bitrate ↓",
        "BITRATE_ASC" to "Bitrate ↑", "CODEC" to "Codec", "NAME" to "A–Z"
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Quality:", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        ChoiceFilterChip(
            label = "Codec: " + (codecLabels[codecFilter] ?: codecLabels.getValue("ALL")),
            selected = codecFilter != "ALL",
            options = codecLabels.map { it.key to it.value },
            onSelect = onCodecChange
        )
        ChoiceFilterChip(
            label = "Bitrate: " + (bitrateLabels[minBitrate] ?: bitrateLabels.getValue(0)),
            selected = minBitrate != 0,
            options = bitrateLabels.map { it.key to it.value },
            onSelect = onMinBitrateChange
        )
        ChoiceFilterChip(
            label = "Sort: " + (sortLabels[sortMode] ?: sortLabels.getValue("DEFAULT")),
            selected = sortMode != "DEFAULT",
            options = sortLabels.map { it.key to it.value },
            onSelect = onSortChange
        )
    }
}

@Composable
private fun <T> ChoiceFilterChip(
    label: String,
    selected: Boolean,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected,
            onClick = { open = true },
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            trailingIcon = {
                Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.second) },
                    onClick = {
                        open = false
                        onSelect(option.first)
                    }
                )
            }
        }
    }
}

@Composable
private fun CompareStreamsDialog(
    target: StationUi,
    state: UiState,
    actions: UiActions,
    onDismiss: () -> Unit
) {
    val groupKey = normalizeGroupNameUi(target.name)
    val pool = LinkedHashMap<String, StationUi>()
    pool[target.key] = target
    for (s in state.stations + state.favorites + state.importedStations) {
        val k = normalizeGroupNameUi(s.name)
        if (groupKey.isNotBlank() && (k == groupKey || k.contains(groupKey) || groupKey.contains(k))) {
            pool.putIfAbsent(s.key, s)
        }
    }
    val preferredKey = state.settings.preferredQuality
    val ranked = pool.values.sortedByDescending { s ->
        val vq = state.verifiedQualities[s.key]
        scoreForPreferredQuality(
            preferredKey,
            vq?.codec?.ifBlank { s.codec } ?: s.codec,
            vq?.bitrateKbps?.takeIf { it > 0 } ?: s.bitrate,
            vq != null
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compare streams: ${target.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.width(520.dp).heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Ranked using your preferred quality (${preferredKey.replace('_', ' ')}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (ranked.size <= 1) {
                    Text(
                        "No other matching streams are loaded for this station. Try searching for the station name to compare all available streams.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                ranked.forEachIndexed { index, s ->
                    val vq = state.verifiedQualities[s.key]
                    val detail = vq?.concise?.ifBlank { null }
                        ?: formatReportedConciseQuality(s.codec, s.bitrate, s.hls).ifBlank { "Quality unknown" }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (index == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    (if (index == 0 && ranked.size > 1) "\u2605 " else "") + s.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(detail, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(onClick = {
                                actions.selectStation(s.key)
                                onDismiss()
                            }) {
                                Text("Play")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun isInFolderBranch(folders: List<FolderUi>, assignmentId: String?, branchId: String?): Boolean {
    if (branchId.isNullOrBlank()) return assignmentId.isNullOrBlank()
    if (assignmentId.isNullOrBlank()) return false
    var current: String? = assignmentId
    val seen = HashSet<String>()
    while (current != null && seen.add(current)) {
        if (current == branchId) return true
        current = folders.firstOrNull { it.id == current }?.parentId
    }
    return false
}

@Composable
private fun FavoritesScreen(state: UiState, actions: UiActions) {
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    var newFolderOpen by remember { mutableStateOf(false) }
    var organizeOpen by remember { mutableStateOf(false) }
    var pickerStation by remember { mutableStateOf<StationUi?>(null) }
    var renaming by remember { mutableStateOf<FolderUi?>(null) }
    var deleting by remember { mutableStateOf<FolderUi?>(null) }
    val selectedFolder = state.folders.firstOrNull { it.id == state.selectedFolderId }
    val children = state.folders.filter { it.parentId == selectedFolder?.id }
    val existingFolderIds = state.folders.map { it.id }.toSet()
    val visible = if (selectedFolder == null) state.favorites.filter {
        FolderManager.showsAtRoot(existingFolderIds, state.folderAssignments[it.key])
    } else state.favorites.filter {
        isInFolderBranch(state.folders, state.folderAssignments[it.key], selectedFolder.id)
    }
    val dropTargets = remember(children) { mutableMapOf<String, Rect>() }
    var dragLocation by remember { mutableStateOf<Offset?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectedFolder != null) {
                IconButton(onClick = { actions.selectFolder(selectedFolder.parentId) }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back to parent")
                }
            }
            Column(Modifier.weight(1f)) {
                if (selectedFolder != null) {
                    Text(selectedFolder.name, style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(plural(visible.size, "station", "stations"), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.canUndoFavorite) {
                TextButton(onClick = { actions.restoreLastRemovedFavorite() }) { Text("Undo removal") }
            }
            if (selectedFolder != null) {
                TextButton(onClick = { renaming = selectedFolder }) { Text("Rename") }
                TextButton(onClick = { deleting = selectedFolder }) { Text("Delete") }
            } else {
                if (state.canUndoOrganization) {
                    TextButton(onClick = { actions.undoOrganization() }) { Text("Undo organization") }
                }
                FilledTonalButton(onClick = { organizeOpen = true }) { Text("Auto-organize") }
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { newFolderOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create folder")
            }
        }
        if (children.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                children.forEach { folder ->
                    val artwork = state.favorites.asSequence().filter {
                        isInFolderBranch(state.folders, state.folderAssignments[it.key], folder.id)
                    }.take(3).toList()
                    val target = dragLocation?.let { dropTargets[folder.id]?.contains(it) } == true
                    Surface(
                        onClick = { actions.selectFolder(folder.id) },
                        modifier = Modifier.width(186.dp).onGloballyPositioned {
                            dropTargets[folder.id] = it.boundsInRoot()
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (target) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (artwork.isEmpty()) {
                                    Icon(Icons.Filled.Folder, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                                } else {
                                    artwork.forEach { StationArtwork(it, favorite = false, size = 40) }
                                }
                            }
                            Text(folder.name, style = MaterialTheme.typography.titleSmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(plural(folder.stationCount, "station", "stations"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (visible.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.FavoriteBorder,
                title = if (selectedFolder == null) "No favorites yet" else "This folder is empty",
                text = if (selectedFolder == null) "Save a station with the heart in Stations."
                else "Use Move on a favorite station to choose this folder."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(visible, key = { "fav-" + it.key }) { station ->
                    var handleOrigin by remember { mutableStateOf(Offset.Zero) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (children.isNotEmpty()) {
                            Icon(
                                Icons.Filled.DragIndicator,
                                contentDescription = "Drag station to a folder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp).onGloballyPositioned {
                                    handleOrigin = it.boundsInRoot().topLeft
                                }.pointerInput(station.key, children) {
                                    detectDragGestures(
                                        onDragStart = { dragLocation = handleOrigin + it },
                                        onDragCancel = { dragLocation = null },
                                        onDragEnd = {
                                            val point = dragLocation
                                            dragLocation = null
                                            val target = dropTargets.entries.firstOrNull {
                                                point != null && it.value.contains(point)
                                            }
                                            if (target != null) actions.moveStationToFolder(station.key, target.key)
                                        }
                                    ) { change, _ ->
                                        dragLocation = handleOrigin + change.position
                                        change.consume()
                                    }
                                }.padding(9.dp)
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) { StationCard(station, state, actions) }
                        TextButton(onClick = { pickerStation = station }) { Text("Move") }
                    }
                }
            }
        }
    }
    if (newFolderOpen) NewFolderDialog(state, actions, { newFolderOpen = false }, selectedFolder?.id)
    if (organizeOpen) OrganizationDialog(actions) { organizeOpen = false }
    pickerStation?.let { FolderPickerDialog(it, state, actions) { pickerStation = null } }
    FolderEditDialogs(renaming, deleting, actions, { renaming = null }, { deleting = null })
}

@Composable
private fun OrganizationDialog(actions: UiActions, onDismiss: () -> Unit) {
    var axis by remember { mutableStateOf(AutoFolderAxis.GENRE) }
    val proposals = remember(axis) { actions.previewOrganization(axis) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auto-organize favorites") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Preview folder suggestions for favorites that are still unfiled.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutoFolderAxis.entries.forEach { option ->
                        FilterChip(selected = axis == option, onClick = { axis = option },
                            label = { Text(option.label) })
                    }
                }
                if (proposals.isEmpty()) {
                    Text("No unfiled favorites have this information.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(proposals, key = { it.name }) { proposal ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(proposal.name, Modifier.weight(1f))
                                Text(plural(proposal.stationKeys.size, "station", "stations"))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = proposals.isNotEmpty(), onClick = {
                actions.applyOrganization(proposals)
                onDismiss()
            }) { Text("Organize") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun NewFolderDialog(state: UiState, actions: UiActions, onDismiss: () -> Unit, initialParent: String? = null) {
    var name by remember { mutableStateOf("") }
    var parentId by remember(initialParent) { mutableStateOf(initialParent) }
    val focus = remember { FocusRequester() }
    val create = {
        actions.createFolder(name, parentId)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) create() })
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
                FolderDropdown(state.folders, parentId) { parentId = it }
            }
        },
        confirmButton = {
            Button(
                onClick = create,
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FolderDropdown(folders: List<FolderUi>, selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            val currentFolder = folders.firstOrNull { it.id == selected }
            Text("Parent: " + (currentFolder?.let { it.path.ifBlank { it.name } } ?: "Top level"))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Top level") }, onClick = { selected.let { onSelect(null) }; open = false })
            folders.forEach { folder ->
                DropdownMenuItem(
                    text = { Text(folder.path.ifBlank { folder.name }) },
                    onClick = { onSelect(folder.id); open = false }
                )
            }
        }
    }
}

@Composable
private fun FolderPickerDialog(station: StationUi, state: UiState, actions: UiActions, onDismiss: () -> Unit) {
    val current = state.folderAssignments[station.key]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Folder for ${station.name}") },
        text = {
            Column(modifier = Modifier.width(420.dp).verticalScroll(rememberScrollState())) {
                FolderPickRow("No folder (top level)", current.isNullOrBlank()) {
                    actions.moveStationToFolder(station.key, null); onDismiss()
                }
                state.folders.forEach { folder ->
                    FolderPickRow(folder.path.ifBlank { folder.name }, current == folder.id) {
                        actions.moveStationToFolder(station.key, folder.id); onDismiss()
                    }
                }
                if (state.folders.isEmpty()) {
                    Text("No folders yet. Create one with New folder on the Favorites screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun FolderPickRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (selected) Icons.Filled.Check else Icons.Filled.Folder, contentDescription = null,
                modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    }
}

@Composable
private fun FoldersScreen(state: UiState, actions: UiActions) {
    var createOpen by remember { mutableStateOf(false) }
    var organizeOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<FolderUi?>(null) }
    var deleting by remember { mutableStateOf<FolderUi?>(null) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(plural(state.folders.size, "folder", "folders"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (state.canUndoOrganization) {
                TextButton(onClick = { actions.undoOrganization() }) { Text("Undo organization") }
            }
            FilledTonalButton(onClick = { organizeOpen = true }) { Text("Auto-organize") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { createOpen = true }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("New folder")
            }
        }
        Spacer(Modifier.height(10.dp))
        if (state.folders.isEmpty()) {
            EmptyState(Icons.Filled.Folder, "No folders yet",
                "Folders group your favorite stations. They can be nested, and deleting a folder never deletes a station.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.folders, key = { it.id }) { folder ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Row(modifier = Modifier.fillMaxWidth().padding(start = (12 + folder.depth * 20).dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f).clickable { actions.selectFolder(folder.id) }) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${folder.path} · " + plural(folder.stationCount, "station", "stations"), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { actions.selectFolder(folder.id) }) { Text("Open") }
                            IconButton(onClick = { renaming = folder }) { Icon(Icons.Filled.Edit, contentDescription = "Rename folder") }
                            IconButton(onClick = { deleting = folder }) { Icon(Icons.Filled.Delete, contentDescription = "Delete folder") }
                        }
                    }
                }
            }
        }
    }
    if (createOpen) NewFolderDialog(state, actions, onDismiss = { createOpen = false })
    if (organizeOpen) OrganizationDialog(actions) { organizeOpen = false }
    FolderEditDialogs(renaming, deleting, actions, { renaming = null }, { deleting = null })
}

@Composable
private fun FolderEditDialogs(
    renaming: FolderUi?,
    deleting: FolderUi?,
    actions: UiActions,
    stopRenaming: () -> Unit,
    stopDeleting: () -> Unit
) {
    renaming?.let { folder ->
        var name by remember(folder.id) { mutableStateOf(folder.name) }
        AlertDialog(
            onDismissRequest = stopRenaming,
            title = { Text("Rename folder") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = { actions.renameFolder(folder.id, name); stopRenaming() }, enabled = name.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = stopRenaming) { Text("Cancel") } }
        )
    }
    deleting?.let { folder ->
        AlertDialog(
            onDismissRequest = stopDeleting,
            title = { Text("Delete ${folder.name}?") },
            text = { Text("Its stations and child folders move up one level.") },
            confirmButton = {
                Button(onClick = { actions.deleteFolder(folder.id); stopDeleting() }) { Text("Delete folder") }
            },
            dismissButton = { TextButton(onClick = stopDeleting) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HistoryScreen(state: UiState, actions: UiActions) {
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    var expandedKeys by remember { mutableStateOf(setOf<String>()) }
    val groups = remember(state.history) {
        val order = ArrayList<String>()
        val map = HashMap<String, MutableList<HistoryUi>>()
        for (item in state.history) {
            val key = item.stationKey.ifBlank { item.stationName }
            if (!map.containsKey(key)) {
                order.add(key)
                map[key] = ArrayList()
            }
            map[key]!!.add(item)
        }
        order.map { key ->
            val tracks = map[key]!!
            Pair(tracks.first(), tracks)
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${groups.size} stations · ${state.history.size} tracks",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (state.history.isNotEmpty()) {
                OutlinedButton(onClick = { actions.clearHistory() }, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear history")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (groups.isEmpty()) {
            EmptyState(Icons.Filled.History, "Nothing heard yet",
                "Stations and songs you hear are recorded here.")
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(groups, key = { it.first.stationKey + "|" + it.first.stationName }) { pair ->
                    val latest = pair.first
                    val tracks = pair.second
                    val key = latest.stationKey.ifBlank { latest.stationName }
                    val expanded = key in expandedKeys
                    val station = state.favorites.firstOrNull { it.key == latest.stationKey }
                        ?: state.importedStations.firstOrNull { it.key == latest.stationKey }
                        ?: state.stations.firstOrNull { it.key == latest.stationKey }
                    val playableKey = station?.key
                        ?: latest.stationKey.takeIf { looksLikeRadioBrowserUuid(it) }
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (station != null) {
                                    StationArtwork(station, station.key in state.favoriteKeys)
                                } else {
                                    val appLogo = rememberAppLogo()
                                    Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center) {
                                        if (appLogo != null) {
                                            Image(
                                                bitmap = appLogo,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize().padding(6.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Icon(Icons.Filled.Radio, contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f).clickable(enabled = playableKey != null) {
                                    playableKey?.let { actions.selectStation(it) }
                                }) {
                                    Text(latest.stationName.ifBlank { "Unknown station" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val trackLine = if (latest.artist.isNotBlank()) "${latest.artist} - ${latest.title}" else latest.title
                                    Text(trackLine, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatTimestamp(latest.startedAtMillis) + " · " + plural(tracks.size, "track", "tracks"),
                                        style = MaterialTheme.typography.labelMedium, fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (playableKey != null) {
                                    IconButton(onClick = { actions.selectStation(playableKey) }) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play station")
                                    }
                                }
                                IconButton(onClick = {
                                    expandedKeys = if (expanded) expandedKeys - key else expandedKeys + key
                                }) {
                                    Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (expanded) "Collapse history" else "Expand history")
                                }
                            }
                            if (expanded) {
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(start = 74.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)) {
                                        tracks.take(30).forEachIndexed { index, item ->
                                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                                Text(if (item.artist.isNotBlank()) "${item.title} - ${item.artist}" else item.title,
                                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(buildString {
                                                    if (item.album.isNotBlank()) append("${item.album} · ")
                                                    append(formatTimestamp(item.startedAtMillis))
                                                }, style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyState(icon: ImageVector, title: String, text: String) {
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
private fun NowPlayingBar(state: UiState, actions: UiActions) {
    val np = state.nowPlaying
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (np.archivePlayback) {
                finitePlaybackProgress(state.archivePositionMs, state.archiveDurationMs)?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
            np.error?.let { error ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Error, contentDescription = null, modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            if (state.recordingActive) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Color(0x22E53935))
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE53935)))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Recording ${state.recordingStationName} · ${formatDuration(state.recordingElapsedSeconds)} · ${formatBytes(state.recordingBytes)}",
                        style = MaterialTheme.typography.labelSmall, color = Color(0xFFD32F2F), modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { actions.stopRecording() }) { Text("Stop recording") }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compact = maxWidth < 820.dp
                val veryCompact = maxWidth < 700.dp
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).clickable(enabled = np.stationKey != null) {
                            actions.setNowPlayingExpanded(true)
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkBox(path = np.artworkPath, size = 56)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                np.title.ifBlank { if (np.stationName.isNotBlank()) np.stationName else "Nothing playing" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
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
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val playingColor = when {
                                    np.isPlaying -> Color(0xFF2E7D32)
                                    playbackIsTransitioning(np) -> MaterialTheme.colorScheme.secondary
                                    np.error != null -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(playingColor))
                                Spacer(Modifier.width(6.dp))
                                Text(np.playbackState, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (np.stationKey != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = when (np.playbackKind) {
                                            "podcast" -> MaterialTheme.colorScheme.tertiaryContainer
                                            "archive", "recording" -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        }
                                    ) {
                                        Text(
                                            mediaKindLabel(np, short = true),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                if (!compact && np.qualitySummary.isNotBlank() && !np.recordingPlayback) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            np.qualitySummary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!np.recordingPlayback && !np.archivePlayback && np.stationKey != null) {
                        IconButton(
                            onClick = { actions.rewindOrGoLive() },
                            enabled = np.behindLive || state.timeshiftBufferedMillis >= 17_000L
                        ) {
                            Icon(
                                if (np.behindLive) Icons.Filled.SkipNext else Icons.Filled.History,
                                contentDescription = if (np.behindLive) "Go to live" else "Rewind 15 seconds",
                                tint = if (np.behindLive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { actions.setMuted(!state.muted) }) {
                        Icon(if (state.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = if (state.muted) "Unmute" else "Mute")
                    }
                    VolumeSlider(
                        volume = state.volume,
                        onVolumeChange = { actions.setVolume(it) },
                        modifier = Modifier.width(if (compact) 104.dp else 180.dp)
                    )
                    if (!veryCompact) {
                        Text(
                            "${state.volume}%",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(34.dp)
                        )
                    }
                    if (np.stationKey != null) {
                        var transportMenuOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { transportMenuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More playback actions")
                            }
                            DropdownMenu(
                                expanded = transportMenuOpen,
                                onDismissRequest = { transportMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Now playing details") },
                                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                    onClick = {
                                        transportMenuOpen = false
                                        actions.setNowPlayingExpanded(true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open mini player") },
                                    leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null) },
                                    onClick = {
                                        transportMenuOpen = false
                                        actions.setMiniPlayerOpen(true)
                                    }
                                )
                                if (!np.recordingPlayback && !np.archivePlayback) {
                                    DropdownMenuItem(
                                        text = { Text("Reconnect") },
                                        leadingIcon = { Icon(Icons.Filled.Replay, contentDescription = null) },
                                        onClick = {
                                            transportMenuOpen = false
                                            actions.reconnect()
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Stop") },
                                    leadingIcon = { Icon(Icons.Filled.Stop, contentDescription = null) },
                                    onClick = {
                                        transportMenuOpen = false
                                        actions.stopPlayback()
                                    }
                                )
                            }
                        }
                    }
                    val transportEnabled = np.stationKey != null &&
                        (np.isPlaying || np.isPaused || np.playbackState == "Error" || np.playbackState == "Finished") &&
                        !playbackIsTransitioning(np)
                    Surface(
                        shape = CircleShape,
                        color = if (transportEnabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        IconButton(
                            onClick = { actions.togglePlayPause() },
                            enabled = transportEnabled,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (np.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (np.isPlaying) "Pause" else "Play",
                                tint = if (transportEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArtworkBox(path: String?, size: Int, modifier: Modifier = Modifier) {
    val bitmap = rememberImageFromFile(path)
    Box(
        modifier = modifier.size(size.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Album artwork",
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            val appLogo = rememberAppLogo()
            if (appLogo != null) {
                Image(
                    bitmap = appLogo,
                    contentDescription = "RadioDroid",
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    contentScale = ContentScale.Fit
                )
            } else {
                Icon(
                    Icons.Filled.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size((size * 0.5f).dp)
                )
            }
        }
    }
}

/** The media kind in the words a listener uses. */
private fun mediaKindLabel(np: NowPlayingUi, short: Boolean = false): String {
    return when (np.playbackKind) {
        "podcast" -> if (short) "Podcast" else "Podcast episode"
        "archive" -> if (short) "Archive" else "Archived broadcast"
        "recording" -> "Recording"
        else -> if (short) "Live" else "Live radio"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NowPlayingDialog(state: UiState, actions: UiActions) {
    val np = state.nowPlaying
    Dialog(onDismissRequest = { actions.setNowPlayingExpanded(false) }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.width(580.dp)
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
                Text(mediaKindLabel(np),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold)
                if (np.album.isNotBlank()) {
                    Text("Album: ${np.album}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (np.showName.isNotBlank()) {
                    Text("Show: ${np.showName}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (np.showHost.isNotBlank()) {
                    Text("Host: ${np.showHost}", style = MaterialTheme.typography.bodySmall,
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
                if (np.qualityDetailed.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            "Stream details: " + np.qualityDetailed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                if (np.metadataNote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(np.metadataNote, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!np.recordingPlayback && !np.archivePlayback) {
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
                            Text("Song information")
                        }
                        OutlinedButton(onClick = { actions.refreshMetadata() }, enabled = np.stationKey != null) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh song info")
                        }
                    }
                    if (np.artist.isNotBlank() && np.title.isNotBlank() && !np.recordingPlayback) {
                        OutlinedButton(onClick = { actions.openLyrics() }) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lyrics")
                        }
                    }
                    if (!np.recordingPlayback && !np.archivePlayback) {
                        OutlinedButton(onClick = { actions.reconnect() }, enabled = np.stationKey != null) {
                            Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reconnect")
                        }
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
private fun LyricsDialog(lyrics: LyricsUi, actions: UiActions) {
    Dialog(onDismissRequest = { actions.closeLyrics() }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.width(560.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Lyrics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                val header = if (lyrics.artist.isNotBlank()) "${lyrics.artist} - ${lyrics.track}"
                else lyrics.track
                Text(header, style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                when {
                    lyrics.loading -> {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("Looking up the lyrics...", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    lyrics.instrumental -> Text("This track is instrumental.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    lyrics.text.isNotBlank() -> Text(
                        lyrics.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    else -> Text(lyrics.note.ifBlank { "No lyrics were found for this track" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { actions.closeLyrics() }) { Text("Close") }
            }
        }
    }
}

@Composable
private fun CustomMetadataDialog(state: UiState, actions: UiActions) {
    val metadata = state.customMetadata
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
    var scrobbleEnabled by remember(metadata.stationKey) { mutableStateOf(metadata.scrobbleEnabled) }
    var trackFormat by remember(metadata.stationKey) { mutableStateOf(metadata.trackFormat) }
    var trackSeparator by remember(metadata.stationKey) { mutableStateOf(metadata.trackSeparator) }
    var stripText by remember(metadata.stationKey) { mutableStateOf(metadata.stripText) }
    var showMoreFormat by remember(metadata.stationKey) {
        mutableStateOf(metadata.trackSeparator.isNotEmpty() || metadata.stripText.isNotEmpty())
    }
    val srmAvailable = state.srmEngineAvailable

    AlertDialog(
        onDismissRequest = { actions.closeMetadataEditor() },
        title = { Text("Song information - ${metadata.stationName.ifBlank { "station" }}") },
        text = {
            Column(
                modifier = Modifier.width(560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    when (mode) {
                        "CUSTOM" -> "Read song titles from a web link in JSON, XML, or plain text."
                        "SRM_ONLY" -> "Identify songs from the audio RadioDroid plays."
                        else -> "Use the station’s own song information when it is available."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Track format", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(
                        "AUTO" to "Auto",
                        "ARTIST_THEN_TRACK" to "Artist - Track",
                        "TRACK_THEN_ARTIST" to "Track - Artist (swap)",
                        "TRACK_BY_ARTIST" to "Track by Artist",
                        "TITLE_ONLY" to "Track only"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = trackFormat == key,
                            onClick = { trackFormat = key },
                            label = { Text(label) }
                        )
                    }
                }
                if (trackFormat != "AUTO" || trackSeparator.isNotEmpty() || stripText.isNotBlank()) {
                    val sample = metadata.sampleRawTitle.ifBlank { "Rock Me-Sister Rosetta Tharpe" }
                    val previewLines = previewTrackFormat(trackFormat, trackSeparator, stripText, sample)
                    Text(
                        previewLines,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                TextButton(onClick = { showMoreFormat = !showMoreFormat }) {
                    Text(if (showMoreFormat) "▾ Separator & text to remove" else "▸ Separator & text to remove")
                }
                if (showMoreFormat) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = trackSeparator,
                            onValueChange = { trackSeparator = it },
                            label = { Text("Separator (e.g. - or :)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = stripText,
                            onValueChange = { stripText = it },
                            label = { Text("Remove text (comma-separated)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text("Mode", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTOMATIC", "CUSTOM", "SRM_ONLY").forEach { option ->
                        FilterChip(
                            selected = mode == option,
                            onClick = { mode = option },
                            enabled = option != "SRM_ONLY" || srmAvailable,
                            label = {
                                Text(
                                    when (option) {
                                        "AUTOMATIC" -> "Automatic"
                                        "CUSTOM" -> "Custom link"
                                        else -> if (srmAvailable) "Identify songs" else "Unavailable on this device"
                                    }
                                )
                            }
                        )
                    }
                }
                if (mode == "SRM_ONLY") {
                    Text(
                        if (srmAvailable) {
                            "Songs are identified only from the audio you hear. No microphone is used." +
                                if (!state.settings.srmEnabled) " Turn on Identify songs in Settings > Metadata." else ""
                        } else {
                            "Song identification is not available on this device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (srmAvailable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Scrobble this station", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "When off, Last.fm and ListenBrainz receive no now-playing or completed listen for this station.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = scrobbleEnabled, onCheckedChange = { scrobbleEnabled = it })
                }
                if (mode == "CUSTOM") {
                    Text("Format", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("JSON", "XML", "TEXT").forEach { option ->
                            FilterChip(selected = format == option, onClick = { format = option }, label = { Text(option) })
                        }
                    }
                    OutlinedTextField(value = url, onValueChange = { url = it.trim() },
                        label = { Text("Song information link (https://...)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = artist, onValueChange = { artist = it },
                            label = { Text("Artist field") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = title, onValueChange = { title = it },
                            label = { Text("Title field") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = album, onValueChange = { album = it },
                            label = { Text("Album field (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = artwork, onValueChange = { artwork = it },
                            label = { Text("Artwork field") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = timestamp, onValueChange = { timestamp = it },
                        label = { Text("Song time field (optional)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    Text(
                        if (format == "TEXT") "For plain text, enter the separator between artist and title (for example \" - \")."
                        else "For structured data, enter the fields that contain the song details.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = refresh, onValueChange = { refresh = it.filter(Char::isDigit) },
                            label = { Text("Refresh every (seconds)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = maxAge, onValueChange = { maxAge = it.filter(Char::isDigit) },
                            label = { Text("Use for up to (seconds)") }, singleLine = true, modifier = Modifier.weight(1f))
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
                            url = url.trim(), artist = artist.trim(), title = title.trim(),
                            album = album.trim(), artwork = artwork.trim(), timestamp = timestamp.trim(),
                            refreshSeconds = refresh.toIntOrNull() ?: 60,
                            maxAgeSeconds = maxAge.toIntOrNull() ?: 90,
                            scrobbleEnabled = scrobbleEnabled,
                            trackFormat = trackFormat,
                            trackSeparator = trackSeparator,
                            stripText = stripText
                        )
                    )
                },
                enabled = (mode != "SRM_ONLY" || srmAvailable) && (mode != "CUSTOM" || url.isNotBlank())
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (metadata.configured) {
                    TextButton(onClick = { actions.removeCustomMetadata(metadata.stationKey) }) { Text("Remove") }
                }
                TextButton(onClick = { actions.closeMetadataEditor() }) { Text("Cancel") }
            }
        }
    )
}

internal fun pad2(value: Int): String = if (value < 10) "0$value" else value.toString()

internal fun previewTrackFormat(format: String, sep: String, strip: String, sample: String): String {
    var work = sample.trim()
    if (strip.isNotBlank()) {
        for (raw in strip.split(",")) {
            val phrase = raw.trim()
            if (phrase.isEmpty()) continue
            var idx = work.lowercase().indexOf(phrase.lowercase())
            while (idx >= 0) {
                work = (work.substring(0, idx) + work.substring(idx + phrase.length)).trim()
                idx = work.lowercase().indexOf(phrase.lowercase())
            }
        }
    }
    if (format == "TITLE_ONLY") {
        return "Preview: Track: $work  |  Artist: -"
    }
    val splitSep = when {
        sep.isNotEmpty() -> sep
        format == "TRACK_BY_ARTIST" -> " by "
        else -> listOf(" - ", " – ", " — ", " | ", " / ", ": ", "-").firstOrNull {
            val i = work.indexOf(it)
            i > 0 && i + it.length < work.length
        } ?: ""
    }
    if (splitSep.isEmpty()) {
        return "Preview: Track: $work  |  Artist: -"
    }
    val idx = if (format == "TRACK_BY_ARTIST") work.lowercase().indexOf(splitSep.lowercase()) else work.indexOf(splitSep)
    if (idx <= 0 || idx + splitSep.length >= work.length) {
        return "Preview: Track: $work  |  Artist: -"
    }
    val left = work.substring(0, idx).trim().trim('"', '\u201c', '\u201d')
    val right = work.substring(idx + splitSep.length).trim().trim('"', '\u201c', '\u201d')
    return if (format == "TRACK_THEN_ARTIST" || format == "TRACK_BY_ARTIST") {
        "Preview: Track: $left  |  Artist: $right"
    } else {
        "Preview: Track: $right  |  Artist: $left"
    }
}

internal fun formatDuration(seconds: Int): String {
    val s = if (seconds < 0) 0 else seconds
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "$h:${pad2(m)}:${pad2(sec)}" else "${pad2(m)}:${pad2(sec)}"
}

private fun formatFixedOne(value: Long): String {
    val tenths = (value * 10L + 512L) / 1024L
    return "${tenths / 10}.${tenths % 10}"
}

internal fun plural(count: Int, singular: String, plural: String): String =
    "$count ${if (count == 1) singular else plural}"

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return "${formatFixedOne(bytes)} KB"
    return "${formatFixedOne(bytes / 1024)} MB"
}
