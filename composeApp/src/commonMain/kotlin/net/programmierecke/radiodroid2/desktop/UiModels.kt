package net.programmierecke.radiodroid2.desktop

/** Top-level sections of the desktop app. */
enum class AppTab(val label: String) {
    BROWSE("Browse"),
    FAVORITES("Favourites"),
    HISTORY("History"),
    SETTINGS("Settings")
}

/** How the live Radio Browser catalogue is ordered or filtered. */
enum class BrowseKind(val label: String) {
    TOP_CLICK("Top clicked"),
    TOP_VOTE("Top voted"),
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
    val codec: String = "",
    val bitrate: Int = 0,
    val votes: Int = 0,
    val clickCount: Int = 0,
    val hls: Boolean = false,
    val favicon: String = ""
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
    val customActive: Boolean = false
)

data class HistoryUi(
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
    val darkTheme: Boolean = true,
    val lastFmEnabled: Boolean = false,
    val listenBrainzEnabled: Boolean = false,
    val useLastFmArtwork: Boolean = true,
    val scrobbleRadioEnabled: Boolean = true,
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

data class UiState(
    val tab: AppTab = AppTab.BROWSE,
    val browseKind: BrowseKind = BrowseKind.TOP_CLICK,
    val searchQuery: String = "",
    val stations: List<StationUi> = emptyList(),
    val stationsLoading: Boolean = false,
    val stationsError: String? = null,
    val stationsMirror: String? = null,
    val stationsFromCache: Boolean = false,
    val favorites: List<StationUi> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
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
    val platformNote: String = ""
)

/** All user actions the UI can trigger. Implemented by the JVM backend. */
interface UiActions {
    fun selectTab(tab: AppTab)
    fun browse(kind: BrowseKind)
    fun search(query: String)
    fun selectStation(key: String)
    fun toggleFavorite(key: String)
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
}
