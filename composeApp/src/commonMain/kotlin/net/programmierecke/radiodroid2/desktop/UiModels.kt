package net.programmierecke.radiodroid2.desktop

/** Top-level sections of the desktop app, mirroring Android's navigation. */
enum class AppTab(val label: String) {
    STATIONS("Stations"),
    FAVORITES("Favorites"),
    HISTORY("History"),
    ALARM("Alarm"),
    SETTINGS("Settings"),
    FOLDERS("Folders"),
    RECORDINGS("Recordings"),
    SCHEDULED("Scheduled recordings"),
    IMPORT("Import"),
    IMPORTED("Imported Stations"),
    ADD_STATION("Add station"),
    SEARCH("Search"),
    /** The historical broadcasts of WFMU, the Internet Archive and KEXP. */
    ARCHIVES("Archives"),
    /** The Radio Browser directory statistics (Settings > Advanced on Android). */
    STATISTICS("Statistics"),
    /** The in-app log viewer (Settings > Advanced > "Show log" on Android). */
    DIAGNOSTICS("Log")
}

/** How the live Radio Browser catalogue is ordered or filtered. */
data class NetworkCollectionUi(
    val id: String,
    val name: String,
    val count: Int
)

enum class BrowseKind(val label: String) {
    FOR_YOU("For You"),
    NETWORKS("Networks"),
    TOP_CLICK("Top Click"),
    TOP_VOTE("Top Vote"),
    CHANGED_LATELY("Changed Lately"),
    TRENDING("Trending"),
    LOCAL("Local"),
    SEARCH("Search")
}

data class VerifiedQualityUi(
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val hlsAdaptive: Boolean = false,
    val concise: String = "",
    val detailed: String = ""
)

/** One station row in the UI. [key] is the stable stationuuid (or stream URL). */
data class StationUi(
    val key: String,
    val name: String,
    val subtitle: String,
    val tags: String = "",
    val country: String = "",
    val countryCode: String = "",
    val state: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val votes: Int = 0,
    val clickCount: Int = 0,
    val hls: Boolean = false,
    val favicon: String = "",
    val iconPath: String? = null,
    val imported: Boolean = false,
    val recommendationReason: String = ""
)

data class NowPlayingUi(
    val stationKey: String? = null,
    val stationName: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    /** The programme or show the current live broadcast belongs to, when published separately. */
    val showName: String = "",
    /** The host of the live programme, when the station publishes one separately. */
    val showHost: String = "",
    val source: String = "",
    val freshness: String = "",
    val rule: String = "",
    val playbackState: String = "Stopped",
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val error: String? = null,
    val listenedSeconds: Int = 0,
    val minimumSeconds: Int = 30,
    val artworkPath: String? = null,
    val artworkNote: String = "",
    val reconnectAttempt: Int = 0,
    val streamTitle: String = "",
    val metadataNote: String = "",
    val customActive: Boolean = false,
    val recordingPlayback: Boolean = false,
    /** True while listening to a rewind snapshot behind the live stream. */
    val behindLive: Boolean = false,
    /** True while playing a historical broadcast of the archives. */
    val archivePlayback: Boolean = false,
    /** What the listener is hearing: live radio, an archived broadcast, a podcast or a recording. */
    val playbackKind: String = "live",
    /** Concise stream quality label, e.g. "AAC 128 kbps". */
    val qualitySummary: String = "",
    /** Full stream quality label with provenance, e.g. "Verified · AAC 128 kbps · 44.1 kHz · Stereo". */
    val qualityDetailed: String = "",
    /** True when quality was measured from active decoded playback rather than Radio Browser. */
    val qualityVerified: Boolean = false
)

/**
 * The secondary line of every player representation. Programme/host details
 * must not disappear just because a compact representation only has room for
 * one supporting line.
 */
internal fun nowPlayingSecondaryText(np: NowPlayingUi, emptyText: String): String {
    val parts = ArrayList<String>()
    fun appendPart(part: String) {
        if (part.isNotBlank() && part !in parts) parts.add(part)
    }
    appendPart(np.artist)
    if (np.showName != np.title) appendPart(np.showName)
    if (np.showHost.isNotBlank() && !np.showName.contains(np.showHost, ignoreCase = true)) {
        appendPart(np.showHost)
    }
    if (np.stationName != np.title) appendPart(np.stationName)
    if (parts.isNotEmpty()) return parts.joinToString(" · ")
    return if (np.stationKey == null) emptyText else ""
}

private val radioBrowserUuidPattern = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
)

/** True only for a Radio Browser station UUID that can be resolved by the directory. */
internal fun looksLikeRadioBrowserUuid(key: String): Boolean = radioBrowserUuidPattern.matches(key)

/**
 * Whether the internal scrobble clock is worth publishing into the UI tree.
 * The clock is not itself a visible once-a-second widget; publishing every
 * tick would recompose every screen while music plays.
 */
internal fun shouldPublishListenedSeconds(current: Int, next: Int, minimum: Int): Boolean {
    if (current == next) return false
    if (next < current) return true
    if (next == 0 || next == minimum) return true
    return next % 5 == 0
}

/** Whether the window is narrow enough that the navigation must be icon-only. */
internal fun useCompactNavigation(widthDp: Float): Boolean = widthDp < 760f

/** True while a start/reconnect is in flight and a second toggle cannot meaningfully pause it. */
internal fun playbackIsTransitioning(np: NowPlayingUi): Boolean {
    return np.playbackState == "Connecting" || np.playbackState == "Buffering" || np.playbackState.startsWith("Reconnecting")
}

/** Determinate progress of a finite playback, or null when no length is known. */
internal fun finitePlaybackProgress(positionMs: Long, durationMs: Long): Float? {
    if (durationMs <= 0L) return null
    return (positionMs.coerceAtLeast(0L).toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
}

data class HistoryUi(
    val stationKey: String,
    val stationName: String,
    val artist: String,
    val title: String,
    val album: String,
    val source: String,
    val rule: String,
    val startedAtMillis: Long
)

data class ScrobbleUi(
    val timestampMillis: Long,
    val service: String,
    val action: String,
    val artist: String,
    val title: String,
    val status: String,
    val detail: String
)

data class SettingsUi(
    val darkTheme: Boolean = false,
    val lastFmEnabled: Boolean = false,
    val listenBrainzEnabled: Boolean = false,
    val useLastFmArtwork: Boolean = true,
    val saveDataArtwork: Boolean = false,
    val preferredQuality: String = "auto",
    val scrobbleRadioEnabled: Boolean = true,
    val srmEnabled: Boolean = false,
    val rewindEnabled: Boolean = true,
    val rewindInMiniPlayer: Boolean = false,
    val timeshiftMinutes: Int = 5,
    val prerecordSeconds: Int = 0,
    val recordNameFormat: String = "",
    val equalizerEnabled: Boolean = false,
    val equalizerLevels: String = "",
    val equalizerPreamp: Int = 0,
    val lyricsEnabled: Boolean = false,
    val minimumListeningSeconds: Int = 30,
    /** What the window close button does: ask, minimize or quit. */
    val closeAction: String = "ask"
)

data class AuthUi(
    val lastFmHasApiKey: Boolean = false,
    val lastFmUsername: String = "",
    val lastFmConnected: Boolean = false,
    val listenBrainzUsername: String = "",
    val listenBrainzConnected: Boolean = false,
    val vaultDescription: String = "",
    val lastFmNote: String = "",
    val listenBrainzNote: String = "",
    val busy: Boolean = false
)

/** The lyrics sheet of the current track. */
data class LyricsUi(
    val open: Boolean = false,
    val artist: String = "",
    val track: String = "",
    val loading: Boolean = false,
    val text: String = "",
    val instrumental: Boolean = false,
    val found: Boolean = false,
    val note: String = ""
)

/** One name/value row of the Radio Browser statistics. */
data class StatisticUi(val name: String, val value: String)

/** The Radio Browser directory statistics screen. */
data class StatisticsUi(
    val loading: Boolean = false,
    val error: String? = null,
    val mirror: String? = null,
    val rows: List<StatisticUi> = emptyList()
)

/** One line of the in-app log. */
data class DiagnosticsUi(
    val text: String,
    val severity: String,
    val timestampMillis: Long
)

/** The in-app log viewer. */
data class DiagnosticsState(
    val level: String = "normal",
    val lines: List<DiagnosticsUi> = emptyList(),
    val filter: String = ""
)

/** Values of the per-station metadata source editor. */
data class CustomMetadataUi(
    val open: Boolean = false,
    val stationKey: String = "",
    val stationName: String = "",
    val mode: String = "AUTOMATIC",
    val format: String = "JSON",
    val url: String = "",
    val artist: String = "artist",
    val title: String = "title",
    val album: String = "",
    val artwork: String = "",
    val timestamp: String = "",
    val refreshSeconds: Int = 60,
    val maxAgeSeconds: Int = 90,
    val scrobbleEnabled: Boolean = true,
    val trackFormat: String = "AUTO",
    val trackSeparator: String = "",
    val stripText: String = "",
    val sampleRawTitle: String = "",
    val configured: Boolean = false,
    val note: String = ""
)

data class FolderUi(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val path: String = "",
    val depth: Int = 0,
    val stationCount: Int = 0
)

data class TimelineUi(
    val offsetMillis: Long,
    val artist: String,
    val title: String,
    val text: String
)

data class RecordingUi(
    val id: String,
    val stationKey: String,
    val stationName: String,
    val title: String,
    val fileName: String,
    val container: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val sizeBytes: Long,
    val status: String,
    val detail: String,
    val exists: Boolean,
    val timeline: List<TimelineUi> = emptyList(),
    val playing: Boolean = false
)

data class ScheduleUi(
    val uid: Int = 0,
    val stationKey: String = "",
    val stationName: String = "",
    val streamUrl: String = "",
    val title: String = "",
    val kind: String = "DAILY",
    val hour: Int = 8,
    val minute: Int = 0,
    val durationMinutes: Int = 60,
    val daysOfWeek: Int = 127,
    val enabled: Boolean = true,
    val paddingBeforeSeconds: Int = 0,
    val paddingAfterSeconds: Int = 0,
    val lastResult: String = "NONE",
    val lastStartedAt: Long = 0L,
    val lastRecordingName: String = "",
    val inProgress: Boolean = false,
    val summary: String = "",
    val nextFireAtMillis: Long = 0L
)

data class AlarmUi(
    val id: Int = 0,
    val stationKey: String = "",
    val stationName: String = "",
    val streamUrl: String = "",
    val hour: Int = 7,
    val minute: Int = 0,
    val repeating: Boolean = true,
    val weekDays: Int = 127,
    val enabled: Boolean = true,
    val summary: String = "",
    val nextFireAtMillis: Long = 0L
)

/** One row of the Archives screen: a station, a collection or a genre. */
enum class ArchiveEntrySection {
    STATION,
    COLLECTION,
    GENRE
}

data class ArchiveEntryUi(
    val id: String,
    val name: String,
    val detail: String,
    val section: ArchiveEntrySection
)

/** One historical broadcast the archives offer. */
data class ArchiveEpisodeUi(
    val savedId: String,
    val source: String,
    val station: String,
    val showTitle: String,
    val dj: String,
    val description: String,
    val audioUrl: String,
    val artworkUrl: String,
    val durationSeconds: Long,
    val broadcastDateMs: Long,
    val offsetSeconds: Long,
    val webUrl: String,
    val streamOnly: Boolean,
    /** True for a podcast episode rather than a full broadcast recording. */
    val podcast: Boolean = false,
    /** True while the station is still recording this schedule slot. */
    val liveInProgress: Boolean = false,
    val favorite: Boolean = false,
    val lastPositionMs: Long = 0L
)

/** True when a saved archive is meaningfully part-way through, not merely touched or finished. */
internal fun archiveIsInProgress(episode: ArchiveEpisodeUi): Boolean {
    if (episode.audioUrl.isBlank() || episode.lastPositionMs < 15_000L) return false
    if (episode.durationSeconds <= 0L) return true
    val durationMs = episode.durationSeconds * 1000L
    return episode.lastPositionMs < durationMs - 15_000L
}

/** One song of the playlist of a historical broadcast. */
data class ArchiveTrackUi(
    val offsetSeconds: Long?,
    val artist: String,
    val title: String,
    val album: String,
    val audioUrl: String = "",
    val durationSeconds: Long = 0L
)

data class UiState(
    val tab: AppTab = AppTab.STATIONS,
    val browseKind: BrowseKind = BrowseKind.FOR_YOU,
    val searchQuery: String = "",
    val stations: List<StationUi> = emptyList(),
    val stationsLoading: Boolean = false,
    val stationsError: String? = null,
    val stationsMirror: String? = null,
    val stationsFromCache: Boolean = false,
    val discoverySummary: String = "",
    val discoveryHiddenCount: Int = 0,
    val networkCollections: List<NetworkCollectionUi> = emptyList(),
    val selectedNetworkId: String? = null,
    val favorites: List<StationUi> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
    val canUndoFavorite: Boolean = false,
    val folders: List<FolderUi> = emptyList(),
    val folderAssignments: Map<String, String> = emptyMap(),
    val selectedFolderId: String? = null,
    val canUndoOrganization: Boolean = false,
    val importedStations: List<StationUi> = emptyList(),
    val importNote: String = "",
    val recordingActive: Boolean = false,
    val recordingStationName: String = "",
    val recordingTitle: String = "",
    val recordingStartedAtMillis: Long = 0L,
    val recordingBytes: Long = 0L,
    val recordingElapsedSeconds: Int = 0,
    val recordingNote: String = "",
    val recordings: List<RecordingUi> = emptyList(),
    val schedules: List<ScheduleUi> = emptyList(),
    val alarms: List<AlarmUi> = emptyList(),
    val sleepTimerRemainingSeconds: Int = 0,
    val nowPlaying: NowPlayingUi = NowPlayingUi(),
    val volume: Int = 80,
    val muted: Boolean = false,
    val history: List<HistoryUi> = emptyList(),
    val scrobbles: List<ScrobbleUi> = emptyList(),
    val settings: SettingsUi = SettingsUi(),
    val auth: AuthUi = AuthUi(),
    val customMetadata: CustomMetadataUi = CustomMetadataUi(),
    val vlcAvailable: Boolean = false,
    val vlcBackend: String = "Initializing audio backend...",
    val vlcError: String? = null,
    val statusMessage: String? = null,
    val nowPlayingExpanded: Boolean = false,
    val backupNote: String = "",
    val miniPlayerOpen: Boolean = false,
    val platformNote: String = "",
    /** True when the bundled Suzuki Recognition fingerprint engine is usable. */
    val srmEngineAvailable: Boolean = false,
    /** How much audio the time shift buffer of the current station holds. */
    val timeshiftBufferedMillis: Long = 0L,
    /** True when the time shift buffer captures the current station. */
    val timeshiftOn: Boolean = false,
    /** The lyrics sheet of the current track. */
    val lyrics: LyricsUi = LyricsUi(),
    /** The Radio Browser directory statistics. */
    val statistics: StatisticsUi = StatisticsUi(),
    /** The in-app log viewer. */
    val diagnostics: DiagnosticsState = DiagnosticsState(),
    /** The OS scheduling status of the recording schedules. */
    val osSchedulingNote: String = "",
    /** The entries of the Archives screen: the stations, collections, genres. */
    val archiveEntries: List<ArchiveEntryUi> = emptyList(),
    /** The broadcasts of the browse that is open, or the saved broadcasts. */
    val archiveEpisodes: List<ArchiveEpisodeUi> = emptyList(),
    /** The songs of the archive broadcast that plays, with their places. */
    val archiveTracks: List<ArchiveTrackUi> = emptyList(),
    /** Active track index when playing a multi-file archive item, or null for single-file archives. */
    val archiveCurrentTrackIndex: Int? = null,
    /** The title of the browse that is open, or "" when the hub stands. */
    val archiveBrowseTitle: String = "",
    /** True when the open browse has a parent browse to return to. */
    val archiveCanGoBack: Boolean = false,
    /** True when the open Internet Archive browse has another page. */
    val archiveCanLoadMore: Boolean = false,
    /** True when the open browse reads the Internet Archive. */
    val archiveBrowseUsesInternetArchive: Boolean = false,
    /** The years found in the open Internet Archive browse, newest first. */
    val archiveYears: List<Int> = emptyList(),
    /** The year the Internet Archive browse is limited to, or null for all. */
    val archiveSelectedYear: Int? = null,
    /** True when the Internet Archive browse sorts oldest first. */
    val archiveOldestFirst: Boolean = false,
    /** The broadcasts that the app remembers, the last one first. */
    val archiveSaved: List<ArchiveEpisodeUi> = emptyList(),
    /** True while the archive reads one of its sources. */
    val archiveLoading: Boolean = false,
    /** What went wrong with the last read of an archive, when something did. */
    val archiveError: String? = null,
    /** The broadcast that plays out of the archives, when one plays. */
    val archivePlaying: ArchiveEpisodeUi? = null,
    /** The place of the listener inside the archive broadcast, in milliseconds. */
    val archivePositionMs: Long = 0L,
    /** The length of the archive broadcast, in milliseconds. */
    val archiveDurationMs: Long = 0L,
    /** Total bytes used by cached album art and station favicons. */
    val artworkCacheBytes: Long = 0L,
    /** Verified live playback qualities keyed by station key. */
    val verifiedQualities: Map<String, VerifiedQualityUi> = emptyMap()
)

/** The facts a folder of a favourite can be built from. */
enum class AutoFolderAxis(val label: String) {
    GENRE("Genre"),
    LOCATION("Country"),
    LANGUAGE("Language")
}

data class FolderProposal(val name: String, val stationKeys: List<String>)

/** All user actions the UI can trigger. Implemented by the JVM backend. */
interface UiActions {
    fun selectTab(tab: AppTab)
    fun browse(kind: BrowseKind)
    fun selectNetwork(networkId: String?)
    fun search(query: String)
    fun selectStation(key: String)
    fun toggleFavorite(key: String)
    fun restoreLastRemovedFavorite()
    fun togglePlayPause()
    fun stopPlayback()
    fun reconnect()
    fun setVolume(volume: Int)
    fun setMuted(muted: Boolean)
    fun updateSettings(settings: SettingsUi)
    fun connectLastFm(username: String, password: String)
    fun disconnectLastFm()
    fun connectListenBrainz(username: String, token: String)
    fun disconnectListenBrainz()
    fun clearHistory()
    fun clearScrobbles()
    fun openMetadataEditor(key: String)
    fun closeMetadataEditor()
    fun saveCustomMetadata(metadata: CustomMetadataUi)
    fun removeCustomMetadata(stationKey: String)
    fun refreshMetadata()
    fun setNowPlayingExpanded(expanded: Boolean)
    fun setMiniPlayerOpen(open: Boolean)
    fun exportBackup()
    fun importBackup()
    fun clearStatus()
    fun selectFolder(folderId: String?)
    fun createFolder(name: String, parentId: String?)
    /** Files the favourites that are in no folder into folders built from one of their facts. */
    fun previewOrganization(axis: AutoFolderAxis): List<FolderProposal>
    fun applyOrganization(proposals: List<FolderProposal>)
    fun undoOrganization()
    fun renameFolder(id: String, name: String)
    fun deleteFolder(id: String)
    fun moveStationToFolder(stationKey: String, folderId: String?)
    fun startRecording(title: String)
    fun stopRecording()
    fun deleteRecording(id: String)
    fun playRecording(id: String)
    /** Opens the browse of one entry of the archives: station, collection or genre. */
    fun openArchiveEntry(entryId: String)
    /** Goes back one browse level, or to the hub when the first level is open. */
    fun goArchiveBack()
    /** Goes back from a browse to the hub of the archives. */
    fun closeArchiveBrowse()
    /** Reads the next page of the browse that is open. */
    fun browseArchivesMore()
    /** Sorts the open Internet Archive browse oldest first or newest first. */
    fun setArchiveOldestFirst(oldestFirst: Boolean)
    /** Limits the open Internet Archive browse to one year, or null for every year. */
    fun selectArchiveYear(year: Int?)
    /** Searches the audio of the Internet Archive. */
    fun searchArchives(query: String)
    /** Plays one historical broadcast; [resumeMs] continues where it stopped. */
    fun playArchiveEpisode(savedId: String)
    /** Jumps to a place in the broadcast that plays. */
    fun seekArchive(positionMs: Long)
    /** Jumps to a song of the broadcast that plays. */
    fun seekArchiveTrack(index: Int)
    /** Marks a broadcast as a favourite, or takes the mark away. */
    fun toggleArchiveFavorite(savedId: String)
    /** Picks a random vintage broadcast out of the Internet Archive. */
    fun playRandomArchive()
    fun saveSchedule(schedule: ScheduleUi)
    fun deleteSchedule(uid: Int)
    fun toggleSchedule(uid: Int, enabled: Boolean)
    fun runScheduleNow(uid: Int)
    fun saveAlarm(alarm: AlarmUi)
    fun deleteAlarm(id: Int)
    fun toggleAlarm(id: Int, enabled: Boolean)
    fun importFromFile()
    fun importFromUrl(url: String)
    /** Xtream Codes login: server address, user name and password. */
    fun importFromXtream(server: String, username: String, password: String)
    /** The four Radio Browser top lists as one import, as on Android. */
    fun importTopCategories()
    fun addStation(name: String, url: String, homepage: String)
    fun removeImportedStation(key: String)
    fun setSleepTimer(minutes: Int)
    /** The -15 s rewind / back-to-live control of the player. */
    fun rewindOrGoLive()
    /** "Save part of the stream": minutes of the time shift, 0 = everything. */
    fun saveTimeshiftClip(minutes: Int)
    /** Opens the lyrics sheet of the current track. */
    fun openLyrics()
    fun closeLyrics()
    /** Opens the Radio Browser statistics screen (Settings > Advanced). */
    fun openStatistics()
    /** Opens the in-app log viewer (Settings > Advanced > "Show log"). */
    fun openDiagnostics()
    fun refreshDiagnostics()
    fun clearDiagnostics()
    /** Saves the log as a text file, as Android's "Share log" does. */
    fun shareDiagnostics()
    /** Sets how much of the log is kept: off, normal, verbose or all. */
    fun setDiagnosticsLevel(level: String)
    /** Clears cached album art and station favicons from disk and memory. */
    fun clearArtworkCache()
    /** Hides a station from the For You discovery feed. */
    fun dismissDiscoveryStation(key: String)
    /** Clears all hidden stations from the For You discovery feed. */
    fun resetDismissedDiscovery()
}
