package net.programmierecke.radiodroid2.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The Archives: the historical broadcasts of WFMU, the Internet Archive and
 * KEXP, with the broadcasts the app remembers and the search over the
 * audio of the archive.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArchivesScreen(state: UiState, actions: UiActions) {
    val browseListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val homeListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // The filter belongs to the browse that is open: it goes with the
    // section, and a new section starts with an empty one.
    var browseFilter by rememberSaveable(state.archiveBrowseTitle) { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        val playing = state.archivePlaying
        if (playing != null) {
            ArchivePlayerCard(state, actions, playing)
            Spacer(Modifier.height(10.dp))
        }
        if (state.archiveLoading) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("Reading the archive…", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
        }
        state.archiveError?.let { error ->
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
        }

        val browsing = state.archiveBrowseTitle.isNotBlank()
        if (browsing) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.archiveCanGoBack) {
                    OutlinedButton(onClick = { actions.goArchiveBack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Back")
                    }
                    Spacer(Modifier.width(8.dp))
                }
                OutlinedButton(onClick = { actions.closeArchiveBrowse() }) {
                    Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("All archives")
                }
                Spacer(Modifier.width(10.dp))
                Text(state.archiveBrowseTitle, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            // The filter of the section: the shows of a station by name,
            // the episodes of a show by date, everything by what a row holds.
            OutlinedTextField(
                value = browseFilter,
                onValueChange = { browseFilter = it },
                label = { Text("Filter this list by name or date…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (state.archiveBrowseUsesInternetArchive) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !state.archiveOldestFirst,
                        onClick = { actions.setArchiveOldestFirst(false) },
                        label = { Text("Newest first") }
                    )
                    FilterChip(
                        selected = state.archiveOldestFirst,
                        onClick = { actions.setArchiveOldestFirst(true) },
                        label = { Text("Oldest first") }
                    )
                    if (state.archiveYears.isNotEmpty()) {
                        FilterChip(
                            selected = state.archiveSelectedYear == null,
                            onClick = { actions.selectArchiveYear(null) },
                            label = { Text("All years") }
                        )
                        state.archiveYears.forEach { year ->
                            FilterChip(
                                selected = state.archiveSelectedYear == year,
                                onClick = { actions.selectArchiveYear(year) },
                                label = { Text(year.toString()) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val baseEpisodes = state.archiveEpisodes
            val visibleEpisodes = if (browseFilter.isBlank()) baseEpisodes
            else baseEpisodes.filter { archiveEpisodeMatches(it, browseFilter) }
            LazyColumn(modifier = Modifier.fillMaxSize(), state = browseListState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(visibleEpisodes, key = { it.savedId }) { episode ->
                    ArchiveEpisodeRow(
                        episode,
                        playback = archiveRowPlayback(
                            episode.savedId,
                            state.archivePlaying?.savedId,
                            state.nowPlaying
                        ),
                        onOpen = { actions.playArchiveEpisode(episode.savedId) },
                        onTogglePlayback = { actions.togglePlayPause() },
                        onToggleFavorite = { actions.toggleArchiveFavorite(episode.savedId) }
                    )
                }
                if (baseEpisodes.isNotEmpty() && state.archiveCanLoadMore) {
                    item {
                        TextButton(
                            onClick = { actions.browseArchivesMore() },
                            enabled = !state.archiveLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Load more") }
                    }
                }
                if (visibleEpisodes.isEmpty() && !state.archiveLoading) {
                    item {
                        Text("Nothing here matches.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            val stationEntries = state.archiveEntries.filter { it.section == ArchiveEntrySection.STATION }
            val collectionEntries = state.archiveEntries.filter { it.section == ArchiveEntrySection.COLLECTION }
            val genreEntries = state.archiveEntries.filter { it.section == ArchiveEntrySection.GENRE }
            LazyColumn(modifier = Modifier.fillMaxSize(), state = homeListState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search historical broadcasts…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { actions.searchArchives(searchQuery) },
                            enabled = searchQuery.isNotBlank()) {
                            Icon(Icons.Filled.Search, contentDescription = "Search archives", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Search")
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { actions.playRandomArchive() }) {
                            Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Random broadcast")
                        }
                    }
                }
                val saved = state.archiveSaved
                val favorites = saved.filter { it.favorite }
                val continuing = saved.filter(::archiveIsInProgress).filter { !it.favorite }.take(8)
                if (favorites.isNotEmpty()) {
                    item {
                        Text("Favorite broadcasts", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold)
                    }
                    items(favorites, key = { "favorite:" + it.savedId }) { episode ->
                        ArchiveEpisodeRow(
                            episode,
                            resumeLabel = episode.lastPositionMs,
                            playback = archiveRowPlayback(
                                episode.savedId,
                                state.archivePlaying?.savedId,
                                state.nowPlaying
                            ),
                            onOpen = { actions.playArchiveEpisode(episode.savedId) },
                            onTogglePlayback = { actions.togglePlayPause() },
                            onToggleFavorite = { actions.toggleArchiveFavorite(episode.savedId) }
                        )
                    }
                }
                if (continuing.isNotEmpty()) {
                    item {
                        Text("Continue listening", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold)
                    }
                    items(continuing, key = { "saved:" + it.savedId }) { episode ->
                        ArchiveEpisodeRow(
                            episode,
                            resumeLabel = episode.lastPositionMs,
                            playback = archiveRowPlayback(
                                episode.savedId,
                                state.archivePlaying?.savedId,
                                state.nowPlaying
                            ),
                            onOpen = { actions.playArchiveEpisode(episode.savedId) },
                            onTogglePlayback = { actions.togglePlayPause() },
                            onToggleFavorite = { actions.toggleArchiveFavorite(episode.savedId) }
                        )
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text("Station archives", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold)
                }
                items(stationEntries, key = { "station:" + it.id }) { entry ->
                    ArchiveEntryRow(entry) { actions.openArchiveEntry(entry.id) }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text("Internet Archive collections", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold)
                }
                items(collectionEntries, key = { "collection:" + it.id }) { entry ->
                    ArchiveEntryRow(entry) { actions.openArchiveEntry(entry.id) }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text("Browse the Internet Archive by genre", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genreEntries.forEach { entry ->
                            FilterChip(
                                selected = false,
                                onClick = { actions.openArchiveEntry(entry.id) },
                                label = { Text(entry.name) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The broadcast of the archives that plays now, with its songs. */
@Composable
private fun ArchivePlayerCard(state: UiState, actions: UiActions, playing: ArchiveEpisodeUi) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (playing.podcast) "Podcast episode" else "Archived broadcast",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { actions.togglePlayPause() },
                    enabled = !playbackIsTransitioning(state.nowPlaying)
                ) {
                    Icon(
                        if (state.nowPlaying.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.nowPlaying.isPlaying) "Pause broadcast" else "Play broadcast",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(playing.showTitle, style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(playing.station, playing.dj).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { actions.toggleArchiveFavorite(playing.savedId) }) {
                    Icon(
                        if (playing.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (playing.favorite) "Remove archive favorite" else "Favorite this broadcast",
                        tint = if (playing.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { actions.stopPlayback() }) { Text("Stop") }
            }
            val hasDuration = state.archiveDurationMs > 0L
            val fraction = finitePlaybackProgress(state.archivePositionMs, state.archiveDurationMs) ?: 0f
            var draggedFraction by remember(playing.savedId) { mutableStateOf<Float?>(null) }
            Slider(
                value = draggedFraction ?: fraction,
                enabled = hasDuration,
                onValueChange = { draggedFraction = it },
                onValueChangeFinished = {
                    val chosen = draggedFraction
                    if (chosen != null && hasDuration) {
                        actions.seekArchive((chosen * state.archiveDurationMs.toFloat()).toLong())
                    }
                    draggedFraction = null
                },
                modifier = Modifier.fillMaxWidth()
            )
            val displayedPositionMs = draggedFraction?.let { dragged ->
                (dragged * state.archiveDurationMs.toFloat()).toLong()
            } ?: state.archivePositionMs
            val durationText = if (hasDuration) formatArchiveTime(state.archiveDurationMs) else "--:--"
            Text(
                "${formatArchiveTime(displayedPositionMs)} / $durationText" +
                    (if (playing.streamOnly) " · streaming only" else ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (playing.description.isNotBlank()) {
                Text(playing.description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
            val tracks = state.archiveTracks
            if (tracks.isNotEmpty()) {
                var playlistExpanded by remember(playing.savedId) { mutableStateOf(false) }
                val currentTrackIndex = state.archiveCurrentTrackIndex
                    ?: currentArchiveTrackIndex(tracks, state.archivePositionMs)
                val windowStart = archiveTrackWindowStart(tracks.size, currentTrackIndex)
                val visibleTracks = if (playlistExpanded) {
                    tracks.mapIndexed { index, track -> index to track }
                } else {
                    val end = minOf(tracks.size, windowStart + 5)
                    (windowStart until end).map { index -> index to tracks[index] }
                }
                val playlistListState = rememberLazyListState()
                LaunchedEffect(playing.savedId, currentTrackIndex, playlistExpanded) {
                    if (playlistExpanded && currentTrackIndex != null) {
                        playlistListState.animateScrollToItem((currentTrackIndex - 1).coerceAtLeast(0))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Playlist", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (tracks.size > 5) {
                        TextButton(onClick = { playlistExpanded = !playlistExpanded }) {
                            Text(if (playlistExpanded) "Show less" else "All ${tracks.size}")
                        }
                    }
                }
                currentTrackIndex?.let { index ->
                    val currentTrack = tracks[index]
                    Text(
                        "Current track: " +
                            listOf(currentTrack.title, currentTrack.artist)
                                .filter { it.isNotBlank() }.joinToString(" — "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LazyColumn(
                    state = playlistListState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp)
                ) {
                    items(visibleTracks, key = { it.first }) { indexedTrack ->
                        val index = indexedTrack.first
                        val track = indexedTrack.second
                        val isCurrent = index == currentTrackIndex
                        val selectable = track.offsetSeconds != null || track.audioUrl.isNotBlank()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.secondaryContainer
                                    else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = selectable) { actions.seekArchiveTrack(index) }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            when {
                                track.offsetSeconds != null -> {
                                    Text(formatArchiveTime(track.offsetSeconds * 1000L),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(52.dp))
                                }
                                track.audioUrl.isNotBlank() -> {
                                    val label = if (track.durationSeconds > 0L) {
                                        formatArchiveTime(track.durationSeconds * 1000L)
                                    } else {
                                        "#${index + 1}"
                                    }
                                    Text(label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(52.dp))
                                }
                                else -> {
                                    Spacer(Modifier.width(52.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title.ifBlank { track.artist },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                if (track.artist.isNotBlank() && track.title.isNotBlank()) {
                                    Text(track.artist, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (isCurrent) {
                                Text("Now", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else if (playing.podcast) {
                Text("This podcast episode does not publish a separate playlist.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (playing.source == "wfmu" || playing.source == "kexp") {
                Text("No playlist is published for this broadcast.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** One broadcast of the archives, as a row. */
@Composable
private fun ArchiveEpisodeRow(
    episode: ArchiveEpisodeUi,
    resumeLabel: Long? = null,
    playback: ArchiveRowPlayback = ArchiveRowPlayback.INACTIVE,
    onOpen: () -> Unit,
    onTogglePlayback: () -> Unit = {},
    onToggleFavorite: () -> Unit
) {
    val opensEpisodes = episode.savedId.startsWith("wfmu-show:")
    val primaryAction: (() -> Unit)? = when {
        episode.liveInProgress && !opensEpisodes -> null
        playback == ArchiveRowPlayback.PLAYING || playback == ArchiveRowPlayback.PAUSED -> onTogglePlayback
        playback == ArchiveRowPlayback.OPENING -> null
        else -> onOpen
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (playback == ArchiveRowPlayback.PLAYING || playback == ArchiveRowPlayback.PAUSED)
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(enabled = primaryAction != null) {
            primaryAction?.invoke()
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            if (opensEpisodes) {
                Icon(
                    Icons.Filled.Inbox,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (episode.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (episode.favorite) "Remove archive favorite" else "Favorite this broadcast",
                        modifier = Modifier.size(24.dp),
                        tint = if (episode.favorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(episode.showTitle, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val detail = buildList {
                    if (episode.liveInProgress) add("On air now")
                    if (episode.podcast) add("Podcast")
                    add(episode.station)
                    if (episode.dj.isNotBlank()) add(episode.dj)
                    if (episode.broadcastDateMs > 0L) {
                        add(formatArchiveDate(
                            episode.broadcastDateMs,
                            includeTime = episode.source == "kexp",
                            useUtc = episode.source == "internet-archive"
                        ))
                    }
                    if (episode.durationSeconds > 0L) {
                        add(formatArchiveTime(episode.durationSeconds * 1000L))
                    }
                    if (resumeLabel != null && resumeLabel > 0L) {
                        add("paused at ${formatArchiveTime(resumeLabel)}")
                    }
                }.joinToString(" · ")
                Text(detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            if (episode.liveInProgress && !opensEpisodes) {
                Text("Recording", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold)
            } else {
                FilledTonalButton(
                    onClick = { primaryAction?.invoke() },
                    enabled = primaryAction != null
                ) {
                    Icon(
                        when {
                            playback == ArchiveRowPlayback.PLAYING -> Icons.Filled.Pause
                            opensEpisodes -> Icons.Filled.ChevronRight
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            opensEpisodes -> "Episodes"
                            playback == ArchiveRowPlayback.PLAYING -> "Pause"
                            playback == ArchiveRowPlayback.PAUSED -> "Resume"
                            playback == ArchiveRowPlayback.OPENING -> "Opening"
                            playback == ArchiveRowPlayback.ENDED && (resumeLabel == null || resumeLabel <= 0L) -> "Replay"
                            resumeLabel != null && resumeLabel > 0L -> "Resume"
                            else -> "Play"
                        }
                    )
                }
            }
        }
    }
}

/** One entry of the directory: a station, a collection or a genre. */
@Composable
private fun ArchiveEntryRow(entry: ArchiveEntryUi, onOpen: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The moment as the user reads it: minutes and seconds, hours when needed. */
internal fun formatArchiveTime(millis: Long): String {
    val total = (millis.coerceAtLeast(0L)) / 1000L
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%d:%02d", minutes, seconds)
}

/** The date of a broadcast, with the start time only when the source publishes one. */
internal fun formatArchiveDate(millis: Long, includeTime: Boolean = false, useUtc: Boolean = false): String {
    val date = Date(millis)
    val dayFormat = SimpleDateFormat("d MMM yyyy", Locale.US)
    val timeFormat = SimpleDateFormat("h:mm a", Locale.US)
    if (useUtc) {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        dayFormat.timeZone = utc
        timeFormat.timeZone = utc
    }
    val day = dayFormat.format(date)
    if (!includeTime) return day
    return day + " · " + timeFormat.format(date)
}

/** True when the filter of the section finds the broadcast in the row. */
internal fun archiveEpisodeMatches(episode: ArchiveEpisodeUi, filter: String): Boolean {
    val needle = filter.trim().lowercase(Locale.US)
    if (needle.isEmpty()) return true
    val text = buildString {
        appendLine(episode.showTitle)
        appendLine(episode.dj)
        append(episode.station)
        if (episode.broadcastDateMs > 0L) {
            val date = Date(episode.broadcastDateMs)
            appendLine()
            append(SimpleDateFormat("d MMM yyyy", Locale.US).format(date))
            appendLine()
            append(SimpleDateFormat("yyyy", Locale.US).format(date))
        }
    }.lowercase(Locale.US)
    return text.contains(needle)
}
