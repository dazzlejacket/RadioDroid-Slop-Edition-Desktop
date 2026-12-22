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
    /** The Radio Browser directory statistics (Settings > Advanced on Android). */
    STATISTICS("Statistics"),
    /** The in-app log viewer (Settings > Advanced > "Show log" on Android). */
    DIAGNOSTICS("Log")
}

/** How the live Radio Browser catalogue is ordered or filtered. */
enum class BrowseKind(val label: String) {
    LOCAL("Local"),
    TOP_CLICK("Top Click"),
    TOP_VOTE("Top Vote"),
    CHANGED_LATELY("Changed Lately"),
    TRENDING("Trending"),
    SEARCH("Search")
}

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
    val imported: Boolean = false
)

data class NowPlayingUi(
    val stationKey: String? = null,
    val stationName: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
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
    val behindLive: Boolean = false
)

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
    val minimumListeningSeconds: Int = 30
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

data class UiState(
    val tab: AppTab = AppTab.STATIONS,
    val browseKind: BrowseKind = BrowseKind.TOP_CLICK,
    val searchQuery: String = "",
    val stations: List<StationUi> = emptyList(),
    val stationsLoading: Boolean = false,
    val stationsError: String? = null,
    val stationsMirror: String? = null,
    val stationsFromCache: Boolean = false,
    val favorites: List<StationUi> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
    val canUndoFavorite: Boolean = false,
    val folders: List<FolderUi> = emptyList(),
    val folderAssignments: Map<String, String> = emptyMap(),
    val selectedFolderId: String? = null,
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
    val osSchedulingNote: String = ""
)

/** All user actions the UI can trigger. Implemented by the JVM backend. */
interface UiActions {
    fun selectTab(tab: AppTab)
    fun browse(kind: BrowseKind)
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
    fun renameFolder(id: String, name: String)
    fun deleteFolder(id: String)
    fun moveStationToFolder(stationKey: String, folderId: String?)
    fun startRecording(title: String)
    fun stopRecording()
    fun deleteRecording(id: String)
    fun playRecording(id: String)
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
}
