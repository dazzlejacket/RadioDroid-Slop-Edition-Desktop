package net.programmierecke.radiodroid2.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.programmierecke.radiodroid2.archives.ArchiveDirectory
import net.programmierecke.radiodroid2.archives.ArchiveEpisode
import net.programmierecke.radiodroid2.archives.ArchiveSource
import net.programmierecke.radiodroid2.archives.ArchiveTrack
import net.programmierecke.radiodroid2.archives.ia.InternetArchiveClient
import net.programmierecke.radiodroid2.archives.kexp.KexpArchiveClient
import net.programmierecke.radiodroid2.archives.koop.KoopArchiveClient
import net.programmierecke.radiodroid2.archives.podcast.PodcastClient
import net.programmierecke.radiodroid2.archives.podcast.PodcastFeed
import net.programmierecke.radiodroid2.archives.wfmu.WfmuClient
import net.programmierecke.radiodroid2.archives.wwoz.WwozArchiveClient
import net.programmierecke.radiodroid2.archives.wfmu.WfmuHtml
import net.programmierecke.radiodroid2.desktop.core.ArchiveShowRecord
import net.programmierecke.radiodroid2.desktop.core.AppStore
import net.programmierecke.radiodroid2.desktop.core.ArtworkService
import net.programmierecke.radiodroid2.desktop.core.AudioOutputActivity
import net.programmierecke.radiodroid2.desktop.core.CustomMetadataService
import net.programmierecke.radiodroid2.desktop.core.DesktopAlarm
import net.programmierecke.radiodroid2.desktop.core.DesktopBuildConfig
import net.programmierecke.radiodroid2.desktop.core.DesktopSettings
import net.programmierecke.radiodroid2.desktop.core.DesktopStation
import net.programmierecke.radiodroid2.desktop.core.FavoriteFolder
import net.programmierecke.radiodroid2.desktop.core.FolderManager
import net.programmierecke.radiodroid2.station.AutoFolders
import net.programmierecke.radiodroid2.desktop.core.HistoryEntry
import net.programmierecke.radiodroid2.desktop.core.IcyMetadataReader
import net.programmierecke.radiodroid2.desktop.core.MetadataPipeline
import net.programmierecke.radiodroid2.desktop.core.PortableBackupInterchange
import net.programmierecke.radiodroid2.desktop.core.RadioBrowserClient
import net.programmierecke.radiodroid2.desktop.core.RecordingRecord
import net.programmierecke.radiodroid2.desktop.core.ScrobbleEngine
import net.programmierecke.radiodroid2.desktop.core.ScrobbleRadioService
import net.programmierecke.radiodroid2.desktop.core.ScrobbleRecord
import net.programmierecke.radiodroid2.desktop.core.StreamRecorder
import net.programmierecke.radiodroid2.importing.ImportStation
import net.programmierecke.radiodroid2.importing.M3uImportParser
import net.programmierecke.radiodroid2.importing.OpmlImportParser
import net.programmierecke.radiodroid2.importing.PlaylistFormat
import net.programmierecke.radiodroid2.importing.PlaylistFormatDetector
import net.programmierecke.radiodroid2.importing.PlsImportParser
import net.programmierecke.radiodroid2.importing.XtreamClient
import net.programmierecke.radiodroid2.importing.XtreamCredentials
import net.programmierecke.radiodroid2.importing.XtreamException
import net.programmierecke.radiodroid2.players.exoplayer.PlaybackStallDetector
import net.programmierecke.radiodroid2.players.exoplayer.ReconnectController
import net.programmierecke.radiodroid2.players.exoplayer.RetryPolicy
import net.programmierecke.radiodroid2.recording.AudioContainer
import net.programmierecke.radiodroid2.recording.CueSheetReader
import net.programmierecke.radiodroid2.recording.RecordingFileNaming
import net.programmierecke.radiodroid2.recording.RecordingSideCar
import net.programmierecke.radiodroid2.recording.RecordingTimeline
import net.programmierecke.radiodroid2.recording.RecordingUserMessage
import net.programmierecke.radiodroid2.recording.hls.HlsStreamRecorder
import net.programmierecke.radiodroid2.discovery.DiscoveryRecommender
import net.programmierecke.radiodroid2.discovery.DiscoveryStation
import net.programmierecke.radiodroid2.discovery.TasteProfile
import net.programmierecke.radiodroid2.recording.timeshift.TimeshiftSpool
import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence
import net.programmierecke.radiodroid2.recording.schedule.ScheduleResult
import net.programmierecke.radiodroid2.recording.schedule.ScheduleText
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness
import net.programmierecke.radiodroid2.discovery.catalog.CatalogDeduplicator
import net.programmierecke.radiodroid2.discovery.catalog.CatalogSearchQuery
import net.programmierecke.radiodroid2.discovery.catalog.CatalogStation
import net.programmierecke.radiodroid2.discovery.catalog.StationCatalogManager
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig
import net.programmierecke.radiodroid2.station.live.metadata.custom.TrackFormatRule
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KexpPlaySynchronizer
import net.programmierecke.radiodroid2.station.live.metadata.discovery.KexpPlayTimeline
import net.programmierecke.radiodroid2.station.live.metadata.discovery.WfmuNowPlaying
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmConfirmation
import net.programmierecke.radiodroid2.station.live.metadata.srm.SrmProvider
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.NetworkInterface
import java.nio.file.Files
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * The desktop backend: owns playback, metadata, persistence, scrobbling and
 * the credential vault. The Compose UI is a pure function of [state] and
 * sends every action through [UiActions].
 *
 * All product logic that can be decided without Android is the ported
 * RadioDroid code in :core (normalizer, tracker, policy, reconnect controller,
 * directory access, custom metadata parser, Last.fm/ListenBrainz clients).
 */
class DesktopBackend : UiActions {

    /** Mono PCM rate the recognition listener requests from libVLC. */
    private val srmSampleRate = 16_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val vlcControlExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "RadioDroid-vlc-control").apply { isDaemon = true }
    }

    private val diagnostics = net.programmierecke.radiodroid2.logging.DiagnosticsLog()
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val store = AppStore.defaultStore()
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val directory = RadioBrowserClient(http)
    private val artwork = ArtworkService(http, store.artworkCacheDir)
    private val pipeline = MetadataPipeline()
    private val icy = IcyMetadataReader()
    private val scrobbleRadio = ScrobbleRadioService(http)
    private val searcher = TrackMetadataSearcher(http, store.artworkCacheDir)
    private val lyrics = net.programmierecke.radiodroid2.lyrics.LyricsRepository.defaultRepository(http)
    private val vault = CredentialVault(store.dataDir)

    @Volatile
    private var settings: DesktopSettings = store.loadSettings()
    private var volumeSaveJob: Job? = null
    @Volatile
    private var credentials: StoredCredentials = vault.load()
    private val configs: MutableMap<String, StationMetadataConfig> =
        java.util.Collections.synchronizedMap(LinkedHashMap(store.loadCustomConfigs()))
    private val favoriteKeys: MutableSet<String> =
        java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private val catalog = ConcurrentHashMap<String, DesktopStation>()
    private val stationResolutionInFlight = ConcurrentHashMap.newKeySet<String>()
    private val importedKeys = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private val iconCache = ConcurrentHashMap<String, String>()
    private val iconLoading = ConcurrentHashMap.newKeySet<String>()

    private val dataLock = Any()
    private val foldersLock = Any()
    private val history = ArrayList<HistoryEntry>()
    private val scrobbles = ArrayList<ScrobbleRecord>()
    private val folders = ArrayList<FavoriteFolder>()
    private val folderAssignments = LinkedHashMap<String, String>()
    private var lastOrganization: FolderOrganization? = null

    private data class FolderOrganization(
        val created: Map<String, String>,
        val assigned: Map<String, String>
    )
    private val importedStations = ArrayList<DesktopStation>()
    private val recordings = ArrayList<RecordingRecord>()
    private val schedules = ArrayList<ScheduledRecording>()
    private val alarms = ArrayList<DesktopAlarm>()
    private val archiveShows = ArrayList<net.programmierecke.radiodroid2.desktop.core.ArchiveShowRecord>()
    private val dismissedDiscoveryFile = File(store.dataDir, "discovery-dismissed.json")
    private val dismissedDiscoveryKeys: MutableSet<String> = java.util.Collections.synchronizedSet(LinkedHashSet<String>())

    @Volatile
    private var lastRemovedFavorite: DesktopStation? = null
    @Volatile
    private var recordingSession: RecordingSession? = null
    @Volatile
    private var sleepTimerEndsAt = 0L
    private var lastScheduleCheckAt = System.currentTimeMillis()
    private var lastAlarmCheckAt = System.currentTimeMillis()
    @Volatile
    private var recordingPlaybackFile: File? = null

    // ------------------------------------------------------------- SRM state
    private var srmExecutor: java.util.concurrent.ExecutorService? = null
    private var srmProvider: SrmProvider? = null
    private var srmConfirmation = SrmConfirmation()
    private var srmGeneration = 0L
    private var srmWindowId = 0L
    private var nextSrmWindow = 0L
    private var srmFailures = 0
    @Volatile
    private var srmLastResult = "not-started"

    // -------------------------------------------------- time shift / rewind
    @Volatile
    private var spoolHandle: TimeshiftSpool.Handle? = null
    @Volatile
    private var spoolStationKey: String = ""
    @Volatile
    private var behindLive = false
    @Volatile
    private var rewindSnapshotFile: File? = null

    private class RecordingSession(
        val record: RecordingRecord,
        val timeline: RecordingTimeline,
        val station: DesktopStation,
        val scheduleUid: Int = -1,
        val programTitle: String = "",
        val stopAtMillis: Long = 0L,
        /** True when the session runs its own metadata reader (scheduled captures). */
        val ownMetadataReader: Boolean = false,
        /** How much pre-recorded audio sits in front of the live capture. */
        val timelineOffsetMillis: Long = 0L
    ) {
        @Volatile
        var controls: RecorderControls? = null
        var icy: IcyMetadataReader? = null
        var icyGeneration: Long = 0L
    }

    /** Stop/progress controls for either recorder (progressive or HLS). */
    private class RecorderControls(
        val stop: () -> Unit,
        val bytes: () -> Long,
        val isFinished: () -> Boolean
    )

    private val reconnectController = ReconnectController(RetryPolicy())
    private val stallDetector = PlaybackStallDetector()
    private val audioOutputActivity = AudioOutputActivity()
    @Volatile
    private var scrobbleOutputActive = false
    @Volatile
    private var audioProgressSamplesSeen = 0

    private val vlcListener = object : VlcAudioPlayer.Listener {
        override fun onVlcState(generation: Long, vlcState: VlcAudioPlayer.VlcState) {
            if (generation == 0L || generation != activeGeneration) return
            val now = System.currentTimeMillis()
            if (vlcState != VlcAudioPlayer.VlcState.PLAYING
                && vlcState != VlcAudioPlayer.VlcState.BUFFERING
            ) {
                diagnostics.summary("Player", "playback_state", mapOf(
                    "state" to vlcState.name, "station" to currentStation?.name.orEmpty()
                ))
            }
            when (vlcState) {
                VlcAudioPlayer.VlcState.CONNECTING -> {
                    if (!_state.value.nowPlaying.isPlaying) updatePlaybackState("Connecting", false, false)
                }
                VlcAudioPlayer.VlcState.BUFFERING -> {
                    // Some live HTTP streams emit buffering after playing;
                    // only show Buffering while we are not actually playing.
                    if (!_state.value.nowPlaying.isPlaying) updatePlaybackState("Buffering", false, false)
                }
                VlcAudioPlayer.VlcState.PLAYING -> {
                    if (playbackStartedAt == 0L) playbackStartedAt = now
                    updatePlaybackState("Playing", true, false, clearError = true)
                }
                VlcAudioPlayer.VlcState.PAUSED -> {
                    updatePlaybackState("Paused", false, true)
                    silenceScrobbleOutput(now)
                }
                VlcAudioPlayer.VlcState.STOPPED -> {
                    val previous = _state.value.nowPlaying.playbackState
                    if (!userPaused && desiredPlaying && previous != "Connecting"
                        && previous != "Stopped" && !previous.startsWith("Reconnecting")
                    ) {
                        handleFailure(generation, "The stream stopped unexpectedly")
                    }
                }
                VlcAudioPlayer.VlcState.ENDED -> {
                    if (behindLive) {
                        // A rewind snapshot is finite: when it runs out, the
                        // listener returns to the live stream by themselves.
                        val station = currentStation
                        if (station != null) goLive(station)
                    } else if (archivePlayback != null) {
                        finishArchivePlayback()
                    } else if (!userPaused && desiredPlaying) {
                        handleFailure(generation, "The stream ended; reconnecting")
                    }
                }
                VlcAudioPlayer.VlcState.ERROR -> handleFailure(generation, "The stream could not be played")
            }
        }

        override fun onVlcError(generation: Long, message: String) {
            handleFailure(generation, message)
        }

        override fun onVlcTime(generation: Long, positionMs: Long) {
            // Live streams have no meaningful duration; wall time drives the
            // scrobble policy and reconnect stability window.
        }

        override fun onVlcAudioQuality(generation: Long, quality: net.programmierecke.radiodroid2.station.StreamQuality) {
            if (generation != activeGeneration) return
            val station = currentStation ?: return
            net.programmierecke.radiodroid2.station.StreamQuality.rememberVerified(station.key(), quality)
            val uiQ = VerifiedQualityUi(
                codec = quality.codec,
                bitrateKbps = quality.bitrateKbps,
                sampleRateHz = quality.sampleRateHz,
                channelCount = quality.channelCount,
                hlsAdaptive = quality.hlsAdaptive,
                concise = quality.conciseLabel(),
                detailed = quality.technicalDetailsLabel()
            )
            update { s ->
                val updatedMap = s.verifiedQualities + (station.key() to uiQ)
                val base = s.copy(verifiedQualities = updatedMap)
                if (base.nowPlaying.stationKey != station.key()) base
                else base.copy(nowPlaying = base.nowPlaying.copy(
                    qualitySummary = quality.conciseLabel(),
                    qualityDetailed = quality.technicalDetailsLabel(),
                    qualityVerified = true
                ))
            }
        }
    }

    private val scrobbleListener = object : ScrobbleEngine.Listener {
        override fun onScrobbleEvent(event: ScrobbleEngine.ScrobbleEvent) {
            val record = ScrobbleRecord(
                event.timestampMillis, event.service, event.action,
                event.artist, event.title, event.status, event.detail
            )
            synchronized(dataLock) {
                scrobbles.add(record)
                while (scrobbles.size > 300) scrobbles.removeAt(0)
                store.saveScrobbles(scrobbles)
            }
            update { it.copy(scrobbles = scrobbleUi()) }
        }
    }

    private val vlc = VlcAudioPlayer(vlcListener)

    /**
     * Serializes native player control away from the Compose thread. libVLC
     * calls can wait on its input/audio locks; a station click must only
     * enqueue that work, never inherit it.
     */
    private fun vlcControl(task: VlcAudioPlayer.() -> Unit) {
        try {
            vlcControlExecutor.execute {
                try {
                    task(vlc)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    private val nativeVolumeUpdates = VolumeUpdateDispatcher { volume -> vlc.setVolume(volume) }
    private val scrobbleEngine = ScrobbleEngine(http, scrobbleListener)
    private val osScheduler = OsRecordingScheduler()
    @Volatile
    private var osSchedulerNote = ""

    private val generationCounter = AtomicLong(0)
    private val artworkCounter = AtomicLong(0)
    private val eventCounter = AtomicInteger(0)

    @Volatile
    private var activeGeneration = 0L
    @Volatile
    private var failureHandledGeneration = -1L
    @Volatile
    private var currentStation: DesktopStation? = null
    @Volatile
    private var desiredPlaying = false
    @Volatile
    private var userPaused = false
    @Volatile
    private var lastFedRawTitle = ""
    @Volatile
    private var attemptStartedAt = 0L
    @Volatile
    private var playbackStartedAt = 0L
    @Volatile
    private var lastObservedInputBytes = -1L
    @Volatile
    private var lastObservedAudioProgress = -1L
    @Volatile
    private var lastIcyActivityAt = 0L
    @Volatile
    private var icyUnavailable = false

    private var browseJob: Job? = null
    private var searchJob: Job? = null
    private var reconnectJob: Job? = null
    private var customJob: Job? = null
    private var discoveryJob: Job? = null
    @Volatile
    private var discoveryActiveUntil = 0L
    @Volatile
    private var discoveryEntryId = ""
    private var wfmuShowDirectory: Map<String, WfmuHtml.Show> = emptyMap()
    private var wfmuShowDirectoryFetchedAt = 0L
    @Volatile
    private var discoveryDiagnostic = "not-started"
    @Volatile
    private var shutDown = false

    private var iconNoteLfm = ""
    private var iconNoteLb = ""
    private var authBusy = false

    init {
        synchronized(dataLock) {
            history.addAll(store.loadHistory())
            scrobbles.addAll(store.loadScrobbles())
            recordings.addAll(store.loadRecordings())
            schedules.addAll(store.loadSchedules())
            alarms.addAll(store.loadAlarms())
            archiveShows.addAll(store.loadArchiveShows())
        }
        synchronized(foldersLock) {
            folders.addAll(store.loadFolders())
            folderAssignments.putAll(store.loadFolderAssignments())
        }
        store.loadImportedStations().forEach { station ->
            catalog[station.key()] = station
            importedKeys.add(station.key())
            synchronized(dataLock) { importedStations.add(station) }
        }
        store.loadFavorites().forEach { station ->
            catalog[station.key()] = station
            favoriteKeys.add(station.key())
        }

        val vlcOk = try {
            vlc.initialize()
        } catch (_: Throwable) {
            false
        }

        reconfigureScrobble()
        vlc.setEqualizerSignal(
            settings.equalizerEnabled, settings.equalizerPreamp,
            net.programmierecke.radiodroid2.equalizer.EqualizerBandLevels.decode(settings.equalizerLevels).toList()
        )
        recordNativeInitDiagnostics(vlcOk)

        _state.value = UiState(
            stationsLoading = false,
            favorites = favoriteStationsUi(),
            favoriteKeys = favoriteKeys.toSet(),
            folders = foldersUi(),
            folderAssignments = synchronized(foldersLock) { LinkedHashMap(folderAssignments) },
            importedStations = importedStationsUi(),
            recordings = recordingsUi(),
            schedules = schedulesUi(),
            alarms = alarmsUi(),
            nowPlaying = NowPlayingUi(
                playbackState = "Stopped",
                minimumSeconds = settings.minimumListeningSeconds
            ),
            volume = settings.volume,
            muted = settings.muted,
            history = historyUi(),
            scrobbles = scrobbleUi(),
            settings = settingsUi(),
            auth = authUi(),
            vlcAvailable = vlcOk && vlc.available,
            vlcBackend = vlc.backendDescription,
            vlcError = vlc.initializationError,
            srmEngineAvailable = vlc.srmEngineAvailable,
            osSchedulingNote = OsRecordingScheduler.describe(osScheduler, registeredOsTaskCount()),
            archiveEntries = archiveDirectoryUi(),
            archiveSaved = archiveSavedUi()
        )

        startTicker()
        loadDismissedDiscoveryKeys()
        browse(BrowseKind.FOR_YOU)
    }

    // ---------------------------------------------------------------- playback

    override fun selectStation(key: String) {
        if (key.startsWith("archive:")) {
            playArchiveEpisode(key.removePrefix("archive:"))
            return
        }
        val catalogEntry = catalog[key]
        if (catalogEntry == null) {
            // A station in the track history may no longer be part of the
            // loaded browse page. Resolve its stable Radio Browser UUID once
            // instead of making the Play control a silent dead end.
            if (!looksLikeRadioBrowserUuid(key) || !stationResolutionInFlight.add(key)) return
            update { it.copy(statusMessage = "Finding that station in Radio Browser…") }
            scope.launch {
                val resolved = try {
                    directory.stationByUuid(key)
                } catch (_: Throwable) {
                    null
                }
                stationResolutionInFlight.remove(key)
                if (resolved != null) {
                    catalog[resolved.key()] = resolved
                    selectStation(resolved.key())
                } else {
                    update {
                        it.copy(statusMessage = "That station is no longer available in Radio Browser")
                    }
                }
            }
            return
        }
        val station = catalogEntry
        stopArchivePlayback()
        stopHelpers()
        recordingPlaybackFile = null
        pipeline.reset()
        lastFedRawTitle = ""
        eventCounter.set(0)
        scrobbleEngine.reset()
        currentStation = station
        desiredPlaying = true
        userPaused = false
        reconnectController.onPlaybackStarted()

        val config = configs[key]
        val initialNote = when {
            config?.isRecognitionOnly() == true && vlc.srmEngineAvailable && settings.srmEnabled ->
                StationMetadataConfig.desktopRecognitionNote()
            config?.isRecognitionOnly() == true && vlc.srmEngineAvailable ->
                StationMetadataConfig.desktopRecognitionNote() +
                    " Turn on Identify songs in Settings > Metadata."
            config?.isRecognitionOnly() == true ->
                StationMetadataConfig.desktopUnavailableNote()
            else -> ""
        }
        update {
            it.copy(
                nowPlaying = NowPlayingUi(
                    stationKey = station.key(),
                    stationName = station.name,
                    title = station.name,
                    playbackState = "Connecting",
                    minimumSeconds = settings.minimumListeningSeconds,
                    customActive = config?.usesCustomEndpoint() == true,
                    metadataNote = initialNote,
                    recordingPlayback = false
                ),
                statusMessage = "Connecting to ${station.name}"
            )
        }
        requestArtwork(station, "", "", "", station.favicon, "station icon")
        startAttempt(station)
    }

    private fun stopHelpers() {
        reconnectJob?.cancel()
        reconnectJob = null
        customJob?.cancel()
        customJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryActiveUntil = 0L
        discoveryEntryId = ""
        icy.stopAsync()
        vlcControl { this.stop() }
        stopSpool()
        resetSrm(clearMetadata = false)
        activeGeneration = generationCounter.incrementAndGet()
        failureHandledGeneration = -1L
    }

    private fun beginPlaybackHealthClock() {
        val now = System.currentTimeMillis()
        attemptStartedAt = now
        playbackStartedAt = 0L
        lastObservedInputBytes = -1L
        lastObservedAudioProgress = -1L
        audioProgressSamplesSeen = 0
        scrobbleOutputActive = false
        stallDetector.onStreamStarted(now)
        audioOutputActivity.start(now)
    }

    private fun setScrobbleOutputActive(active: Boolean, now: Long) {
        if (active == scrobbleOutputActive) return
        scrobbleOutputActive = active
        scrobbleEngine.onPlaybackChanged(active, now)
    }

    private fun silenceScrobbleOutput(now: Long) {
        audioOutputActivity.pause()
        setScrobbleOutputActive(false, now)
    }

    private fun samplePlaybackHealth(now: Long) {
        val sample = vlc.audioProgressSample()
        if (sample == null) {
            // Media statistics are normally available in libVLC. If an output
            // build does not provide them, keep the old state-based behavior
            // rather than disabling scrobbles altogether.
            if (_state.value.nowPlaying.isPlaying && playbackStartedAt > 0L
                && now - playbackStartedAt > 8_000L && audioProgressSamplesSeen == 0
            ) {
                setScrobbleOutputActive(true, now)
            }
            return
        }
        audioProgressSamplesSeen++
        val inputBytes = sample.inputBytesRead
        if (lastObservedInputBytes >= 0L && inputBytes != lastObservedInputBytes) {
            stallDetector.onBytesRead(now)
        }
        lastObservedInputBytes = inputBytes

        val audioProgress = sample.decodedAudio + sample.audioBuffersPlayed
        if (lastObservedAudioProgress >= 0L && audioProgress != lastObservedAudioProgress) {
            reconnectController.onAudioProgress(System.nanoTime() / 1_000_000)
        }
        lastObservedAudioProgress = audioProgress
        stallDetector.onPositionChanged(now, audioProgress)

        if (_state.value.nowPlaying.isPlaying) {
            setScrobbleOutputActive(
                audioOutputActivity.sample(now, sample.decodedAudio, sample.audioBuffersPlayed),
                now
            )
        }
    }

    private fun startAttempt(station: DesktopStation) {
        if (shutDown) return
        if (!vlc.available) {
            update {
                it.copy(
                    nowPlaying = it.nowPlaying.copy(
                        playbackState = "Error",
                        error = vlc.initializationError ?: "VLC audio backend is not available"
                    )
                )
            }
            return
        }
        // Any pending reconnect timer is superseded by this attempt.
        reconnectJob?.cancel()
        reconnectJob = null

        val generation = generationCounter.incrementAndGet()
        activeGeneration = generation
        failureHandledGeneration = -1L
        beginPlaybackHealthClock()
        lastIcyActivityAt = 0L
        icyUnavailable = false

        val config = configs[station.key()]
        val mode = config?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode == StationMetadataConfig.Mode.SRM_ONLY) {
            // Recognition Only: no ICY reader, no custom poller, no discovery
            // poller - stream and channel metadata are never substituted. The
            // recognition listener is started by the SRM ticker when the
            // setting is on and the engine is available.
            icy.stopAsync()
            customJob?.cancel()
            customJob = null
            discoveryJob?.cancel()
            discoveryJob = null
            discoveryActiveUntil = 0L
            discoveryEntryId = ""
            val note = when {
                vlc.srmEngineAvailable && settings.srmEnabled ->
                    StationMetadataConfig.desktopRecognitionNote()
                vlc.srmEngineAvailable ->
                    StationMetadataConfig.desktopRecognitionNote() +
                        " Turn on Identify songs in Settings > Metadata."
                else -> StationMetadataConfig.desktopUnavailableNote()
            }
            update { s ->
                if (s.nowPlaying.stationKey != station.key()) s
                else s.copy(nowPlaying = s.nowPlaying.copy(
                    metadataNote = note,
                    customActive = false,
                    streamTitle = "",
                    source = "",
                    freshness = "",
                    rule = "",
                    artist = "",
                    album = "",
                    title = station.name,
                    artworkPath = null,
                    artworkNote = ""
                ))
            }
        } else {
            if (mode == StationMetadataConfig.Mode.AUTOMATIC) {
                icy.start(station.playbackUrl, icyListenerFor(station, generation))
                startDiscoveryPoller(station)
            } else {
                icy.stopAsync()
            }
            startCustomPoller(station, mode)
        }

        val initialQuality = net.programmierecke.radiodroid2.station.StreamQuality.getVerified(station.key())
            ?: net.programmierecke.radiodroid2.station.StreamQuality.reported(station.codec, station.bitrate, station.isHls)
        update { s ->
            if (s.nowPlaying.stationKey != station.key()) s
            else s.copy(nowPlaying = s.nowPlaying.copy(
                qualitySummary = initialQuality.conciseLabel(),
                qualityDetailed = initialQuality.technicalDetailsLabel(),
                qualityVerified = initialQuality.verified
            ))
        }
        vlcControl {
            if (generation != activeGeneration || currentStation?.key() != station.key()) return@vlcControl
            val started = play(
                station.playbackUrl, generation, settings.volume, settings.muted
            )
            if (!started) {
                handleFailure(generation, "This station could not be played")
            } else if (!station.isHls) {
                startSpoolIfNeeded(station)
            }
        }
    }

    private fun icyListenerFor(station: DesktopStation, generation: Long) = object : IcyMetadataReader.Listener {
        override fun onConnected() {
            if (generation == activeGeneration) lastIcyActivityAt = System.currentTimeMillis()
        }

        override fun onStreamInfo(icyName: String, icyBitrate: String) {
            if (generation != activeGeneration) return
            lastIcyActivityAt = System.currentTimeMillis()
        }

        override fun onStreamTitle(streamTitle: String, streamUrl: String) {
            if (generation != activeGeneration) return
            if (currentStation?.key() != station.key()) return
            val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
            if (mode != StationMetadataConfig.Mode.AUTOMATIC) return
            lastIcyActivityAt = System.currentTimeMillis()
            update { s -> s.copy(nowPlaying = s.nowPlaying.copy(streamTitle = streamTitle)) }
            if (System.currentTimeMillis() < discoveryActiveUntil) return
            if (streamTitle == lastFedRawTitle) return
            lastFedRawTitle = streamTitle
            feedStreamTitle(station, streamTitle)
        }

        override fun onEnded() {
            if (generation != activeGeneration) return
            icyUnavailable = true
            update { s ->
                if (s.nowPlaying.stationKey == station.key() && s.nowPlaying.metadataNote.isBlank()) {
                    s.copy(nowPlaying = s.nowPlaying.copy(metadataNote = "Song information is no longer available."))
                } else s
            }
        }

        override fun onError(message: String) {
            if (generation != activeGeneration) return
            icyUnavailable = true
            update { s ->
                if (s.nowPlaying.stationKey == station.key() && s.nowPlaying.source.isBlank()) {
                    s.copy(nowPlaying = s.nowPlaying.copy(metadataNote = message))
                } else s
            }
        }
    }

    private fun feedStreamTitle(station: DesktopStation, rawTitle: String) {
        val cfg = configs[station.key()]
        val mode = cfg?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode != StationMetadataConfig.Mode.AUTOMATIC) return
        if (System.currentTimeMillis() < discoveryActiveUntil) return
        if (isGenericStreamTitle(rawTitle, station)) return
        val now = System.currentTimeMillis()
        var titleArg = rawTitle
        var artistArg = ""
        if (cfg != null && cfg.hasSimpleTrackRule()) {
            val parsed = TrackFormatRule.apply(cfg.trackFormat, cfg.trackSeparator, cfg.stripText, rawTitle, "")
            if (parsed != null) {
                titleArg = parsed.title
                artistArg = parsed.artist
            }
        }
        val result = pipeline.process(
            station.key(), station.name, titleArg, artistArg, "",
            MetadataSource.STREAM, now, 0L, TrackFreshness.VERIFIED
        )
        acceptMetadata(station, result, null)
    }

    private fun startCustomPoller(station: DesktopStation, mode: StationMetadataConfig.Mode) {
        customJob?.cancel()
        customJob = null
        if (!desiredPlaying) return
        if (mode != StationMetadataConfig.Mode.CUSTOM) return
        val config = configs[station.key()] ?: return
        if (config.url.isBlank() || !config.usesCustomEndpoint()) return
        val generation = activeGeneration
        customJob = scope.launch {
            var failures = 0
            while (isActive && desiredPlaying && activeGeneration == generation
                && currentStation?.key() == station.key() && !userPaused
            ) {
                val track = try {
                    withContext(Dispatchers.IO) { CustomMetadataService.fetch(config, http) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                if (!isActive || activeGeneration != generation) break
                if (track != null) {
                    val now = System.currentTimeMillis()
                    val freshness = CustomMetadataService.freshness(config, track, now)
                    if (freshness != TrackFreshness.STALE) {
                        failures = 0
                        val result = pipeline.process(
                            station.key(), station.name, track.title, track.artist,
                            track.album, MetadataSource.CUSTOM_URL, now,
                            track.timestamp, freshness
                        )
                        acceptMetadata(station, result, track.artwork)
                        delay(config.refreshSeconds * 1000L)
                        continue
                    }
                }
                failures = minOf(failures + 1, 4)
                update { s ->
                    if (s.nowPlaying.stationKey == station.key()) s.copy(nowPlaying = s.nowPlaying.copy(
                        metadataNote = "The custom song-information link is unavailable. Trying again…"
                    )) else s
                }
                delay(15_000L shl failures)
            }
        }
    }

    /**
     * Polls the bundled ScrobbleRadio connector catalogue for an exact
     * stream/homepage match in Automatic mode. While a fresh connector track
     * is active it takes precedence over the stream's own ICY/ID3 title, as
     * in RadioDroid; when no connector matches or the endpoint is unreachable
     * the stream metadata remains in use.
     */
    private fun startDiscoveryPoller(station: DesktopStation) {
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryActiveUntil = 0L
        discoveryEntryId = ""
        discoveryDiagnostic = "no connector for selected station"
        if (!settings.scrobbleRadioEnabled || shutDown) {
            discoveryDiagnostic = "disabled"
            return
        }
        val entry: DiscoveryRegistry.Entry = try {
            scrobbleRadio.find(station)
        } catch (_: Throwable) {
            null
        } ?: return
        discoveryDiagnostic = "connector=${entry.id} kind=${entry.kind} awaiting-fetch"
        if (!desiredPlaying || userPaused || activeGeneration == 0L) return
        val generation = activeGeneration
        if (entry.kind == "kexp") {
            startKexpDiscoveryPoller(station, entry, generation)
            return
        }
        if (entry.kind == "wfmu") {
            // Do not let the first ambiguous ICY sentence win the race against
            // the first fetch of the authoritative playlist endpoint.
            discoveryActiveUntil = System.currentTimeMillis() + 30_000L
            startWfmuDiscoveryPoller(station, entry, generation)
            return
        }
        discoveryJob = scope.launch {
            var failures = 0
            while (isActive && desiredPlaying && activeGeneration == generation
                && currentStation?.key() == station.key() && !userPaused
            ) {
                val config = configs[station.key()]
                if (config != null && !config.usesStreamMetadata()) break
                val now = System.currentTimeMillis()
                val track = try {
                    withContext(Dispatchers.IO) { scrobbleRadio.fetch(entry, station, now) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                if (!isActive || activeGeneration != generation || currentStation?.key() != station.key()) break
                if (track != null) {
                    failures = 0
                    discoveryDiagnostic = "connector=${entry.id} fetched='${track.artist} - ${track.title}'"
                    discoveryActiveUntil = System.currentTimeMillis() + 90_000L
                    discoveryEntryId = entry.id
                    val eventAt = System.currentTimeMillis()
                    val result = pipeline.process(
                        station.key(), station.name, track.title, track.artist, track.album,
                        MetadataSource.DISCOVERY, eventAt, track.stamp, TrackFreshness.RECENT
                    )
                    acceptMetadata(station, result, track.artworkUrl.ifBlank { null },
                        "ScrobbleRadio connector: ${entry.id}")
                    delay(20_000L)
                } else {
                    failures = minOf(failures + 1, 3)
                    discoveryDiagnostic = "connector=${entry.id} fetch=unavailable/stale/filtered"
                    delay(if (failures >= 2) 60_000L else 25_000L)
                }
            }
        }
    }

    /**
     * KEXP discovery poller. Evaluates the station's 5-play timeline at the
     * listener's buffered audio playhead through the ported KexpPlaySynchronizer,
     * so titles do not jump ahead of the audio, never regress backwards on
     * buffer jitter, and airbreaks clear the track without a failure backoff.
     *
     * <p>libVLC keeps a much smaller live buffer than Android's ring buffer
     * (network caching is about 1.5 s), so the player buffer contribution is
     * reported as 0 and the 15 s stream latency constant covers the transport
     * delay behind KEXP's studio log.</p>
     */
    private fun startKexpDiscoveryPoller(station: DesktopStation, entry: DiscoveryRegistry.Entry,
                                         generation: Long) {
        discoveryJob = scope.launch {
            val synchronizer = KexpPlaySynchronizer()
            var failures = 0
            var airbreakActive = false
            while (isActive && desiredPlaying && activeGeneration == generation
                && currentStation?.key() == station.key() && !userPaused
            ) {
                val config = configs[station.key()]
                if (config != null && !config.usesStreamMetadata()) break
                val now = System.currentTimeMillis()
                val body = try {
                    withContext(Dispatchers.IO) { scrobbleRadio.fetchBody(entry) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                if (!isActive || activeGeneration != generation || currentStation?.key() != station.key()) break
                var selection: KexpPlayTimeline.Selection? = null
                if (body != null) {
                    selection = try {
                        val plays = withContext(Dispatchers.IO) { KexpPlayTimeline.parsePlays(body) }
                        synchronizer.ingest(plays, now, 0L)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        null
                    }
                }
                if (!isActive || activeGeneration != generation || currentStation?.key() != station.key()) break
                if (selection != null) {
                    failures = 0
                    when (selection.status) {
                        KexpPlayTimeline.Status.TRACK -> {
                            val track = selection.track ?: continue
                            airbreakActive = false
                            discoveryDiagnostic =
                                "connector=kexp timeline=track airdate=${track.stamp} fetched='${track.artist} - ${track.title}'"
                            discoveryActiveUntil = System.currentTimeMillis() + 90_000L
                            discoveryEntryId = entry.id
                            val eventAt = System.currentTimeMillis()
                            val result = pipeline.process(
                                station.key(), station.name, track.title, track.artist, track.album,
                                MetadataSource.DISCOVERY, eventAt, track.stamp, track.freshnessAt(eventAt)
                            )
                            acceptMetadata(station, result, track.artworkUrl.ifBlank { null },
                                "ScrobbleRadio connector: kexp (buffer-synchronized)")
                        }
                        KexpPlayTimeline.Status.AIRBREAK -> {
                            airbreakActive = true
                            discoveryDiagnostic = "connector=kexp timeline=airbreak"
                            discoveryActiveUntil = System.currentTimeMillis() + 120_000L
                            discoveryEntryId = entry.id
                            // An airbreak is a valid answer, not a failure: the
                            // shown track is cleared and the tracker is reset so
                            // the next track publishes again.
                            pipeline.reset()
                            update { s ->
                                if (s.nowPlaying.stationKey != station.key()) s
                                else s.copy(nowPlaying = s.nowPlaying.copy(
                                    title = station.name,
                                    artist = "",
                                    album = "",
                                    source = "",
                                    freshness = "",
                                    rule = "",
                                    streamTitle = "",
                                    metadataNote = "On air break"
                                ))
                            }
                        }
                        KexpPlayTimeline.Status.WAITING_FOR_AUDIO -> {
                            discoveryDiagnostic = "connector=kexp timeline=waiting-for-audio"
                        }
                        KexpPlayTimeline.Status.STALE -> {
                            discoveryDiagnostic = "connector=kexp timeline=stale"
                        }
                    }
                    delay(synchronizer.nextCheckDelayMillis(selection, System.currentTimeMillis()))
                } else {
                    failures = minOf(failures + 1, 3)
                    discoveryDiagnostic = "connector=kexp fetch=unavailable/invalid"
                    if (airbreakActive) {
                        // Keep the cleared state when the API is briefly unreachable.
                        discoveryActiveUntil = System.currentTimeMillis() + 60_000L
                    }
                    delay(if (failures >= 2) 60_000L else 25_000L)
                }
            }
        }
    }

    /**
     * WFMU discovery poller. The station's Icecast title is a display sentence
     * whose "by" clause also contains the programme and the station name, so it
     * cannot be split reliably. The station-owned JSON feed carries the song,
     * programme and host-talk segment in separate fields; that answer is the
     * authority for music and speech, and the ambiguous ICY sentence is not
     * allowed to replace it during a short endpoint failure.
     */
    private fun startWfmuDiscoveryPoller(station: DesktopStation, entry: DiscoveryRegistry.Entry,
                                         generation: Long) {
        discoveryJob = scope.launch {
            var failures = 0
            var lastSpeechKey = ""
            while (isActive && desiredPlaying && activeGeneration == generation
                && currentStation?.key() == station.key() && !userPaused
            ) {
                val config = configs[station.key()]
                if (config != null && !config.usesStreamMetadata()) break
                val body = try {
                    withContext(Dispatchers.IO) { scrobbleRadio.fetchBody(entry) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                val nowPlaying = try {
                    WfmuNowPlaying.parse(body)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                if (!isActive || activeGeneration != generation || currentStation?.key() != station.key()) break
                if (nowPlaying == null) {
                    failures = minOf(failures + 1, 3)
                    discoveryDiagnostic = "connector=wfmu fetch=unavailable/invalid"
                    // For this station the ICY sentence is known to mix the show
                    // into the artist. No song information is better than wrong
                    // song information while the authoritative feed is down.
                    discoveryActiveUntil = System.currentTimeMillis() + 60_000L
                    discoveryEntryId = entry.id
                    delay(if (failures >= 2) 45_000L else 20_000L)
                    continue
                }

                failures = 0
                discoveryActiveUntil = System.currentTimeMillis() + 45_000L
                discoveryEntryId = entry.id
                val showIdentity = try {
                    wfmuShowIdentity(nowPlaying.programId, nowPlaying.programTitle)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    nowPlaying.programTitle to ""
                }
                if (!isActive || activeGeneration != generation || currentStation?.key() != station.key()) break
                val showName = showIdentity.first
                val showHost = showIdentity.second
                val track = nowPlaying.track()
                if (track != null) {
                    lastSpeechKey = ""
                    discoveryDiagnostic =
                        "connector=wfmu segment=${nowPlaying.segmentId} fetched='${track.artist} - ${track.title}'"
                    val eventAt = System.currentTimeMillis()
                    val result = pipeline.process(
                        station.key(), station.name, track.title, track.artist, track.album,
                        MetadataSource.DISCOVERY, eventAt, nowPlaying.segmentId, TrackFreshness.RECENT
                    )
                    acceptMetadata(station, result, track.artworkUrl.ifBlank { null },
                        "WFMU live playlist", showName, showHost)
                } else {
                    val speechKey = nowPlaying.programId + ":" + nowPlaying.segmentId + ":" + nowPlaying.spokenText
                    discoveryDiagnostic = "connector=wfmu segment=${nowPlaying.segmentId} speech-or-missing"
                    if (speechKey != lastSpeechKey) {
                        lastSpeechKey = speechKey
                        pipeline.reset()
                        lyricsPrefetched = null
                        val displayShow = showName.ifBlank { station.name }
                        val note = if (nowPlaying.live) nowPlaying.spokenText
                        else "No live song information is available."
                        update { s ->
                            if (s.nowPlaying.stationKey != station.key()) s
                            else s.copy(nowPlaying = s.nowPlaying.copy(
                                title = displayShow,
                                artist = "",
                                album = "",
                                showName = displayShow,
                                showHost = showHost,
                                source = "DISCOVERY",
                                freshness = "live",
                                rule = "wfmu-program",
                                streamTitle = "",
                                metadataNote = note,
                                artworkPath = null,
                                artworkNote = "Looking up artwork..."
                            ))
                        }
                        requestArtwork(station, "", "", "", station.favicon, "station icon")
                    }
                }
                delay(15_000L)
            }
        }
    }

    /**
     * Reads the public WFMU programme directory for the clean programme name
     * and host. The now-playing feed names the programme by stable code and
     * often by a display title; the directory is the station's own fielded
     * source for the separate host name, so no "with"-suffix is stripped by hand.
     */
    private suspend fun wfmuShowIdentity(programId: String, fallbackTitle: String): Pair<String, String> {
        if (programId.isBlank()) return fallbackTitle to ""
        val now = System.currentTimeMillis()
        val refreshAfterMs = if (wfmuShowDirectory.isEmpty()) 15L * 60L * 1000L else 6L * 60L * 60L * 1000L
        if (now - wfmuShowDirectoryFetchedAt > refreshAfterMs) {
            wfmuShowDirectoryFetchedAt = now
            val outcome = withContext(Dispatchers.IO) { wfmu.showDirectory() }
            val shows = outcome.value
            if (outcome.successful && shows != null) {
                wfmuShowDirectory = shows.associateBy { it.code }
            }
        }
        val show = wfmuShowDirectory[programId]
        return if (show != null) {
            show.name to (show.dj ?: "")
        } else {
            fallbackTitle to ""
        }
    }

    // ---------------------------------------------------------------- SRM

    /** Engine availability for the editor and the settings screen. */
    fun srmEngineAvailable(): Boolean = vlc.srmEngineAvailable

    /** Last SRM window outcome (diagnostics; no secrets). */
    fun srmDiagnostic(): String =
        "$srmLastResult listener=${if (vlc.srmListenerRunning()) vlc.srmListenerState() else "none"}"

    private fun srmActive(): Boolean =
        srmExecutor != null || nextSrmWindow != 0L || vlc.srmListenerRunning()

    /**
     * Resets the recognition state: cancels the in-flight request, forgets the
     * candidate, stops the silent listener and (optionally) clears metadata
     * that came from SRM. Mirrors Android's resetSrm().
     */
    private fun resetSrm(clearMetadata: Boolean) {
        srmGeneration++
        try {
            srmProvider?.cancel()
        } catch (_: Throwable) {
        }
        srmProvider = null
        srmConfirmation = SrmConfirmation()
        nextSrmWindow = 0L
        srmFailures = 0
        vlc.stopSrmListener()
        if (clearMetadata) {
            val station = currentStation
            if (station != null && _state.value.nowPlaying.stationKey == station.key()
                && _state.value.nowPlaying.source == MetadataSource.SRM.name
            ) {
                update { s ->
                    s.copy(nowPlaying = s.nowPlaying.copy(
                        title = station.name,
                        artist = "",
                        album = "",
                        source = "",
                        freshness = "",
                        rule = ""
                    ))
                }
            }
        }
    }

    /**
     * One SRM poll tick, mirroring Android's pollSrm(): runs only for
     * SRM_ONLY stations while the setting is on and audio is audible; takes
     * a finished 12 s window, arms the next and sends the fingerprint on a
     * single-thread executor; failures back off exponentially and honour
     * Retry-After; two confirmed windows publish the track.
     */
    private fun tickSrm(now: Long) {
        val station = currentStation
        if (shutDown) return
        if (station == null || !desiredPlaying || userPaused) {
            if (srmActive()) resetSrm(clearMetadata = false)
            return
        }
        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode != StationMetadataConfig.Mode.SRM_ONLY || !settings.srmEnabled
            || !vlc.available || !vlc.srmEngineAvailable
        ) {
            if (srmActive()) resetSrm(clearMetadata = true)
            return
        }
        if (!_state.value.nowPlaying.isPlaying || settings.muted || settings.volume <= 0) {
            resetSrm(clearMetadata = false)
            return
        }
        if (!vlc.srmListenerRunning()) {
            if (!vlc.startSrmListener(station.playbackUrl, srmSampleRate)) {
                srmLastResult = "listener-failed"
                return
            }
            srmLastResult = "listener-started"
        }
        if (srmProvider != null || now < nextSrmWindow) return
        val window = vlc.srmTap.take() ?: return
        vlc.srmTap.arm(srmSampleRate)
        // The power of the window tells whether the tap delivered audio or
        // silence; the provider drops a window under the silence gate, and
        // the diagnostic would otherwise say "no match" for both.
        var windowPower = 0L
        for (sample in window.pcm) windowPower += sample.toLong() * sample.toLong()
        val windowRms = Math.sqrt(windowPower.toDouble() / maxOf(1, window.pcm.size)).toInt()
        srmLastResult = "window=ready samples=${window.pcm.size} rate=${window.rate} rms=$windowRms"
        diagnostics.summary("SRM", "srm", mapOf(
            "window" to "ready", "samples" to window.pcm.size.toString(), "rate" to window.rate.toString(),
            "rms" to windowRms.toString()
        ))
        // The provider's own gate drops a window under this power. Saying
        // "window silent" here keeps the two apart in the log.
        if (windowRms < 256) {
            srmLastResult = "window_silent id=${srmWindowId + 1} rms=$windowRms"
            diagnostics.summary("SRM", "srm", mapOf("result" to "window_silent", "rms" to windowRms.toString()))
            return
        }
        val executor = srmExecutor ?: java.util.concurrent.Executors
            .newSingleThreadExecutor().also { srmExecutor = it }
        val provider = SrmProvider(http)
        srmProvider = provider
        val generation = srmGeneration
        val id = ++srmWindowId
        executor.execute {
            var answer: SrmConfirmation.Match? = null
            var failed = false
            try {
                answer = provider.recognize(window)
            } catch (_: Throwable) {
                failed = true
            }
            if (generation != srmGeneration) return@execute
            srmProvider = null
            srmFailures = if (failed) minOf(4, srmFailures + 1) else 0
            nextSrmWindow = System.currentTimeMillis() +
                maxOf(10_000L shl srmFailures, provider.retryAfterMs)
            srmLastResult = when {
                failed -> "provider_error id=$id"
                answer != null -> "match id=$id"
                else -> "no_match id=$id rms=$windowRms reject=${provider.lastReject}"
            }
            diagnostics.summary("SRM", "srm", mapOf(
                "result" to when {
                    failed -> "provider_error"
                    answer != null -> "match"
                    else -> "no_match"
                },
                "id" to id.toString(),
                "rms" to windowRms.toString(),
                "reject" to provider.lastReject
            ))
            if (!failed) {
                val confirmed = srmConfirmation.observe(id, window.start, window.end, answer)
                if (confirmed != null) {
                    srmLastResult = "confirmed id=$id"
                    diagnostics.summary("SRM", "srm", mapOf("result" to "confirmed", "id" to id.toString()))
                    publishSrmMatch(station, confirmed)
                } else if (answer != null) {
                    srmLastResult = "candidate_waiting id=$id"
                }
            }
        }
    }

    /** A twice-confirmed recognition result is published like Android does. */
    private fun publishSrmMatch(station: DesktopStation, confirmed: SrmConfirmation.Match) {
        val now = System.currentTimeMillis()
        val result = pipeline.process(
            station.key(), station.name, confirmed.title, confirmed.artist, "",
            MetadataSource.SRM, now, now, TrackFreshness.VERIFIED
        )
        acceptMetadata(station, result, null, "")
    }

    // ------------------------------------------------------ time shift

    /** The spool of the current station, or null. */
    private fun spoolFor(station: DesktopStation?): TimeshiftSpool.Handle? {
        if (station == null || spoolHandle == null) return null
        return if (spoolStationKey == station.key()) spoolHandle else null
    }

    /**
     * Starts the rolling on-disk capture for a progressive stream. The spool
     * serves the -15 s rewind, "save part of the stream" and the
     * pre-recording; the window follows the time-shift setting, and a window
     * of one minute is kept when only the rewind is switched on.
     */
    private fun startSpoolIfNeeded(station: DesktopStation) {
        stopSpool()
        if (shutDown || station.isHls) return
        val minutes = when {
            settings.timeshiftMinutes > 0 -> settings.timeshiftMinutes
            settings.rewindEnabled -> 1
            else -> 0
        }
        if (minutes <= 0) return
        val dir = File(store.getDataDir(), "timeshift")
        spoolHandle = TimeshiftSpool.start(http, station.playbackUrl, dir, minutes,
            object : TimeshiftSpool.Listener {
                override fun onSpoolStarted(container: AudioContainer, contentType: String) {
                }

                override fun onSpoolStopped(message: String) {
                }
            })
        spoolStationKey = station.key()
    }

    private fun stopSpool() {
        try {
            spoolHandle?.stop()
        } catch (_: Throwable) {
        }
        spoolHandle = null
        spoolStationKey = ""
        cleanRewindSnapshot()
        behindLive = false
    }

    private fun cleanRewindSnapshot() {
        val snapshot = rewindSnapshotFile
        rewindSnapshotFile = null
        try {
            snapshot?.delete()
        } catch (_: Throwable) {
        }
    }

    /** True when the rewind is possible for the current station right now. */
    fun canRewind(): Boolean {
        if (behindLive) return true
        val station = currentStation ?: return false
        if (station.isHls || !settings.rewindEnabled) return false
        if (!_state.value.nowPlaying.isPlaying) return false
        val spool = spoolFor(station) ?: return false
        return TimeshiftSpool.bufferedMillis(spool) >= TimeshiftSpool.REWIND_MILLIS + 2_000L
    }

    /**
     * The single rewind control, exactly as on Android: a tap at the live
     * edge jumps 15 s into the past; a tap while behind live returns to the
     * live stream. The jump plays a frame-aligned snapshot of the time shift,
     * and when the snapshot runs out the listener returns to live by itself.
     */
    override fun rewindOrGoLive() {
        val station = currentStation ?: return
        if (behindLive) {
            goLive(station)
            return
        }
        if (!settings.rewindEnabled) return
        val spool = spoolFor(station) ?: return
        val buffered = TimeshiftSpool.bufferedMillis(spool)
        if (buffered < TimeshiftSpool.REWIND_MILLIS + 2_000L) {
            update { it.copy(statusMessage = "Not enough audio buffered to rewind yet") }
            return
        }
        val snapshotMillis = minOf(buffered, TimeshiftSpool.REWIND_RUNWAY_MILLIS)
        val dir = File(store.getDataDir(), "rewind")
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs()
        val baseName = "Rewind - ${station.name}"
        val snapshot = TimeshiftSpool.snapshot(spool, snapshotMillis, dir, baseName) ?: run {
            update { it.copy(statusMessage = "The rewind could not be prepared") }
            return
        }
        cleanRewindSnapshot()
        rewindSnapshotFile = snapshot
        val startSeconds = maxOf(0.0, (snapshotMillis - TimeshiftSpool.REWIND_MILLIS) / 1000.0)
        behindLive = true
        diagnostics.summary("Rewind", "rewind", mapOf(
            "action" to "behind_live", "snapshot_ms" to snapshotMillis.toString()
        ))
        // While listening to the past, no live metadata is published.
        icy.stopAsync()
        resetSrm(clearMetadata = false)
        val generation = activeGeneration
        val snapshotUri = fileUriOf(snapshot)
        vlcControl {
            if (generation != activeGeneration || !behindLive) return@vlcControl
            val ok = play(snapshotUri, generation, settings.volume, settings.muted, startSeconds)
            if (!ok) {
                behindLive = false
                cleanRewindSnapshot()
                goLive(station)
            }
        }
        update { s ->
            s.copy(
                nowPlaying = s.nowPlaying.copy(
                    playbackState = "Behind live (-15s)",
                    isPlaying = true,
                    isPaused = false,
                    behindLive = true,
                    metadataNote = "Listening 15 seconds in the past; tap the button again to go back to live."
                ),
                statusMessage = "Rewound 15 seconds"
            )
        }
    }

    /** Returns to the live stream after a rewind. */
    private fun goLive(station: DesktopStation) {
        behindLive = false
        diagnostics.summary("Rewind", "rewind", java.util.Collections.singletonMap("action", "go_live"))
        cleanRewindSnapshot()
        userPaused = false
        beginPlaybackHealthClock()
        val generation = activeGeneration
        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode == StationMetadataConfig.Mode.AUTOMATIC) {
            icy.start(station.playbackUrl, icyListenerFor(station, generation))
        }
        update { s ->
            s.copy(
                nowPlaying = s.nowPlaying.copy(
                    playbackState = "Connecting",
                    isPlaying = false,
                    isPaused = false,
                    behindLive = false,
                    metadataNote = ""
                ),
                statusMessage = "Back to live"
            )
        }
        vlcControl {
            if (generation == activeGeneration && currentStation?.key() == station.key()) {
                play(station.playbackUrl, generation, settings.volume, settings.muted)
            }
        }
    }

    /**
     * "Save part of the stream": copies the last minutes of the time shift
     * into the recordings folder. [minutes] of 0 saves everything buffered.
     */
    override fun saveTimeshiftClip(minutes: Int) {
        val station = currentStation
        val spool = spoolFor(station)
        if (station == null || spool == null || settings.timeshiftMinutes <= 0) {
            update { it.copy(recordingNote = "Rewind buffering is off") }
            return
        }
        val buffered = TimeshiftSpool.bufferedMillis(spool)
        val wantedMillis = if (minutes <= 0) buffered else minutes * 60_000L
        if (buffered < 30_000L || (minutes > 0 && wantedMillis > buffered)) {
            update {
                it.copy(
                    recordingNote = "Not enough audio is buffered yet",
                    statusMessage = "Not enough audio is buffered yet"
                )
            }
            return
        }
        val now = System.currentTimeMillis()
        val baseName = RecordingFileNaming.buildClipName(station.name, wantedMillis, now)
        val file = TimeshiftSpool.snapshot(spool, wantedMillis, store.getRecordingsDir(), baseName)
        if (file == null) {
            update {
                it.copy(
                    recordingNote = "The clip could not be saved",
                    statusMessage = "The clip could not be saved"
                )
            }
            return
        }
        val record = RecordingRecord().apply {
            id = UUID.randomUUID().toString()
            stationKey = station.key()
            stationName = station.name
            streamUrl = station.playbackUrl
            title = file.name
            fileName = file.name
            container = spool.container().getExtension().ifBlank { file.extension }
            startedAtMillis = now - buffered
            endedAtMillis = now
            sizeBytes = file.length()
            status = "RECORDED"
            detail = "Saved from the time shift buffer"
        }
        synchronized(dataLock) {
            recordings.add(record)
            store.saveRecordings(recordings)
        }
        update {
            it.copy(
                recordings = recordingsUi(),
                recordingNote = "Saved ${file.name}",
                statusMessage = "Saved ${file.name}"
            )
        }
    }

    private fun fileUriOf(file: File): String {
        val uri = file.toURI().toString()
        return if (uri.startsWith("file:/") && !uri.startsWith("file:///")) {
            "file:///" + uri.removePrefix("file:/")
        } else uri
    }

    // ------------------------------------------------------------- lyrics

    /**
     * Opens the lyrics sheet of the current track. The lookup runs through
     * the ported LRCLIB provider with its strict exact-match rule; while it
     * runs the sheet shows "Looking up the lyrics...".
     */
    override fun openLyrics() {
        val np = _state.value.nowPlaying
        val artist = np.artist.trim()
        val track = np.title.trim()
        if (artist.isBlank() || track.isBlank() || np.recordingPlayback) {
            update {
                it.copy(
                    lyrics = LyricsUi(open = true, note = "No lyrics were found for this track"),
                    statusMessage = "No track is playing"
                )
            }
            return
        }
        update {
            it.copy(lyrics = LyricsUi(
                open = true, artist = artist, track = track,
                loading = true, note = ""
            ))
        }
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { lyrics.fetch(artist, track, null) }
            } catch (_: Throwable) {
                null
            }
            update { s ->
                if (!s.lyrics.open || s.lyrics.artist != artist || s.lyrics.track != track) s
                else s.copy(lyrics = s.lyrics.copy(
                    loading = false,
                    text = result?.displayText() ?: "",
                    instrumental = result?.instrumental == true,
                    found = result != null,
                    note = when {
                        result == null -> "No lyrics were found for this track"
                        result.instrumental -> "This track is instrumental."
                        else -> ""
                    }
                ))
            }
        }
    }

    override fun closeLyrics() {
        update { it.copy(lyrics = it.lyrics.copy(open = false)) }
    }

    /**
     * Prefetches the lyrics of a new track into the repository cache when the
     * user has the lookup switched on, so the sheet opens instantly.
     */
    private fun prefetchLyrics(artist: String, track: String) {
        if (!settings.lyricsEnabled || artist.isBlank() || track.isBlank()) return
        val key = artist.trim() to track.trim()
        if (lyricsPrefetched == key) return
        lyricsPrefetched = key
        scope.launch {
            try {
                withContext(Dispatchers.IO) { lyrics.fetch(artist.trim(), track.trim(), null) }
            } catch (_: Throwable) {
            }
        }
    }

    private var lyricsPrefetched: Pair<String, String>? = null

    // ------------------------------------------------- statistics / log

    /** The in-app log: redacted, bounded, readable in the Diagnostics screen. */

    init {
        diagnostics.setLevel(net.programmierecke.radiodroid2.logging.DiagnosticsLog.Level.fromName(settings.logLevel))
    }

    /** Number of captured log lines (diagnostics). */
    fun diagnosticsSize(): Int = diagnostics.size()

    override fun openStatistics() {
        selectTab(AppTab.STATISTICS)
        update { it.copy(statistics = it.statistics.copy(loading = true, error = null)) }
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { directory.statistics() }
            } catch (_: Throwable) {
                null
            }
            if (result == null) {
                update { it.copy(statistics = it.statistics.copy(loading = false,
                    error = "Radio Browser is unreachable right now. Check your connection and try again.")) }
                return@launch
            }
            diagnostics.summary("Directory", "stats",
                java.util.Collections.singletonMap("mirror", result.mirror ?: ""))
            update {
                it.copy(statistics = StatisticsUi(
                    loading = false,
                    error = result.error,
                    mirror = result.mirror,
                    rows = result.rows.map { row -> StatisticUi(row[0], row[1]) }
                ))
            }
        }
    }

    override fun openDiagnostics() {
        selectTab(AppTab.DIAGNOSTICS)
        refreshDiagnostics()
    }

    override fun refreshDiagnostics() {
        update { s ->
            s.copy(diagnostics = s.diagnostics.copy(
                lines = diagnostics.snapshotNewestFirst(600).map { entry ->
                    DiagnosticsUi(entry.formatted(), entry.severity.name, entry.timestampMillis)
                }
            ))
        }
    }

    override fun clearDiagnostics() {
        diagnostics.clear()
        update { s -> s.copy(diagnostics = s.diagnostics.copy(lines = emptyList())) }
    }

    override fun shareDiagnostics() {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Save diagnostic log"
        chooser.fileFilter = FileNameExtensionFilter("Log file (*.txt)", "txt")
        chooser.selectedFile = File("radiodroid-log.txt")
        if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return
        var target = chooser.selectedFile ?: return
        if (!target.name.contains('.')) {
            target = target.parentFile?.let { File(it, target.name + ".txt") } ?: File(target.name + ".txt")
        }
        try {
            val combined = buildString {
                if (vlc.initializationDiagnostics.isNotBlank()) {
                    appendLine(vlc.initializationDiagnostics.trimEnd())
                    appendLine()
                }
                append(diagnostics.shareText())
            }
            target.writeText(combined)
            update { it.copy(statusMessage = "Diagnostic log saved to ${target.name}") }
        } catch (failure: Throwable) {
            update {
                it.copy(statusMessage = "Diagnostic log could not be saved: " +
                    (failure.message ?: failure.javaClass.simpleName))
            }
        }
    }

    private fun recordNativeInitDiagnostics(vlcOk: Boolean) {
        val severity = if (vlcOk) {
            net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.INFO
        } else {
            net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.ERROR
        }
        val text = vlc.initializationDiagnostics
        if (text.isNotBlank()) {
            text.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                diagnostics.log(severity, "AudioEngine", line)
            }
            if (vlcOk) {
                StartupLog.info("AudioEngine init (ok=true)\n$text")
            } else {
                StartupLog.error("AudioEngine init (ok=false)\n$text")
            }
        }
    }

    override fun setDiagnosticsLevel(level: String) {
        val parsed = net.programmierecke.radiodroid2.logging.DiagnosticsLog.Level.fromName(level)
        settings.logLevel = parsed.name.lowercase(Locale.ROOT)
        diagnostics.setLevel(parsed)
        scope.launch(Dispatchers.IO) { store.saveSettings(settings) }
        update { s -> s.copy(diagnostics = s.diagnostics.copy(level = parsed.name.lowercase(Locale.ROOT))) }
        refreshDiagnostics()
    }

    override fun clearArtworkCache() {
        scope.launch {
            val freed = withContext(Dispatchers.IO) {
                searcher.clearCache()
                artwork.clearCache()
            }
            val remaining = withContext(Dispatchers.IO) { artwork.cacheSizeBytes }
            update { s ->
                s.copy(
                    artworkCacheBytes = remaining,
                    statusMessage = "Artwork cache cleared (${formatBytesForStatus(freed)} freed)"
                )
            }
        }
    }

    private fun formatBytesForStatus(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun acceptMetadata(
        station: DesktopStation,
        result: MetadataPipeline.Result,
        artworkHint: String?,
        noteOverride: String? = null,
        programName: String = "",
        programHost: String = ""
    ) {
        // SRM_ONLY stations receive only their recognition results: the ICY
        // reader, the custom poller and the discovery poller are never started
        // for them, so nothing but publishSrmMatch() can arrive here.
        // While the listener sits behind live in a rewind snapshot, no live
        // metadata is published either - the titles would run ahead of the
        // audio the listener actually hears.
        if (behindLive) return
        val config = configs[station.key()]
        val metadata = result.metadata
        val hasSong = metadata.hasSong()
        val now = System.currentTimeMillis()
        val modeNote = noteOverride ?: ""
        val newEvent = result.newEvent

        update { s ->
            val previousKey = s.nowPlaying.stationKey
            val clearArtwork = newEvent || previousKey != station.key()
            s.copy(nowPlaying = s.nowPlaying.copy(
                stationKey = station.key(),
                stationName = station.name,
                title = if (hasSong) metadata.getDisplayTitle() else station.name,
                artist = if (hasSong) metadata.getDisplaySubtitle() else "",
                album = if (hasSong) metadata.getAlbum() else "",
                showName = programName,
                showHost = programHost,
                source = if (hasSong) metadata.getSource().name else "STREAM",
                freshness = if (hasSong) metadata.getFreshness().getShortName() else "unknown",
                rule = metadata.getRuleDescription(),
                metadataNote = modeNote,
                customActive = config?.usesCustomEndpoint() == true,
                artworkPath = if (clearArtwork) null else s.nowPlaying.artworkPath,
                artworkNote = if (clearArtwork) "Looking up artwork..." else s.nowPlaying.artworkNote
            ))
        }

        if (!newEvent) return

        diagnostics.summary("Metadata", "metadata", mapOf(
            "source" to metadata.getSource().name,
            "freshness" to metadata.getFreshness().name,
            "rule" to metadata.getRuleDescription(),
            "artist" to (if (hasSong) metadata.getSongArtist() else ""),
            "title" to (if (hasSong) metadata.getSongTitle() else "")
        ))

        val artist = if (hasSong) metadata.getSongArtist() else ""
        val title = if (hasSong) metadata.getSongTitle() else ""
        val album = if (hasSong) metadata.getAlbum() else ""

        recordingSession?.let { session ->
            if (session.record.stationKey == station.key() && hasSong
                && artist.isNotBlank() && title.isNotBlank() && !session.ownMetadataReader
            ) {
                synchronized(session.timeline) {
                    session.timeline.add(now - session.record.startedAtMillis + session.timelineOffsetMillis,
                        artist, title)
                }
            }
        }

        if (scrobblingAllowedFor(station.key())) {
            scrobbleEngine.onTrackChanged(
                artist,
                if (hasSong) TrackMetadataNormalizer.scrobbleTitle(metadata) else "",
                album,
                station.key(),
                now,
                now
            )
        }

        if (hasSong) {
            val entry = HistoryEntry(
                station.key(), station.name, artist, title, album,
                metadata.getSource().name, metadata.getRuleDescription(), now
            )
            synchronized(dataLock) {
                history.add(entry)
                while (history.size > 500) history.removeAt(0)
                store.saveHistory(history)
            }
            update { it.copy(history = historyUi()) }
            requestArtwork(station, artist, title, album, artworkHint, null)
            prefetchLyrics(artist, title)
        } else {
            requestArtwork(station, "", "", "", station.favicon, "station icon")
        }
    }

    /** Whether a station is allowed to publish plays to external scrobbling services. */
    private fun scrobblingAllowedFor(stationKey: String): Boolean {
        return StationMetadataConfig.scrobblingAllowed(configs[stationKey])
    }

    private fun requestArtwork(
        station: DesktopStation,
        artist: String,
        title: String,
        album: String,
        hintUrl: String?,
        hintNote: String?
    ) {
        val requestId = artworkCounter.incrementAndGet()
        val allowExternal = !settings.saveDataArtwork
        scope.launch {
            val pair = withContext(Dispatchers.IO) {
                var result: String? = null
                var source = ""
                if (!hintUrl.isNullOrBlank()) {
                    val path = if (allowExternal) artwork.fetchToCache(hintUrl) else artwork.getCachedPath(hintUrl)
                    if (path != null) {
                        result = path
                        source = hintNote ?: "provided artwork"
                    }
                }
                if (result == null && artist.isNotBlank() && title.isNotBlank()) {
                    val apiKey = DesktopBuildConfig.lastFmApiKey()
                    val preferLastFm = settings.useLastFmArtwork && apiKey.isNotBlank()
                    try {
                        val cover = searcher.findBestCover(artist, title, album, apiKey, preferLastFm, allowExternal)
                        val coverUrl = cover?.url.orEmpty()
                        if (coverUrl.isNotBlank() && !TrackMetadataSearcher.isPlaceholder(coverUrl)) {
                            val path = if (allowExternal) artwork.fetchToCache(coverUrl) else artwork.getCachedPath(coverUrl)
                            if (path != null) {
                                result = path
                                source = if (cover != null && cover.source.isNotBlank()) {
                                    "${cover.source} album art"
                                } else {
                                    "album art"
                                }
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }
                if (result == null && station.favicon.isNotBlank()) {
                    val path = if (allowExternal) artwork.fetchToCache(station.favicon) else artwork.getCachedPath(station.favicon)
                    if (path != null) {
                        result = path
                        source = "station logo"
                    }
                }
                Pair(result, source)
            }
            if (requestId != artworkCounter.get()) return@launch
            val path = pair.first
            val cacheBytes = artwork.cacheSizeBytes
            val note = when {
                path != null && pair.second.isNotBlank() -> "Artwork: ${pair.second}"
                path != null -> "Artwork cached"
                !allowExternal && artist.isNotBlank() -> "Save Data enabled (using cached artwork only)"
                artist.isNotBlank() -> "No album artwork found (station logo fallback)"
                else -> "No station artwork available"
            }
            update { s ->
                val base = s.copy(artworkCacheBytes = cacheBytes)
                if (base.nowPlaying.stationKey != station.key()) base
                else base.copy(nowPlaying = base.nowPlaying.copy(artworkPath = path, artworkNote = note))
            }
        }
    }

    private fun updatePlaybackState(state: String, playing: Boolean, paused: Boolean, clearError: Boolean = false) {
        update { s ->
            s.copy(nowPlaying = s.nowPlaying.copy(
                playbackState = state,
                isPlaying = playing,
                isPaused = paused,
                error = if (clearError) null else s.nowPlaying.error,
                reconnectAttempt = if (playing) 0 else s.nowPlaying.reconnectAttempt
            ))
        }
    }

    private fun handleFailure(generation: Long, message: String) {
        if (generation != activeGeneration) return
        if (failureHandledGeneration == generation) return
        failureHandledGeneration = generation
        if (!desiredPlaying || userPaused) return
        val station = currentStation
        if (station == null) {
            if (archivePlayback != null || recordingPlaybackFile != null) {
                failFinitePlayback(message)
            }
            return
        }
        val now = System.currentTimeMillis()
        silenceScrobbleOutput(now)
        reconnectController.onAudioInterrupted()
        stallDetector.onPlaybackPaused()
        val network = isNetworkAvailable()
        val decision = reconnectController.onStreamFailure(network)
        when (decision) {
            ReconnectController.Decision.IGNORE -> {
            }
            ReconnectController.Decision.WAIT_FOR_NETWORK -> {
                scheduleReconnect(station, 5000L, "Waiting for network...", message)
            }
            ReconnectController.Decision.RECONNECT,
            ReconnectController.Decision.RETRY_PERIODIC -> {
                val delayMs = maxOf(500L, reconnectController.getDelayMillis())
                val seconds = (delayMs + 999L) / 1000L
                val label = "Reconnecting in ${seconds}s..."
                scheduleReconnect(station, delayMs, label, message)
            }
        }
    }

    private fun scheduleReconnect(station: DesktopStation, delayMs: Long, label: String, message: String) {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val endAt = System.currentTimeMillis() + delayMs
            var publishedLabel = ""
            while (true) {
                if (shutDown || !desiredPlaying || userPaused) return@launch
                if (currentStation?.key() != station.key()) return@launch
                val remainingMs = endAt - System.currentTimeMillis()
                if (remainingMs <= 0L) break
                val currentLabel = if (label.startsWith("Reconnecting in")) {
                    val seconds = (remainingMs + 999L) / 1000L
                    "Reconnecting in ${seconds}s..."
                } else {
                    label
                }
                if (currentLabel != publishedLabel) {
                    publishedLabel = currentLabel
                    val attempt = reconnectController.getAttempt()
                    update { s ->
                        s.copy(nowPlaying = s.nowPlaying.copy(
                            playbackState = currentLabel,
                            error = message,
                            isPlaying = false,
                            isPaused = false,
                            reconnectAttempt = attempt
                        ))
                    }
                }
                delay(minOf(500L, remainingMs))
            }
            if (shutDown || !desiredPlaying || userPaused) return@launch
            if (currentStation?.key() != station.key()) return@launch
            update { s ->
                s.copy(nowPlaying = s.nowPlaying.copy(
                    playbackState = "Reconnecting...",
                    error = message,
                    isPlaying = false,
                    isPaused = false,
                    reconnectAttempt = reconnectController.getAttempt()
                ))
            }
            startAttempt(station)
        }
    }

    private fun isNetworkAvailable(): Boolean {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isUp && !iface.isLoopback) {
                    val addresses = iface.inetAddresses
                    while (addresses.hasMoreElements()) {
                        if (!addresses.nextElement().isLoopbackAddress) return true
                    }
                }
            }
            false
        } catch (_: Throwable) {
            true
        }
    }

    private fun startTicker() {
        scope.launch {
            while (isActive && !shutDown) {
                delay(1000L)
                try {
                    val now = System.currentTimeMillis()
                    tickTimers(now)
                    val station = currentStation
                    if (desiredPlaying && station != null && !userPaused) {
                        // Reconcile UI state with libVLC's real media state when
                        // an event was missed or reordered (Playing -> Buffering).
                        val observed = vlc.observedState()
                        if (observed == VlcAudioPlayer.VlcState.PLAYING
                            && !_state.value.nowPlaying.isPlaying
                            && !_state.value.nowPlaying.isPaused
                        ) {
                            if (playbackStartedAt == 0L) playbackStartedAt = now
                            updatePlaybackState("Playing", true, false, clearError = true)
                        }
                        scrobbleEngine.tick(now)
                        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
                        if (mode == StationMetadataConfig.Mode.AUTOMATIC && now >= discoveryActiveUntil) {
                            // libVLC's own meta title is only a fallback for
                            // streams without ICY metadata. On many stations it
                            // reports the URL basename ("stream"), which must
                            // never overwrite the real ICY title or reset the
                            // scrobble timer.
                            val icyExhausted = icyUnavailable
                            val noIcyAfterGrace = lastIcyActivityAt == 0L
                                && now - attemptStartedAt > 8_000L
                            if (icyExhausted || noIcyAfterGrace) {
                                val vlcTitle = try {
                                    vlc.readVlcTitle()
                                } catch (_: Throwable) {
                                    ""
                                }
                                if (vlcTitle.isNotBlank() && vlcTitle != lastFedRawTitle
                                    && !isGenericStreamTitle(vlcTitle, station)
                                ) {
                                    lastFedRawTitle = vlcTitle
                                    update { s -> s.copy(nowPlaying = s.nowPlaying.copy(streamTitle = vlcTitle)) }
                                    feedStreamTitle(station, vlcTitle)
                                }
                            }
                        }
                    }
                    if (desiredPlaying && !userPaused) {
                        samplePlaybackHealth(now)
                        val vlcObservedPlaying = vlc.observedState() == VlcAudioPlayer.VlcState.PLAYING
                        if (_state.value.nowPlaying.isPlaying && vlcObservedPlaying && !behindLive
                            && stallDetector.isStalled(now)
                        ) {
                            stallDetector.onPlaybackPaused()
                            if (station != null) {
                                handleFailure(activeGeneration, "The stream went silent")
                            } else if (archivePlayback != null || recordingPlaybackFile != null) {
                                failFinitePlayback("The playback went silent")
                            }
                        }
                    }
                    if (desiredPlaying && !userPaused && playbackStartupTimedOut(
                            _state.value.nowPlaying.playbackState,
                            attemptStartedAt,
                            playbackStartedAt,
                            now
                        )
                    ) {
                        if (station != null) {
                            handleFailure(activeGeneration, "The stream did not start")
                        } else if (archivePlayback != null || recordingPlaybackFile != null) {
                            failFinitePlayback("The server did not start the playback")
                        }
                    }
                    val listened = scrobbleEngine.getListenedSeconds()
                    val minimum = settings.minimumListeningSeconds
                    if (shouldPublishListenedSeconds(
                            _state.value.nowPlaying.listenedSeconds,
                            listened,
                            minimum
                        ) || _state.value.nowPlaying.minimumSeconds != minimum
                    ) {
                        update { s ->
                            s.copy(nowPlaying = s.nowPlaying.copy(
                                listenedSeconds = listened,
                                minimumSeconds = minimum
                            ))
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // A tick must never kill the timer.
                }
            }
        }
    }

    override fun togglePlayPause() {
        val station = currentStation
        val nowPlaying = _state.value.nowPlaying
        if (station == null && !nowPlaying.recordingPlayback && !nowPlaying.archivePlayback) return
        val now = System.currentTimeMillis()
        if (nowPlaying.isPlaying) {
            userPaused = true
            reconnectController.onUserPaused()
            stallDetector.onPlaybackPaused()
            vlcControlExecutor.execute {
                try {
                    vlc.setPaused(true)
                } catch (_: Throwable) {
                }
            }
            silenceScrobbleOutput(now)
            updatePlaybackState("Paused", false, true)
        } else if (nowPlaying.isPaused) {
            userPaused = false
            reconnectController.onUserResumed()
            stallDetector.onPlaybackResumed(now)
            vlcControlExecutor.execute {
                try {
                    vlc.setPaused(false)
                } catch (_: Throwable) {
                }
            }
            updatePlaybackState("Playing", true, false)
        } else if (station != null && (nowPlaying.stationKey == null || nowPlaying.playbackState == "Stopped"
                    || (!nowPlaying.isPlaying && !nowPlaying.isPaused && !desiredPlaying))) {
            selectStation(station.key())
        } else if (nowPlaying.archivePlayback && !desiredPlaying) {
            nowPlaying.stationKey?.removePrefix("archive:")?.takeIf { it.isNotBlank() }?.let {
                playArchiveEpisode(it)
            }
        }
    }

    override fun stopPlayback() {
        desiredPlaying = false
        userPaused = false
        sleepTimerEndsAt = 0L
        recordingPlaybackFile = null
        stopArchivePlayback()
        if (recordingSession?.scheduleUid == -1) stopRecording()
        reconnectJob?.cancel()
        reconnectJob = null
        customJob?.cancel()
        customJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryActiveUntil = 0L
        discoveryEntryId = ""
        icy.stopAsync()
        vlcControl { this.stop() }
        stopSpool()
        resetSrm(clearMetadata = true)
        activeGeneration = generationCounter.incrementAndGet()
        failureHandledGeneration = -1L
        currentStation = null
        lastFedRawTitle = ""
        reconnectController.onUserStopped()
        silenceScrobbleOutput(System.currentTimeMillis())
        scrobbleEngine.reset()
        pipeline.reset()
        update {
            it.copy(
                nowPlaying = NowPlayingUi(
                    playbackState = "Stopped",
                    minimumSeconds = settings.minimumListeningSeconds
                ),
                sleepTimerRemainingSeconds = 0
            )
        }
    }

    override fun reconnect() {
        val station = currentStation
        if (station == null) return
        if (!desiredPlaying) {
            selectStation(station.key())
            return
        }
        reconnectJob?.cancel()
        reconnectJob = null
        customJob?.cancel()
        customJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryActiveUntil = 0L
        discoveryEntryId = ""
        icy.stopAsync()
        vlcControl { this.stop() }
        userPaused = false
        reconnectController.onManualReconnectRequested()
        lastFedRawTitle = ""
        update { s ->
            s.copy(nowPlaying = s.nowPlaying.copy(
                playbackState = "Reconnecting...",
                error = null,
                isPlaying = false,
                isPaused = false,
                reconnectAttempt = 0
            ))
        }
        startAttempt(station)
    }

    // -------------------------------------------------------------- directory

    override fun selectTab(tab: AppTab) {
        update { it.copy(tab = tab) }
        if (tab == AppTab.SEARCH) {
            browse(BrowseKind.SEARCH)
        } else if (tab == AppTab.STATIONS && _state.value.stations.isEmpty()) {
            browse(_state.value.browseKind)
        }
    }

    private var lastNetworkReport: StationCatalogManager.CatalogReport? = null

    override fun selectNetwork(networkId: String?) {
        val report = lastNetworkReport ?: return
        val stations = if (networkId.isNullOrBlank()) {
            report.allStations
        } else {
            report.collections.firstOrNull { it.id == networkId }?.stations ?: report.allStations
        }
        val desktopStations = stations.map { catalogToDesktopStation(it) }
        desktopStations.forEach { catalog[it.key()] = it }
        update {
            it.copy(
                selectedNetworkId = networkId,
                stations = desktopStations.map { s -> stationToUi(s) }
            )
        }
    }

    override fun browse(kind: BrowseKind) {
        if (kind == BrowseKind.LOCAL) {
            searchJob?.cancel()
            searchJob = null
            browseJob?.cancel()
            browseJob = null
            val local = localStationsUi()
            update {
                it.copy(
                    browseKind = kind,
                    stationsLoading = false,
                    stationsError = null,
                    stationsMirror = null,
                    stationsFromCache = false,
                    stations = local
                )
            }
            return
        }
        if (kind == BrowseKind.NETWORKS) {
            update {
                it.copy(
                    browseKind = kind,
                    stationsLoading = true,
                    stationsError = null
                )
            }
            searchJob?.cancel()
            searchJob = null
            browseJob?.cancel()
            browseJob = scope.launch {
                val manager = StationCatalogManager.getShared(
                    File(System.getProperty("java.io.tmpdir"), "radiodroid-desktop-catalogs")
                )
                val report = withContext(Dispatchers.IO) { manager.loadAll(http, false) }
                if (!scope.isActive) return@launch
                lastNetworkReport = report
                val collectionUis = report.collections.map {
                    NetworkCollectionUi(it.id, it.name, it.size())
                }
                val selectedId = _state.value.selectedNetworkId
                val activeList = if (selectedId.isNullOrBlank()) {
                    report.allStations
                } else {
                    report.collections.firstOrNull { it.id == selectedId }?.stations ?: report.allStations
                }
                val desktopStations = activeList.map { catalogToDesktopStation(it) }
                desktopStations.forEach { catalog[it.key()] = it }
                update {
                    it.copy(
                        stationsLoading = false,
                        stationsError = if (desktopStations.isEmpty()) "No radio network catalogs could be loaded." else null,
                        stations = desktopStations.map { s -> stationToUi(s) },
                        networkCollections = collectionUis,
                        stationsMirror = "Radio Networks (${report.collections.size} collections · ${report.allStations.size} stations)",
                        stationsFromCache = false
                    )
                }
            }
            return
        }
        if (kind == BrowseKind.FOR_YOU) {
            update {
                it.copy(
                    browseKind = kind,
                    stationsLoading = true,
                    stationsError = null,
                    discoveryHiddenCount = dismissedDiscoveryKeys.size
                )
            }
            searchJob?.cancel()
            searchJob = null
            browseJob?.cancel()
            browseJob = scope.launch {
                loadForYouStations()
            }
            return
        }
        val query = if (kind == BrowseKind.SEARCH) _state.value.searchQuery else ""
        update {
            it.copy(
                browseKind = kind,
                stationsLoading = true,
                stationsError = null
            )
        }
        searchJob?.cancel()
        searchJob = null
        browseJob?.cancel()
        browseJob = scope.launch {
            loadStations(kind, query)
        }
    }

    private fun localStationsUi(): List<StationUi> {
        val local = LinkedHashMap<String, DesktopStation>()
        synchronized(favoriteKeys) {
            for (key in favoriteKeys) catalog[key]?.let { local[it.key()] = it }
        }
        synchronized(dataLock) {
            for (station in importedStations) local[station.key()] = station
        }
        return local.values.sortedBy { it.name.lowercase() }.map { stationToUi(it) }
    }

    override fun search(query: String) {
        update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            val kind = if (_state.value.browseKind == BrowseKind.SEARCH) BrowseKind.FOR_YOU
            else _state.value.browseKind
            browse(kind)
            return
        }
        update { it.copy(browseKind = BrowseKind.SEARCH, stationsLoading = true, stationsError = null) }
        searchJob = scope.launch {
            delay(450L)
            browseJob?.cancel()
            loadStations(BrowseKind.SEARCH, query)
        }
    }

    private suspend fun loadStations(kind: BrowseKind, query: String) {
        val result = try {
            withContext(Dispatchers.IO) { directory.browse(kind.toWire(), query) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (!scope.isActive) return
        val baseStations = if (result != null && result.error == null) result.stations else emptyList()
        if (kind != BrowseKind.SEARCH) {
            if (result == null) {
                update { it.copy(stationsLoading = false, stationsError = "Radio Browser could not be reached.") }
                return
            }
            if (result.error != null) {
                update {
                    it.copy(
                        stationsLoading = false,
                        stationsError = result.error,
                        stationsMirror = result.mirror,
                        stationsFromCache = result.fromCache,
                        stations = if (result.stations.isEmpty()) it.stations
                        else result.stations.map { s -> stationToUi(s) }
                    )
                }
                return
            }
        }
        val combinedStations = if (kind == BrowseKind.SEARCH && query.isNotBlank()) {
            val manager = StationCatalogManager.getShared(
                File(System.getProperty("java.io.tmpdir"), "radiodroid-desktop-catalogs")
            )
            val extra = try {
                withContext(Dispatchers.IO) {
                    manager.search(http, CatalogSearchQuery.freeText(query, 2000), true)
                }
            } catch (_: Throwable) {
                emptyList()
            }
            val merged = LinkedHashMap<String, DesktopStation>()
            for (s in baseStations) {
                merged[CatalogDeduplicator.canonicalStreamUrl(s.url).ifEmpty { s.key() }] = s
            }
            for (cat in extra) {
                val key = CatalogDeduplicator.canonicalStreamUrl(cat.streamUrl)
                if (key.isNotEmpty() && !merged.containsKey(key)) {
                    merged[key] = catalogToDesktopStation(cat)
                }
            }
            merged.values.toList()
        } else {
            baseStations
        }
        combinedStations.forEach { catalog[it.key()] = it }
        update {
            it.copy(
                stationsLoading = false,
                stationsError = if (combinedStations.isEmpty() && result?.error != null) result.error else null,
                stations = combinedStations.map { s -> stationToUi(s) },
                stationsMirror = result?.mirror ?: "Radio Networks",
                stationsFromCache = result?.fromCache ?: false
            )
        }
    }

    private fun catalogToDesktopStation(cat: CatalogStation): DesktopStation {
        val obj = org.json.JSONObject()
            .put("stationuuid", cat.id)
            .put("name", cat.name)
            .put("url", cat.streamUrl)
            .put("url_resolved", cat.streamUrl)
            .put("homepage", cat.homePageUrl)
            .put("favicon", cat.iconUrl)
            .put("tags", cat.tags)
            .put("country", cat.country)
            .put("countrycode", cat.countryCode)
            .put("language", cat.language)
            .put("codec", cat.codec)
            .put("bitrate", cat.bitrate)
            .put("lastcheckok", 1)
            .put("hls", if (cat.hls) 1 else 0)
        return DesktopStation.fromJson(obj)
    }

    private fun BrowseKind.toWire(): RadioBrowserClient.BrowseMode = when (this) {
        BrowseKind.FOR_YOU, BrowseKind.NETWORKS, BrowseKind.LOCAL, BrowseKind.TOP_CLICK -> RadioBrowserClient.BrowseMode.TOP_CLICK
        BrowseKind.TOP_VOTE -> RadioBrowserClient.BrowseMode.TOP_VOTE
        BrowseKind.CHANGED_LATELY -> RadioBrowserClient.BrowseMode.CHANGED_LATELY
        BrowseKind.TRENDING -> RadioBrowserClient.BrowseMode.TRENDING
        BrowseKind.SEARCH -> RadioBrowserClient.BrowseMode.SEARCH
    }

    private fun loadDismissedDiscoveryKeys() {
        try {
            if (!dismissedDiscoveryFile.isFile) return
            val arr = org.json.JSONArray(dismissedDiscoveryFile.readText(Charsets.UTF_8))
            synchronized(dismissedDiscoveryKeys) {
                dismissedDiscoveryKeys.clear()
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i, "").trim()
                    if (id.isNotEmpty()) dismissedDiscoveryKeys.add(id)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveDismissedDiscoveryKeys() {
        try {
            val arr = org.json.JSONArray()
            synchronized(dismissedDiscoveryKeys) {
                for (id in dismissedDiscoveryKeys) arr.put(id)
            }
            dismissedDiscoveryFile.parentFile?.mkdirs()
            dismissedDiscoveryFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    override fun dismissDiscoveryStation(key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) return
        dismissedDiscoveryKeys.add(clean)
        saveDismissedDiscoveryKeys()
        update {
            it.copy(
                stations = it.stations.filterNot { s -> s.key == clean },
                discoveryHiddenCount = dismissedDiscoveryKeys.size,
                statusMessage = "Hidden from For You"
            )
        }
    }

    override fun resetDismissedDiscovery() {
        dismissedDiscoveryKeys.clear()
        saveDismissedDiscoveryKeys()
        update { it.copy(discoveryHiddenCount = 0) }
        if (_state.value.browseKind == BrowseKind.FOR_YOU) {
            browse(BrowseKind.FOR_YOU)
        }
    }

    private suspend fun loadForYouStations() {
        val favStations = ArrayList<DiscoveryStation>()
        synchronized(favoriteKeys) {
            for (key in favoriteKeys) {
                catalog[key]?.let { favStations.add(toDiscoveryStation(it)) }
            }
        }
        val historyStations = ArrayList<DiscoveryStation>()
        val seenHistoryKeys = HashSet<String>()
        for (entry in _state.value.history) {
            if (seenHistoryKeys.add(entry.stationKey)) {
                catalog[entry.stationKey]?.let { historyStations.add(toDiscoveryStation(it)) }
            }
        }
        val archiveNames = synchronized(dataLock) {
            archiveShows.map { "${it.source} ${it.station} ${it.showTitle}" }
        }
        val dismissedSnapshot = synchronized(dismissedDiscoveryKeys) { HashSet<String>(dismissedDiscoveryKeys) }

        val profile = TasteProfile.build(
            favStations,
            historyStations,
            TasteProfile.inferArchiveHintTags(archiveNames),
            dismissedSnapshot,
            emptySet()
        )
        val tagsToQuery = DiscoveryRecommender.queryTagsFor(profile, 4)

        val byKey = LinkedHashMap<String, DesktopStation>()
        val candidateModels = ArrayList<DiscoveryStation>()
        var lastMirror: String? = null
        var anyFromCache = false
        var anySuccess = false

        for (tag in tagsToQuery) {
            val result = try {
                withContext(Dispatchers.IO) { directory.browse(RadioBrowserClient.BrowseMode.TAG, tag) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                null
            }
            if (result != null && result.error == null) {
                anySuccess = true
                if (!result.mirror.isNullOrBlank()) lastMirror = result.mirror
                if (result.fromCache) anyFromCache = true
                for (st in result.stations) {
                    val k = st.key()
                    if (!byKey.containsKey(k)) {
                        byKey[k] = st
                        catalog[k] = st
                        candidateModels.add(toDiscoveryStation(st))
                    }
                }
            }
        }

        if (candidateModels.size < 20) {
            val fallback = try {
                withContext(Dispatchers.IO) { directory.browse(RadioBrowserClient.BrowseMode.TOP_VOTE, "") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                null
            }
            if (fallback != null && fallback.error == null) {
                anySuccess = true
                if (!fallback.mirror.isNullOrBlank()) lastMirror = fallback.mirror
                if (fallback.fromCache) anyFromCache = true
                for (st in fallback.stations) {
                    val k = st.key()
                    if (!byKey.containsKey(k)) {
                        byKey[k] = st
                        catalog[k] = st
                        candidateModels.add(toDiscoveryStation(st))
                    }
                }
            }
        }

        if (!scope.isActive) return
        if (!anySuccess && candidateModels.isEmpty()) {
            update { it.copy(stationsLoading = false, stationsError = "Radio Browser could not be reached.") }
            return
        }

        val ranked = DiscoveryRecommender.rank(profile, candidateModels, 60)
        val uiList = ranked.mapNotNull { rec ->
            val st = byKey[rec.station.id] ?: return@mapNotNull null
            stationToUi(st).copy(recommendationReason = rec.reason)
        }
        val summary = if (profile.isColdStart()) {
            "Popular picks to get started. Star or play stations to personalize this feed."
        } else {
            val topLabels = profile.topTags(4).joinToString(", ") { DiscoveryRecommender.capitalizeTag(it.term) }
            "Based on your listening: $topLabels"
        }

        update {
            it.copy(
                stationsLoading = false,
                stationsError = null,
                stations = uiList,
                stationsMirror = lastMirror,
                stationsFromCache = anyFromCache,
                discoverySummary = summary,
                discoveryHiddenCount = dismissedDiscoveryKeys.size
            )
        }
    }

    private fun toDiscoveryStation(st: DesktopStation): DiscoveryStation = DiscoveryStation(
        st.key(),
        st.name,
        st.tags,
        st.language,
        st.countryCode,
        st.codec,
        st.bitrate,
        st.votes,
        st.clickCount,
        0,
        st.isLastCheckOk,
        st.homepage
    )

    override fun toggleFavorite(key: String) {
        val removed = favoriteKeys.remove(key)
        if (removed) {
            lastRemovedFavorite = catalog[key]
        } else {
            val station = catalog[key] ?: return
            favoriteKeys.add(key)
            lastRemovedFavorite = null
        }
        val list = synchronized(favoriteKeys) { favoriteKeys.mapNotNull { catalog[it] } }
        store.saveFavorites(list)
        update {
            it.copy(
                favorites = favoriteStationsUi(),
                favoriteKeys = favoriteKeys.toSet(),
                canUndoFavorite = lastRemovedFavorite != null,
                folders = foldersUi()
            )
        }
    }

    override fun restoreLastRemovedFavorite() {
        val station = lastRemovedFavorite ?: return
        catalog[station.key()] = station
        favoriteKeys.add(station.key())
        lastRemovedFavorite = null
        store.saveFavorites(favoriteKeys.mapNotNull { catalog[it] })
        update {
            it.copy(
                favorites = favoriteStationsUi(),
                favoriteKeys = favoriteKeys.toSet(),
                canUndoFavorite = false,
                folders = foldersUi(),
                statusMessage = "Restored ${station.name}"
            )
        }
    }

    // ---------------------------------------------------------------- settings

    override fun setVolume(volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        val s = settings
        // A drag emits one event per pixel. Native writes are coalesced on a
        // worker so the Compose thread is never serialized behind libVLC's
        // audio-output lock, while the first and final positions still apply.
        nativeVolumeUpdates.submit(clamped)
        if (s.volume == clamped) return
        s.volume = clamped
        update { it.copy(volume = clamped) }
        volumeSaveJob?.cancel()
        volumeSaveJob = scope.launch(Dispatchers.IO) {
            delay(250L)
            store.saveSettings(s)
        }
    }

    override fun setMuted(muted: Boolean) {
        val s = settings
        if (s.muted == muted) return
        s.muted = muted
        vlcControl { setMuted(muted) }
        update { it.copy(muted = muted) }
        scope.launch(Dispatchers.IO) { store.saveSettings(s) }
    }

    /** Persists how the window close button behaves: ask, minimize or quit. */
    fun setCloseAction(action: String) {
        val normalized = normalizeCloseAction(action)
        if (settings.closeAction == normalized) return
        settings.closeAction = normalized
        update { it.copy(settings = settingsUi()) }
        scope.launch(Dispatchers.IO) { store.saveSettings(settings) }
    }

    private fun normalizeCloseAction(action: String): String {
        return if (action == "minimize" || action == "quit") action else "ask"
    }

    override fun updateSettings(settingsUi: SettingsUi) {
        val s = settings
        val discoveryChanged = s.scrobbleRadioEnabled != settingsUi.scrobbleRadioEnabled
        val srmChanged = s.srmEnabled != settingsUi.srmEnabled
        s.darkTheme = settingsUi.darkTheme
        s.lastFmEnabled = settingsUi.lastFmEnabled
        s.listenBrainzEnabled = settingsUi.listenBrainzEnabled
        s.useLastFmArtwork = settingsUi.useLastFmArtwork
        s.saveDataArtwork = settingsUi.saveDataArtwork
        s.preferredQuality = settingsUi.preferredQuality
        s.scrobbleRadioEnabled = settingsUi.scrobbleRadioEnabled
        s.srmEnabled = settingsUi.srmEnabled
        s.rewindEnabled = settingsUi.rewindEnabled
        s.rewindInMiniPlayer = settingsUi.rewindInMiniPlayer
        s.timeshiftMinutes = settingsUi.timeshiftMinutes.coerceIn(0, 30)
        s.prerecordSeconds = settingsUi.prerecordSeconds.coerceIn(0, 600)
        if (settingsUi.recordNameFormat.isNotBlank()) s.recordNameFormat = settingsUi.recordNameFormat
        s.equalizerEnabled = settingsUi.equalizerEnabled
        s.equalizerLevels = settingsUi.equalizerLevels
        s.equalizerPreamp = settingsUi.equalizerPreamp.coerceIn(-1500, 1500)
        s.lyricsEnabled = settingsUi.lyricsEnabled
        s.minimumListeningSeconds = settingsUi.minimumListeningSeconds.coerceIn(1, 3600)
        s.closeAction = normalizeCloseAction(settingsUi.closeAction)
        scope.launch(Dispatchers.IO) { store.saveSettings(s) }
        reconfigureScrobble()
        val equalizerBands = net.programmierecke.radiodroid2.equalizer.EqualizerBandLevels
            .decode(s.equalizerLevels).toList()
        vlcControl {
            setEqualizerSignal(s.equalizerEnabled, s.equalizerPreamp, equalizerBands)
        }
        // A changed time-shift window takes effect on the next station start;
        // a switched-off buffer stops the capture of the current station.
        if (s.timeshiftMinutes <= 0 && !s.rewindEnabled) {
            val station = currentStation
            if (station != null && spoolFor(station) != null) stopSpool()
        }
        if (srmChanged) {
            // The SRM ticker starts or stops the recognition listener on its
            // next tick; a disabled setting also clears SRM metadata.
            if (!settingsUi.srmEnabled) resetSrm(clearMetadata = true)
            val station = currentStation
            if (station != null) {
                val note = when {
                    configs[station.key()]?.isRecognitionOnly() != true -> ""
                    vlc.srmEngineAvailable && settingsUi.srmEnabled ->
                        StationMetadataConfig.desktopRecognitionNote()
                    vlc.srmEngineAvailable ->
                        StationMetadataConfig.desktopRecognitionNote() +
                            " Turn on Identify songs in Settings > Metadata."
                    else -> StationMetadataConfig.desktopUnavailableNote()
                }
                if (note.isNotBlank()) {
                    update { st ->
                        if (st.nowPlaying.stationKey == station.key()) {
                            st.copy(nowPlaying = st.nowPlaying.copy(metadataNote = note))
                        } else st
                    }
                }
            }
        }
        if (discoveryChanged) {
            val station = currentStation
            if (station != null && desiredPlaying && !userPaused) {
                val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
                if (mode == StationMetadataConfig.Mode.AUTOMATIC) reconfigureMetadataSource(station)
            }
        }
        val listened = scrobbleEngine.getListenedSeconds()
        update {
            it.copy(
                settings = settingsUi(),
                nowPlaying = it.nowPlaying.copy(
                    listenedSeconds = listened,
                    minimumSeconds = s.minimumListeningSeconds
                )
            )
        }
    }

    // -------------------------------------------------------------- scrobbling

    private fun scrobbleConfig(): ScrobbleEngine.Config {
        return ScrobbleEngine.Config(
            settings.lastFmEnabled,
            DesktopBuildConfig.lastFmApiKey(),
            DesktopBuildConfig.lastFmApiSecret(),
            credentials.lastFmSessionKey,
            credentials.lastFmUsername,
            settings.listenBrainzEnabled,
            credentials.listenBrainzToken,
            credentials.listenBrainzUsername,
            settings.minimumListeningSeconds,
            DesktopBuildConfig.lastFmApiBaseOverride(),
            DesktopBuildConfig.listenBrainzApiBaseOverride()
        )
    }

    /** Diagnostic line for the live verification harness (no stream URLs). */
    fun audioDiagnostics(): String = vlc.diagnostic()

    private fun reconfigureScrobble() {
        try {
            scrobbleEngine.configure(scrobbleConfig())
        } catch (_: Throwable) {
        }
    }

    override fun connectLastFm(username: String, password: String) {
        val user = username.trim()
        if (user.isEmpty() || password.isEmpty()) {
            iconNoteLfm = "Enter your Last.fm username and password."
            update { it.copy(auth = authUi()) }
            return
        }
        val apiKey = DesktopBuildConfig.lastFmApiKey()
        val apiSecret = DesktopBuildConfig.lastFmApiSecret()
        if (apiKey.isBlank() || apiSecret.isBlank()) {
            iconNoteLfm = "Last.fm sign-in is unavailable in this build."
            update { it.copy(auth = authUi()) }
            return
        }
        authBusy = true
        iconNoteLfm = "Signing in to Last.fm..."
        update { it.copy(auth = authUi()) }
        scope.launch {
            val base = DesktopBuildConfig.lastFmApiBaseOverride()
            val session = try {
                withContext(Dispatchers.IO) {
                    val client = if (base.isBlank()) LfmApiClient(http, apiKey, apiSecret)
                    else LfmApiClient(http, apiKey, apiSecret, base)
                    client.getMobileSession(user, password)
                }
            } catch (_: Throwable) {
                null
            }
            authBusy = false
            if (session.isNullOrBlank()) {
                iconNoteLfm = "Last.fm login failed. Check your username and password and try again."
                update { it.copy(auth = authUi()) }
                return@launch
            }
            credentials = credentials.copy(lastFmSessionKey = session, lastFmUsername = user)
            vault.save(credentials)
            settings.lastFmUsername = user
            settings.lastFmEnabled = true
            store.saveSettings(settings)
            iconNoteLfm = "Connected. Last.fm scrobbling is enabled."
            iconNoteLb = ""
            reconfigureScrobble()
            update {
                it.copy(
                    auth = authUi(),
                    settings = settingsUi(),
                    statusMessage = "Connected to Last.fm as $user"
                )
            }
        }
    }

    override fun disconnectLastFm() {
        credentials = credentials.copy(lastFmSessionKey = "", lastFmUsername = "")
        vault.save(credentials)
        settings.lastFmEnabled = false
        settings.lastFmUsername = ""
        store.saveSettings(settings)
        iconNoteLfm = ""
        reconfigureScrobble()
        update {
            it.copy(
                auth = authUi(),
                settings = settingsUi(),
                statusMessage = "Disconnected from Last.fm"
            )
        }
    }

    override fun connectListenBrainz(username: String, token: String) {
        if (token.isBlank()) {
            iconNoteLb = "Enter a ListenBrainz user token."
            update { it.copy(auth = authUi()) }
            return
        }
        authBusy = true
        iconNoteLb = "Validating token..."
        update { it.copy(auth = authUi()) }
        scope.launch {
            val base = DesktopBuildConfig.listenBrainzApiBaseOverride()
            val result = try {
                withContext(Dispatchers.IO) {
                    val lbHttp = http.newBuilder()
                        .connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .callTimeout(45, TimeUnit.SECONDS)
                        .build()
                    val client = if (base.isBlank()) ListenBrainzApiClient(lbHttp, token)
                    else ListenBrainzApiClient(lbHttp, token, base)
                    client.validateTokenDetailed()
                }
            } catch (t: Throwable) {
                ListenBrainzApiClient.ValidationResult(false, "", t.message ?: "Could not reach ListenBrainz.")
            }
            authBusy = false
            if (!result.valid) {
                iconNoteLb = result.errorMessage.ifBlank { "ListenBrainz rejected the token or was unreachable." }
                update { it.copy(auth = authUi()) }
                return@launch
            }
            val user = username.trim().ifBlank { result.username }
            credentials = credentials.copy(listenBrainzToken = token.trim(), listenBrainzUsername = user)
            vault.save(credentials)
            settings.listenBrainzUsername = user
            settings.listenBrainzEnabled = true
            store.saveSettings(settings)
            iconNoteLb = "Token validated. ListenBrainz submitting is enabled."
            iconNoteLfm = ""
            reconfigureScrobble()
            update {
                it.copy(
                    auth = authUi(),
                    settings = settingsUi(),
                    statusMessage = "Connected to ListenBrainz"
                )
            }
        }
    }

    override fun disconnectListenBrainz() {
        credentials = credentials.copy(listenBrainzToken = "", listenBrainzUsername = "")
        vault.save(credentials)
        settings.listenBrainzEnabled = false
        settings.listenBrainzUsername = ""
        store.saveSettings(settings)
        iconNoteLb = ""
        reconfigureScrobble()
        update {
            it.copy(
                auth = authUi(),
                settings = settingsUi(),
                statusMessage = "Disconnected from ListenBrainz"
            )
        }
    }

    // ------------------------------------------------------ history / metadata

    override fun clearHistory() {
        synchronized(dataLock) {
            history.clear()
            store.saveHistory(history)
        }
        update { it.copy(history = emptyList()) }
    }

    override fun clearScrobbles() {
        synchronized(dataLock) {
            scrobbles.clear()
            store.saveScrobbles(scrobbles)
        }
        update { it.copy(scrobbles = emptyList()) }
    }

    override fun openMetadataEditor(key: String) {
        val station = catalog[key]
            ?: synchronized(dataLock) { store.loadFavorites().firstOrNull { it.key() == key } }
        val config = configs[key] ?: StationMetadataConfig.DEFAULT
        update {
            it.copy(customMetadata = CustomMetadataUi(
                open = true,
                stationKey = key,
                stationName = station?.name ?: "",
                mode = config.mode.name,
                format = config.format.name,
                url = config.url,
                artist = config.artist,
                title = config.title,
                album = config.album,
                artwork = config.artwork,
                timestamp = config.timestamp,
                refreshSeconds = config.refreshSeconds,
                maxAgeSeconds = config.maxAgeSeconds,
                scrobbleEnabled = config.scrobbleEnabled,
                trackFormat = config.trackFormat.name,
                trackSeparator = config.trackSeparator,
                stripText = config.stripText,
                sampleRawTitle = if (_state.value.nowPlaying.stationKey == key) {
                    _state.value.nowPlaying.streamTitle
                } else "",
                configured = configs.containsKey(key),
                note = if (configs.containsKey(key)) "" else "No custom song-information link is saved for this station yet."
            ))
        }
    }

    override fun closeMetadataEditor() {
        update { it.copy(customMetadata = it.customMetadata.copy(open = false)) }
    }

    override fun saveCustomMetadata(metadata: CustomMetadataUi) {
        val mode = try {
            StationMetadataConfig.Mode.valueOf(metadata.mode.trim().uppercase())
        } catch (_: Throwable) {
            update { it.copy(customMetadata = metadata.copy(note = "Unknown mode")) }
            return
        }
        if (!StationMetadataConfig.desktopAvailable(mode, vlc.srmEngineAvailable)) {
            update {
                it.copy(customMetadata = metadata.copy(
                    mode = mode.name,
                    note = StationMetadataConfig.desktopUnavailableNote()
                ))
            }
            return
        }
        val format = try {
            StationMetadataConfig.Format.valueOf(metadata.format.trim().uppercase())
        } catch (_: Throwable) {
            update { it.copy(customMetadata = metadata.copy(note = "Unknown format")) }
            return
        }
        if (mode == StationMetadataConfig.Mode.CUSTOM && metadata.url.isBlank()) {
            update { it.copy(customMetadata = metadata.copy(note = "A custom song-information link is required.")) }
            return
        }
        val trackFmt = try {
            TrackFormatRule.Format.valueOf(metadata.trackFormat.trim().uppercase())
        } catch (_: Throwable) {
            TrackFormatRule.Format.AUTO
        }
        val config = try {
            StationMetadataConfig(
                mode, format, metadata.url, metadata.artist, metadata.title,
                metadata.album, metadata.artwork, metadata.timestamp,
                metadata.refreshSeconds, metadata.maxAgeSeconds, metadata.scrobbleEnabled,
                trackFmt, metadata.trackSeparator, metadata.stripText
            )
        } catch (failure: IllegalArgumentException) {
            update { it.copy(customMetadata = metadata.copy(note = "The song information settings are not valid.")) }
            return
        }
        configs[metadata.stationKey] = config
        store.saveCustomConfigs(configs)
        update {
            it.copy(
                customMetadata = metadata.copy(open = false, configured = true),
                statusMessage = "Song information settings saved"
            )
        }
        val station = currentStation
        if (station != null && station.key() == metadata.stationKey) {
            if (!metadata.scrobbleEnabled) {
                scrobbleEngine.reset()
            }
            reconfigureMetadataSource(station)
            val liveRaw = _state.value.nowPlaying.streamTitle
            if (liveRaw.isNotBlank()) {
                lastFedRawTitle = ""
                feedStreamTitle(station, liveRaw)
            }
        }
    }

    override fun removeCustomMetadata(stationKey: String) {
        configs.remove(stationKey)
        store.saveCustomConfigs(configs)
        update {
            it.copy(
                customMetadata = it.customMetadata.copy(open = false, configured = false),
                statusMessage = "Song information settings removed"
            )
        }
        val station = currentStation
        if (station != null && station.key() == stationKey) {
            reconfigureMetadataSource(station)
        }
    }

    override fun refreshMetadata() {
        val station = currentStation ?: return
        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (!StationMetadataConfig.desktopAvailable(mode, vlc.srmEngineAvailable)) {
            update {
                it.copy(
                    nowPlaying = it.nowPlaying.copy(
                        metadataNote = StationMetadataConfig.desktopUnavailableNote()
                    ),
                    statusMessage = "Song identification is not available on this device"
                )
            }
            return
        }
        lastFedRawTitle = ""
        if (mode == StationMetadataConfig.Mode.CUSTOM) {
            startCustomPoller(station, mode)
        } else {
            reconfigureMetadataSource(station)
            vlcControl {
                val vlcTitle = try {
                    readVlcTitle()
                } catch (_: Throwable) {
                    ""
                }
                if (vlcTitle.isNotBlank() && mode == StationMetadataConfig.Mode.AUTOMATIC) {
                    lastFedRawTitle = vlcTitle
                    feedStreamTitle(station, vlcTitle)
                }
            }
        }
        update { it.copy(statusMessage = "Refreshing song information...") }
    }

    /**
     * Restarts only the metadata sources of the current station (ICY reader,
     * custom endpoint poller, ScrobbleRadio discovery poller) without
     * touching libVLC playback. SRM_ONLY starts nothing and clears any
     * channel/stream metadata.
     */
    private fun reconfigureMetadataSource(station: DesktopStation) {
        customJob?.cancel()
        customJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryActiveUntil = 0L
        discoveryEntryId = ""
        icy.stopAsync()
        lastFedRawTitle = ""
        val config = configs[station.key()]
        val mode = config?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        val usesStream = config == null || config.usesStreamMetadata()
        val usesCustom = config?.usesCustomEndpoint() == true
        val recognitionOnly = config?.isRecognitionOnly() == true
        val generation = activeGeneration
        if (desiredPlaying && !userPaused && generation != 0L) {
            if (usesStream) {
                icy.start(station.playbackUrl, icyListenerFor(station, generation))
                startDiscoveryPoller(station)
            } else if (usesCustom) {
                startCustomPoller(station, mode)
            }
        }
        val note = when {
            recognitionOnly && vlc.srmEngineAvailable && settings.srmEnabled ->
                StationMetadataConfig.desktopRecognitionNote()
            recognitionOnly && vlc.srmEngineAvailable ->
                StationMetadataConfig.desktopRecognitionNote() +
                    " Turn on Identify songs in Settings > Metadata."
            recognitionOnly -> StationMetadataConfig.desktopUnavailableNote()
            else -> ""
        }
        update { s ->
            if (s.nowPlaying.stationKey != station.key()) s
            else s.copy(nowPlaying = s.nowPlaying.copy(
                metadataNote = note,
                customActive = usesCustom,
                streamTitle = if (usesStream) s.nowPlaying.streamTitle else "",
                source = if (recognitionOnly) "" else s.nowPlaying.source,
                freshness = if (recognitionOnly) "" else s.nowPlaying.freshness,
                rule = if (recognitionOnly) "" else s.nowPlaying.rule,
                artist = if (recognitionOnly) "" else s.nowPlaying.artist,
                album = if (recognitionOnly) "" else s.nowPlaying.album,
                title = if (recognitionOnly) station.name else s.nowPlaying.title
            ))
        }
    }

    override fun setNowPlayingExpanded(expanded: Boolean) {
        update { it.copy(nowPlayingExpanded = expanded) }
    }

    override fun setMiniPlayerOpen(open: Boolean) {
        update { it.copy(miniPlayerOpen = open) }
    }

    /** Called by the JVM shell after tray / global media-key setup. */
    fun setPlatformIntegration(note: String) {
        update { it.copy(platformNote = note) }
    }

    /** Next/previous favourite for media keys and menu actions. */
    fun playRelativeFavorite(offset: Int) {
        val favorites = synchronized(favoriteKeys) {
            favoriteKeys.mapNotNull { catalog[it] }
        }
        if (favorites.isEmpty()) return
        val index = favorites.indexOfFirst { it.key() == currentStation?.key() }
        val target = when {
            index < 0 -> favorites[if (offset >= 0) 0 else favorites.size - 1]
            else -> favorites[Math.floorMod(index + offset, favorites.size)]
        }
        selectStation(target.key())
    }

    override fun clearStatus() {
        update { it.copy(statusMessage = null) }
    }

    // ------------------------------------------------- backup interchange

    override fun exportBackup() {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Export RadioDroid backup"
        chooser.fileFilter = FileNameExtensionFilter("RadioDroid portable backup (*.rdbackup, *.json)", "rdbackup", "json")
        chooser.selectedFile = File("RadioDroid-backup.rdbackup")
        if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return
        var target = chooser.selectedFile ?: return
        if (!target.name.contains('.')) {
            target = target.parentFile?.let { File(it, target.name + ".rdbackup") } ?: File(target.name + ".rdbackup")
        }
        try {
            val message = exportBackupTo(target)
            update { it.copy(backupNote = message, statusMessage = message) }
        } catch (failure: Throwable) {
            diagnostics.log(net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.WARN,
                "Backup", "Backup export failed: $failure")
            val message = "The backup could not be exported. Check the destination and try again."
            update { it.copy(backupNote = message, statusMessage = message) }
        }
    }

    override fun importBackup() {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Import RadioDroid backup or settings"
        chooser.fileFilter = FileNameExtensionFilter("RadioDroid backup or settings (*.rdbackup, *.json)", "rdbackup", "json")
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return
        val source = chooser.selectedFile ?: return
        try {
            val message = importBackupFrom(source)
            update { it.copy(backupNote = message, statusMessage = "Backup imported from ${source.name}") }
        } catch (failure: Throwable) {
            diagnostics.log(net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.WARN,
                "Backup", "Backup import failed: $failure")
            val message = "The backup could not be imported. Check the file and try again."
            update { it.copy(backupNote = message, statusMessage = message) }
        }
    }

    /** Writes an Android-compatible portable backup; testable without a file dialog. */
    fun exportBackupTo(file: File): String {
        val favoriteSnapshot = synchronized(favoriteKeys) {
            favoriteKeys.mapNotNull { catalog[it] }
        }
        val historySnapshot = synchronized(dataLock) { ArrayList(history) }
        val configSnapshot = synchronized(configs) { LinkedHashMap(configs) }
        val settingsSnapshot = DesktopSettings.fromJson(settings.toJson())
        val folderSnapshot = synchronized(foldersLock) { ArrayList(folders) }
        val assignmentSnapshot = synchronized(foldersLock) { LinkedHashMap(folderAssignments) }
        val importedSnapshot = synchronized(dataLock) { ArrayList(importedStations) }
        val scheduleSnapshot = synchronized(dataLock) { schedules.map { ScheduledRecording.fromJson(it.toJson()) } }
        val alarmSnapshot = synchronized(dataLock) { alarms.map { DesktopAlarm.fromJson(it.toJson()) } }
        val bytes = PortableBackupInterchange.exportBackupZip(
            PortableBackupInterchange.ExportContent(
                favoriteSnapshot, historySnapshot, configSnapshot, settingsSnapshot,
                folderSnapshot, assignmentSnapshot, importedSnapshot, scheduleSnapshot, alarmSnapshot
            )
        )
        file.absoluteFile.parentFile?.mkdirs()
        Files.write(file.toPath(), bytes)
        return "Exported ${favoriteSnapshot.size} favorites, ${historySnapshot.size} history entries, " +
            "${configSnapshot.size} song information settings, ${folderSnapshot.size} folders and ${scheduleSnapshot.size} schedules to ${file.name}"
    }

    /** Imports a `.rdbackup` zip, raw backup.json or settings-only JSON; testable without a dialog. */
    fun importBackupFrom(file: File): String {
        val result = PortableBackupInterchange.parse(Files.readAllBytes(file.toPath()))
        return applyImportedBackup(result, file.name)
    }

    private fun applyImportedBackup(result: PortableBackupInterchange.ImportResult, fileName: String): String {
        var addedFavorites = 0
        var addedImported = 0
        var addedHistory = 0
        var addedConfigs = 0
        var addedFolders = 0
        var addedSchedules = 0
        var addedAlarms = 0
        synchronized(favoriteKeys) {
            val existingKeys = favoriteKeys.map { it.lowercase() }.toMutableSet()
            val existingStreams = favoriteKeys.mapNotNull {
                catalog[it]?.getPlaybackUrl()?.trim()?.lowercase()
            }.toMutableSet()
            for (station in result.favorites) {
                val key = station.key()
                val lower = key.lowercase()
                val stream = station.getPlaybackUrl().trim().lowercase()
                if (lower.isBlank() || lower in existingKeys) continue
                if (stream.isNotBlank() && stream in existingStreams) continue
                catalog[key] = station
                favoriteKeys.add(key)
                existingKeys.add(lower)
                if (stream.isNotBlank()) existingStreams.add(stream)
                addedFavorites++
            }
            if (addedFavorites > 0) {
                store.saveFavorites(favoriteKeys.mapNotNull { catalog[it] })
            }
        }
        synchronized(dataLock) {
            val existing = HashSet<String>()
            for (entry in history) existing.add(historyIdentity(entry))
            for (entry in result.history) {
                if (entry.title.isBlank() && entry.artist.isBlank()) continue
                if (existing.add(historyIdentity(entry))) {
                    history.add(entry)
                    addedHistory++
                }
            }
            while (history.size > 500) history.removeAt(0)
            if (addedHistory > 0) store.saveHistory(history)
        }
        synchronized(configs) {
            for ((key, config) in result.customConfigs) {
                if (key.isBlank()) continue
                configs[key] = config
                addedConfigs++
            }
            if (addedConfigs > 0) store.saveCustomConfigs(configs)
        }
        synchronized(dataLock) {
            val existingKeys = importedStations.map { it.key().lowercase() }.toMutableSet()
            val existingStreams = importedStations.map { it.playbackUrl.trim().lowercase() }.toMutableSet()
            for (station in result.importedStations) {
                val key = station.key().lowercase()
                val stream = station.playbackUrl.trim().lowercase()
                if (key.isBlank() || key in existingKeys || (stream.isNotBlank() && stream in existingStreams)) continue
                importedStations.add(station)
                importedKeys.add(station.key())
                catalog[station.key()] = station
                existingKeys.add(key)
                if (stream.isNotBlank()) existingStreams.add(stream)
                addedImported++
            }
            if (addedImported > 0) store.saveImportedStations(importedStations)

            var uidCursor = (schedules.maxOfOrNull { it.uid } ?: 0) + 1
            for (incoming in result.schedules) {
                if (!incoming.isUsable()) continue
                val duplicate = schedules.any {
                    it.stationUuid == incoming.stationUuid && it.streamUrl == incoming.streamUrl &&
                        it.kind == incoming.kind && it.startMinuteOfDay == incoming.startMinuteOfDay &&
                        it.daysOfWeek == incoming.daysOfWeek && it.oneTimeAt == incoming.oneTimeAt &&
                        it.title == incoming.title
                }
                if (duplicate) continue
                incoming.uid = uidCursor++
                incoming.inProgress = false
                schedules.add(incoming)
                addedSchedules++
            }
            if (addedSchedules > 0) store.saveSchedules(schedules)

            var idCursor = (alarms.maxOfOrNull { it.id } ?: 0) + 1
            for (incoming in result.alarms) {
                if (incoming.stationKey.isBlank() && incoming.streamUrl.isBlank()) continue
                if (alarms.any {
                        it.stationKey == incoming.stationKey && it.streamUrl == incoming.streamUrl &&
                            it.hour == incoming.hour && it.minute == incoming.minute &&
                            it.repeating == incoming.repeating && it.weekDays == incoming.weekDays
                    }) continue
                incoming.id = idCursor++
                alarms.add(incoming)
                if (catalog[incoming.stationKey] == null && incoming.stationKey.isNotBlank()) {
                    catalog[incoming.stationKey] = DesktopStation.fromJson(JSONObject()
                        .put("stationuuid", incoming.stationKey)
                        .put("name", incoming.stationName.ifBlank { incoming.stationKey })
                        .put("url", incoming.streamUrl)
                        .put("url_resolved", incoming.streamUrl))
                }
                addedAlarms++
            }
            if (addedAlarms > 0) store.saveAlarms(alarms)
        }
        synchronized(foldersLock) {
            val knownIds = folders.map { it.id }.toMutableSet()
            for (incoming in result.folders) {
                if (knownIds.add(incoming.id)) {
                    folders.add(incoming)
                    addedFolders++
                }
            }
            if (addedFolders > 0) store.saveFolders(folders)
            var assignmentsChanged = false
            for ((stationKey, folderId) in result.folderAssignments) {
                if (folderId.isNotBlank() && knownIds.contains(folderId) && folderAssignments[stationKey] != folderId) {
                    folderAssignments[stationKey] = folderId
                    assignmentsChanged = true
                }
            }
            if (assignmentsChanged) store.saveFolderAssignments(folderAssignments)
        }

        val patch = result.settings
        val s = settings
        var triedEnableWithoutAccount = false
        patch.darkTheme?.let { s.darkTheme = it }
        patch.useLastFmArtwork?.let { s.useLastFmArtwork = it }
        patch.scrobbleRadioEnabled?.let { s.scrobbleRadioEnabled = it }
        patch.minimumListeningSeconds?.let { s.minimumListeningSeconds = it.coerceIn(1, 3600) }
        patch.volume?.let {
            s.volume = it.coerceIn(0, 100)
            vlcControl { setVolume(s.volume) }
        }
        patch.muted?.let {
            s.muted = it
            vlcControl { setMuted(s.muted) }
        }
        patch.lastFmEnabled?.let { wanted ->
            if (wanted && credentials.lastFmSessionKey.isBlank()) triedEnableWithoutAccount = true
            s.lastFmEnabled = wanted && credentials.lastFmSessionKey.isNotBlank()
        }
        patch.listenBrainzEnabled?.let { wanted ->
            if (wanted && credentials.listenBrainzToken.isBlank()) triedEnableWithoutAccount = true
            s.listenBrainzEnabled = wanted && credentials.listenBrainzToken.isNotBlank()
        }
        if (result.settingsImported > 0) {
            store.saveSettings(s)
            reconfigureScrobble()
        }

        val current = currentStation
        if (current != null && result.customConfigs.containsKey(current.key()) && desiredPlaying && !userPaused) {
            reconfigureMetadataSource(current)
        }

        val notes = ArrayList<String>()
        if (triedEnableWithoutAccount) {
            notes.add("Scrobbling stayed off because no account is connected on this device.")
        }
        for (note in result.notes) if (note.isNotBlank() && !notes.contains(note)) notes.add(note)
        val summary = buildString {
            append("Imported $addedFavorites favorites, $addedImported imported stations, $addedHistory history entries, ")
            append("$addedConfigs song information settings, $addedFolders folders, $addedSchedules schedules, ")
            append("$addedAlarms alarms and ${result.settingsImported} settings from $fileName")
            if (notes.isNotEmpty()) {
                append(". ")
                append(notes.joinToString(" "))
            }
        }
        update {
            it.copy(
                favorites = favoriteStationsUi(),
                favoriteKeys = synchronized(favoriteKeys) { favoriteKeys.toSet() },
                importedStations = importedStationsUi(),
                folders = foldersUi(),
                folderAssignments = synchronized(foldersLock) { LinkedHashMap(folderAssignments) },
                schedules = schedulesUi(),
                alarms = alarmsUi(),
                history = historyUi(),
                settings = settingsUi(),
                volume = settings.volume,
                muted = settings.muted,
                nowPlaying = it.nowPlaying.copy(
                    minimumSeconds = settings.minimumListeningSeconds,
                    listenedSeconds = scrobbleEngine.getListenedSeconds()
                ),
                backupNote = summary
            )
        }
        return summary
    }

    private fun historyIdentity(entry: HistoryEntry): String =
        entry.stationId + "\u001f" + entry.artist + "\u001f" + entry.title + "\u001f" + entry.startedAtMillis

    /** Number of validated bundled ScrobbleRadio connectors (diagnostics). */
    fun scrobbleRadioConnectorCount(): Int = scrobbleRadio.connectorCount()

    /** The stream URL of a station in the catalogue (harness use; never logged). */
    fun streamUrlOf(key: String): String = catalog[key]?.playbackUrl ?: ""

    /** Last ScrobbleRadio connector decision (diagnostics; no secrets/URLs). */
    fun discoveryDiagnostic(): String = discoveryDiagnostic

    // ------------------------------------------------- folders / favorites

    private fun foldersUi(): List<FolderUi> {
        synchronized(foldersLock) {
            val assignments = HashMap(folderAssignments)
            fun depthOf(folder: FavoriteFolder): Int {
                var depth = 0
                var parent = folder.parentId
                val seen = HashSet<String>()
                while (parent != null && seen.add(parent)) {
                    depth++
                    parent = folders.firstOrNull { it.id == parent }?.parentId
                }
                return depth
            }
            return folders.sortedWith(compareBy({ depthOf(it) }, { it.sortOrder }, { it.name.lowercase() }))
                .map { folder ->
                    val count = assignments.values.count {
                        FolderManager.isInBranch(folders, it, folder.id)
                    }
                    FolderUi(
                        id = folder.id,
                        name = folder.name,
                        parentId = folder.parentId,
                        path = FolderManager.path(folders, folder.id),
                        depth = depthOf(folder),
                        stationCount = count
                    )
                }
        }
    }

    override fun selectFolder(folderId: String?) {
        update { it.copy(selectedFolderId = folderId, tab = AppTab.FAVORITES) }
    }

    override fun createFolder(name: String, parentId: String?) {
        synchronized(foldersLock) {
            val created = FolderManager.create(folders, name, parentId)
            if (created == null) {
                update { it.copy(statusMessage = "Enter a folder name") }
                return
            }
            store.saveFolders(folders)
        }
        update { it.copy(folders = foldersUi(), statusMessage = "Folder created") }
    }

    override fun renameFolder(id: String, name: String) {
        synchronized(foldersLock) {
            if (!FolderManager.rename(folders, id, name)) {
                update { it.copy(statusMessage = "Enter a folder name") }
                return
            }
            store.saveFolders(folders)
        }
        update { it.copy(folders = foldersUi(), statusMessage = "Folder renamed") }
    }

    override fun deleteFolder(id: String) {
        synchronized(foldersLock) {
            if (!FolderManager.delete(folders, folderAssignments, id)) return
            store.saveFolders(folders)
            store.saveFolderAssignments(folderAssignments)
        }
        update {
            it.copy(
                folders = foldersUi(),
                folderAssignments = synchronized(foldersLock) { LinkedHashMap(folderAssignments) },
                selectedFolderId = if (it.selectedFolderId == id) null else it.selectedFolderId,
                statusMessage = "Folder deleted; stations kept"
            )
        }
    }

    override fun moveStationToFolder(stationKey: String, folderId: String?) {
        synchronized(foldersLock) {
            if (folderId != null && folders.none { it.id == folderId }) return
            FolderManager.assign(folderAssignments, stationKey, folderId)
            store.saveFolderAssignments(folderAssignments)
        }
        val folderName = synchronized(foldersLock) {
            folderId?.let { FolderManager.path(folders, it).ifBlank { "folder" } }
        }
        update {
            it.copy(
                folders = foldersUi(),
                folderAssignments = synchronized(foldersLock) { LinkedHashMap(folderAssignments) },
                statusMessage = if (folderId == null) "Moved to top level" else "Moved to $folderName"
            )
        }
    }

    // --------------------------------------------------------- auto folders

    override fun previewOrganization(axis: AutoFolderAxis): List<FolderProposal> {
        val facts = when (axis) {
            AutoFolderAxis.GENRE -> AutoFolders.Axis.GENRE
            AutoFolderAxis.LOCATION -> AutoFolders.Axis.LOCATION
            AutoFolderAxis.LANGUAGE -> AutoFolders.Axis.LANGUAGE
        }
        val unfiled = synchronized(foldersLock) {
            favoriteStationsUi().filter { folderAssignments[it.key] == null }
        }
        return AutoFolders.plan(
            unfiled.map { AutoFolders.Favourite(it.key, it.tags, it.country, it.language) }, facts
        ).map { FolderProposal(it.name, it.uuids.toList()) }
    }

    override fun applyOrganization(proposals: List<FolderProposal>) {
        val favoriteKeys = favoriteStationsUi().mapTo(HashSet()) { it.key }
        synchronized(foldersLock) {
            val created = LinkedHashMap<String, String>()
            val assigned = LinkedHashMap<String, String>()
            val roots = folders.filter { it.parentId == null }.groupBy { AutoFolders.nameKey(it.name) }
                .mapValuesTo(HashMap()) { it.value.first() }
            for (proposal in proposals) {
                val eligible = proposal.stationKeys.filter { it in favoriteKeys && folderAssignments[it] == null }
                if (eligible.isEmpty()) continue
                val key = AutoFolders.nameKey(proposal.name)
                val target = roots[key] ?: (FolderManager.create(folders, proposal.name, null) ?: continue).also {
                    created[it.id] = it.name
                    roots[key] = it
                }
                for (station in eligible) {
                    FolderManager.assign(folderAssignments, station, target.id)
                    assigned[station] = target.id
                }
            }
            if (assigned.isEmpty()) {
                update { it.copy(statusMessage = "No reviewed stations are still unfiled") }
                return
            }
            store.saveFolders(folders)
            store.saveFolderAssignments(folderAssignments)
            lastOrganization = FolderOrganization(created, assigned)
            update {
                it.copy(
                    folders = foldersUi(),
                    folderAssignments = LinkedHashMap(folderAssignments),
                    canUndoOrganization = true,
                    statusMessage = if (assigned.size == 1) "Organized 1 station" else "Organized ${assigned.size} stations"
                )
            }
        }
    }

    override fun undoOrganization() {
        synchronized(foldersLock) {
            val previous = lastOrganization ?: return
            for ((station, assignedFolder) in previous.assigned) {
                if (folderAssignments[station] == assignedFolder) {
                    FolderManager.assign(folderAssignments, station, null)
                }
            }
            for ((id, name) in previous.created) {
                if (folders.any { it.id == id && it.parentId == null && it.name == name } &&
                    folders.none { it.parentId == id } && id !in folderAssignments.values
                ) {
                    FolderManager.delete(folders, folderAssignments, id)
                }
            }
            store.saveFolders(folders)
            store.saveFolderAssignments(folderAssignments)
            lastOrganization = null
            update {
                it.copy(
                    folders = foldersUi(),
                    folderAssignments = LinkedHashMap(folderAssignments),
                    selectedFolderId = it.selectedFolderId?.takeIf { id -> folders.any { folder -> folder.id == id } },
                    canUndoOrganization = false,
                    statusMessage = "Organization undone"
                )
            }
        }
    }

    // --------------------------------------------------------- recording

    private fun recordingsUi(): List<RecordingUi> {
        val dir = store.getRecordingsDir()
        val playingName = recordingPlaybackFile?.name
        val np = _state.value.nowPlaying
        synchronized(dataLock) {
            return recordings.asReversed().map { record ->
                val file = if (record.fileName.isNotBlank()) File(dir, record.fileName) else null
                val exists = file != null && file.isFile && file.length() > 0L
                val timeline = ArrayList<TimelineUi>()
                if (record.sidecarName.isNotBlank()) {
                    val sidecar = File(dir, record.sidecarName)
                    if (sidecar.isFile) {
                        try {
                            val entries = CueSheetReader.read(sidecar.readText()).entries
                            for (entry in entries) {
                                val text = if (entry.artist.isBlank()) entry.title
                                else "${entry.artist} - ${entry.title}"
                                timeline.add(TimelineUi(entry.offsetMillis, entry.artist, entry.title,
                                    RecordingTimeline.formatTheTime(entry.offsetMillis) + "  " + text))
                            }
                        } catch (_: Throwable) {
                        }
                    }
                }
                RecordingUi(
                    id = record.id,
                    stationKey = record.stationKey,
                    stationName = record.stationName,
                    title = record.title,
                    fileName = record.fileName,
                    container = record.container,
                    startedAtMillis = record.startedAtMillis,
                    endedAtMillis = record.endedAtMillis,
                    sizeBytes = if (exists) file!!.length() else record.sizeBytes,
                    status = record.status,
                    detail = if (record.detail.isBlank()) "" else RecordingUserMessage.of(record.detail),
                    exists = exists,
                    timeline = timeline,
                    playing = exists && np.recordingPlayback && playingName == record.fileName
                )
            }
        }
    }

    override fun startRecording(title: String) {
        beginRecording(currentStation, title, -1, 0L, manual = true)
    }

    private fun beginRecording(station: DesktopStation?, programTitle: String, scheduleUid: Int,
                               stopAtMillis: Long, manual: Boolean): Boolean {
        if (station == null) {
            update { it.copy(statusMessage = "Play a station before recording", recordingNote = "No station playing") }
            return false
        }
        if (recordingSession != null) {
            update { it.copy(statusMessage = "A recording is already running", recordingNote = "A recording is already running") }
            return false
        }
        val now = System.currentTimeMillis()
        val np = _state.value.nowPlaying
        val artist = if (np.stationKey == station.key()) np.artist else ""
        val song = if (np.stationKey == station.key()) np.title else ""
        // RadioDroid's naming chain: a named programme first, then the
        // station-reported artist and track, otherwise the format of the
        // settings with the running number.
        val baseName = when {
            programTitle.isNotBlank() ->
                RecordingFileNaming.buildNameOfAProgram(programTitle, artist, song, now)
            artist.isNotBlank() && song.isNotBlank() ->
                RecordingFileNaming.buildName(station.name, artist, song, now)
            else -> {
                settings.recordNum += 1
                scope.launch(Dispatchers.IO) { store.saveSettings(settings) }
                RecordingFileNaming.buildNameFromTemplate(
                    settings.recordNameFormat, station.name, artist, song, now, settings.recordNum)
            }
        }
        // Pre recording: the seconds before the start of the recording that
        // are written into the file. It needs the time shift, exactly as
        // Android needs the rewind ring buffer.
        var prerecordMillis = 0L
        var prefixBytes: ByteArray? = null
        if (settings.prerecordSeconds > 0) {
            val spool = spoolFor(station)
            if (spool != null) {
                prefixBytes = TimeshiftSpool.tailBytes(spool, settings.prerecordSeconds * 1000L)
                if (prefixBytes != null) prerecordMillis = settings.prerecordSeconds * 1000L
            }
        }
        val record = RecordingRecord().apply {
            id = UUID.randomUUID().toString()
            stationKey = station.key()
            stationName = station.name
            streamUrl = station.playbackUrl
            title = baseName
            // The file's audio starts prerecordMillis earlier; the timeline
            // offsets carry that shift so the cue sheet matches the file.
            startedAtMillis = now
            status = "RECORDING"
            detail = if (prerecordMillis > 0L)
                "Recording... (includes ${settings.prerecordSeconds}s of pre recording)"
            else "Recording..."
        }
        val timeline = RecordingTimeline()
        if (manual && artist.isNotBlank() && song.isNotBlank()) {
            timeline.add(0L, artist, song)
        }
        val session = RecordingSession(record, timeline, station, scheduleUid, programTitle, stopAtMillis,
            ownMetadataReader = !manual, timelineOffsetMillis = prerecordMillis)
        diagnostics.summary("Recording", "recording_start", mapOf(
            "station" to station.name,
            "kind" to if (station.isHls) "hls" else "progressive",
            "schedule" to (if (scheduleUid >= 0) scheduleUid.toString() else "manual"),
            "prerecord_ms" to prerecordMillis.toString()
        ))
        synchronized(dataLock) { recordings.add(record) }
        recordingSession = session
        mappingSaveRecordings()
        update {
            it.copy(
                recordingActive = true,
                recordingStationName = station.name,
                recordingTitle = baseName,
                recordingStartedAtMillis = now,
                recordingBytes = 0L,
                recordingElapsedSeconds = 0,
                recordingNote = "Starting recorder...",
                recordings = recordingsUi(),
                statusMessage = "Recording ${station.name}"
            )
        }
        val onTarget: (File, AudioContainer, String) -> Unit = { audioFile, container, _ ->
            synchronized(dataLock) {
                record.fileName = audioFile.name
                record.sidecarName = RecordingSideCar.fileNameFor(audioFile.name)
                record.container = container.extension
                if (scheduleUid >= 0) {
                    schedules.firstOrNull { it.uid == scheduleUid }?.let {
                        it.lastRecordingName = audioFile.name
                        store.saveSchedules(schedules)
                    }
                }
                store.saveRecordings(recordings)
            }
            update {
                it.copy(
                    recordingTitle = audioFile.name,
                    recordingNote = "Recording ${container.extension.uppercase(Locale.ROOT)}...",
                    recordings = recordingsUi()
                )
            }
        }
        val onProgress: (Long) -> Unit = { bytesWritten ->
            if (recordingSession === session) {
                update { it.copy(recordingBytes = bytesWritten) }
            }
        }
        val onFinished: (Boolean, Long, String) -> Unit = { complete, bytes, message ->
            finishRecording(session, complete, bytes, message)
        }
        if (station.isHls) {
            // HLS: follow the media playlist and concatenate the segments.
            val listener = object : HlsStreamRecorder.Listener {
                override fun onTarget(audioFile: File, container: AudioContainer, contentType: String) {
                    onTarget(audioFile, container, contentType)
                }

                override fun onProgress(bytesWritten: Long) {
                    onProgress(bytesWritten)
                }

                override fun onFinished(complete: Boolean, bytes: Long, message: String) {
                    onFinished(complete, bytes, message)
                }
            }
            val hlsHandle = HlsStreamRecorder.start(http, station.playbackUrl, store.getRecordingsDir(),
                baseName, listener)
            session.controls = RecorderControls(
                stop = { hlsHandle.stop() },
                bytes = { hlsHandle.bytesWritten() },
                isFinished = { hlsHandle.isFinished }
            )
            if (!manual) startSessionDiscoveryPoller(session)
        } else {
            val listener = object : StreamRecorder.Listener {
                override fun onTarget(audioFile: File, container: AudioContainer, contentType: String) {
                    onTarget(audioFile, container, contentType)
                }

                override fun onProgress(bytesWritten: Long) {
                    onProgress(bytesWritten)
                }

                override fun onFinished(complete: Boolean, bytes: Long, message: String) {
                    onFinished(complete, bytes, message)
                }
            }
            val handle = StreamRecorder.start(http, station.playbackUrl, store.getRecordingsDir(),
                baseName, station.codec, prefixBytes, listener)
            session.controls = RecorderControls(
                stop = { handle.stop() },
                bytes = { handle.bytesWritten() },
                isFinished = { handle.isFinished }
            )
            if (!manual) startRecordingMetadataReader(session)
        }
        return true
    }

    /**
     * Metadata timeline for a scheduled HLS capture. HLS streams carry no ICY,
     * so the station's bundled ScrobbleRadio connector (for example the
     * Melodía Instant Audio endpoint) is polled at most once a minute and its
     * confirmed tracks become the cue-sheet entries.
     */
    private fun startSessionDiscoveryPoller(session: RecordingSession) {
        if (!settings.scrobbleRadioEnabled) return
        val entry = try {
            scrobbleRadio.find(session.station)
        } catch (_: Throwable) {
            null
        } ?: return
        val pipeline = MetadataPipeline()
        val worker = Thread({
            var failures = 0
            while (!shutDown && recordingSession === session
                && !session.controls!!.isFinished()
            ) {
                val now = System.currentTimeMillis()
                var delayMs = 60_000L
                try {
                    val track = scrobbleRadio.fetch(entry, session.station, now)
                    if (track != null && !track.requiresAudioIdentity && track.fresh(now)) {
                        val result = pipeline.process(
                            session.station.key(), session.station.name, track.title, track.artist,
                            track.album, MetadataSource.DISCOVERY, now, track.stamp, TrackFreshness.RECENT
                        )
                        if (result.newEvent && result.metadata.hasSong()) {
                            synchronized(session.timeline) {
                                session.timeline.add(now - session.record.startedAtMillis + session.timelineOffsetMillis,
                                    result.metadata.getSongArtist(), result.metadata.getSongTitle())
                            }
                        }
                        failures = 0
                    } else {
                        failures = minOf(failures + 1, 3)
                        delayMs = if (failures >= 2) 120_000L else 60_000L
                    }
                } catch (_: Throwable) {
                    failures = minOf(failures + 1, 3)
                    delayMs = if (failures >= 2) 120_000L else 60_000L
                }
                try {
                    Thread.sleep(delayMs)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "RadioDroidHlsMeta")
        worker.isDaemon = true
        worker.start()
    }

    private fun startRecordingMetadataReader(session: RecordingSession) {
        val reader = IcyMetadataReader()
        session.icy = reader
        val pipeline = MetadataPipeline()
        val generation = session.icyGeneration + 1
        session.icyGeneration = generation
        val listener = object : IcyMetadataReader.Listener {
            override fun onConnected() {
            }

            override fun onStreamInfo(icyName: String, icyBitrate: String) {
            }

            override fun onStreamTitle(streamTitle: String, streamUrl: String) {
                if (recordingSession !== session || streamTitle.isBlank()) return
                val now = System.currentTimeMillis()
                val result = pipeline.process(session.station.key(), session.station.name, streamTitle,
                    "", "", MetadataSource.STREAM, now, 0L, TrackFreshness.VERIFIED)
                if (!result.newEvent) return
                val metadata = result.metadata
                if (!metadata.hasSong()) return
                synchronized(session.timeline) {
                    session.timeline.add(now - session.record.startedAtMillis + session.timelineOffsetMillis,
                        metadata.getSongArtist(), metadata.getSongTitle())
                }
            }

            override fun onEnded() {
            }

            override fun onError(message: String) {
            }
        }
        reader.start(session.station.playbackUrl, listener)
    }

    private fun mappingSaveRecordings() {
        synchronized(dataLock) { store.saveRecordings(recordings) }
    }

    private fun finishRecording(session: RecordingSession, complete: Boolean, bytes: Long, message: String) {
        if (recordingSession?.record?.id != session.record.id && recordingSession !== session) {
            // A late callback of an already finished session.
        }
        try {
            session.icy?.stop()
        } catch (_: Throwable) {
        }
        val now = System.currentTimeMillis()
        val record = session.record
        val finalBytes = maxOf(bytes, session.controls?.bytes() ?: 0L)
        record.endedAtMillis = now
        record.sizeBytes = finalBytes
        record.status = when {
            finalBytes <= 0L -> "FAILED"
            complete -> "RECORDED"
            else -> "INCOMPLETE"
        }
        if (message.isNotBlank() && record.status != "RECORDED") {
            diagnostics.log(net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.WARN,
                "Recording", "Recorder detail: $message")
        }
        val userMessage = RecordingUserMessage.of(message)
        record.detail = userMessage
        if (finalBytes > 0L && record.fileName.isNotBlank()) {
            try {
                val cueSheet = synchronized(session.timeline) { session.timeline.toCueSheet(record.fileName) }
                val sidecarName = record.sidecarName.ifBlank { RecordingSideCar.fileNameFor(record.fileName) }
                record.sidecarName = sidecarName
                File(store.getRecordingsDir(), sidecarName).writeText(cueSheet)
            } catch (_: Throwable) {
            }
        }
        if (session.scheduleUid >= 0) {
            synchronized(dataLock) {
                schedules.firstOrNull { it.uid == session.scheduleUid }?.let { schedule ->
                    schedule.inProgress = false
                    schedule.lastResult = when (record.status) {
                        "RECORDED" -> ScheduleResult.RECORDED.code
                        "INCOMPLETE" -> ScheduleResult.INCOMPLETE.code
                        else -> ScheduleResult.FAILED.code
                    }
                    store.saveSchedules(schedules)
                }
            }
        }
        if (recordingSession === session) recordingSession = null
        synchronized(dataLock) { store.saveRecordings(recordings) }
        diagnostics.summary("Recording", "recording_end", mapOf(
            "status" to record.status,
            "bytes" to finalBytes.toString(),
            "schedule" to (if (session.scheduleUid >= 0) session.scheduleUid.toString() else "manual")
        ))
        update {
            it.copy(
                recordingActive = recordingSession != null,
                recordingStationName = if (recordingSession != null) it.recordingStationName else "",
                recordingTitle = if (recordingSession != null) it.recordingTitle else "",
                recordingBytes = finalBytes,
                recordingElapsedSeconds = 0,
                recordingNote = userMessage,
                recordings = recordingsUi(),
                schedules = schedulesUi(),
                statusMessage = when (record.status) {
                    "RECORDED" -> "Recording saved: ${record.fileName}"
                    "INCOMPLETE" -> "Recording incomplete: $userMessage"
                    else -> "Recording failed: $userMessage"
                }
            )
        }
    }

    override fun stopRecording() {
        val session = recordingSession ?: return
        val controls = session.controls
        if (controls == null) {
            finishRecording(session, false, 0L, "Recorder did not start")
        } else {
            update { it.copy(recordingNote = "Stopping recording...") }
            controls.stop()
            scope.launch {
                delay(600L)
                if (recordingSession === session && controls.isFinished() && session.controls?.bytes() == 0L) {
                    finishRecording(session, false, 0L, "No audio received")
                }
            }
        }
    }

    override fun deleteRecording(id: String) {
        if (recordingSession?.record?.id == id) {
            update { it.copy(statusMessage = "Stop the recording before deleting it") }
            return
        }
        val dir = store.getRecordingsDir()
        synchronized(dataLock) {
            val record = recordings.firstOrNull { it.id == id } ?: return
            if (record.fileName.isNotBlank()) File(dir, record.fileName).delete()
            if (record.sidecarName.isNotBlank()) File(dir, record.sidecarName).delete()
            recordings.remove(record)
            store.saveRecordings(recordings)
        }
        update { it.copy(recordings = recordingsUi(), statusMessage = "Recording deleted") }
    }

    override fun playRecording(id: String) {
        val record = synchronized(dataLock) { recordings.firstOrNull { it.id == id } } ?: return
        val file = File(store.getRecordingsDir(), record.fileName)
        if (!file.isFile) {
            update { it.copy(statusMessage = "Recording file is missing", recordings = recordingsUi()) }
            return
        }
        stopArchivePlayback()
        stopHelpers()
        recordingPlaybackFile = file
        currentStation = null
        pipeline.reset()
        lastFedRawTitle = ""
        desiredPlaying = true
        userPaused = false
        reconnectController.onPlaybackStarted()
        beginPlaybackHealthClock()
        scrobbleEngine.reset()
        val generation = activeGeneration
        update {
            it.copy(
                nowPlaying = NowPlayingUi(
                    stationKey = "recording:${record.id}",
                    stationName = record.stationName.ifBlank { "Recording" },
                    title = record.title.ifBlank { record.fileName },
                    artist = record.stationName,
                    playbackState = "Connecting",
                    minimumSeconds = settings.minimumListeningSeconds,
                    metadataNote = "Playing recording: ${record.fileName}",
                    recordingPlayback = true,
                    playbackKind = "recording"
                ),
                recordings = recordingsUi(),
                statusMessage = "Playing recording ${record.fileName}"
            )
        }
        val fileUri = file.toURI().toString().let { uri ->
            if (uri.startsWith("file:/") && !uri.startsWith("file:///")) "file:///" + uri.removePrefix("file:/") else uri
        }
        vlcControl {
            if (generation != activeGeneration || recordingPlaybackFile != file) return@vlcControl
            val started = play(fileUri, generation, settings.volume, settings.muted)
            if (!started) {
                update {
                    it.copy(nowPlaying = it.nowPlaying.copy(
                        playbackState = "Error",
                        error = "The recording could not be played"
                    ))
                }
            }
        }
    }

    // ------------------------------------------------- archives

    /** The clients of the three archive sources, on the shared HTTP stack. */
    private val archiveIa = net.programmierecke.radiodroid2.archives.ia.InternetArchiveClient(http)
    private val wfmu = net.programmierecke.radiodroid2.archives.wfmu.WfmuClient(http)
    private val kexpArchive = net.programmierecke.radiodroid2.archives.kexp.KexpArchiveClient(http)
    private val koopArchive = net.programmierecke.radiodroid2.archives.koop.KoopArchiveClient(http)
    private val wwozArchive = net.programmierecke.radiodroid2.archives.wwoz.WwozArchiveClient(http)
    private val podcastArchive = net.programmierecke.radiodroid2.archives.podcast.PodcastClient(http)
    private var archiveJob: Job? = null
    private val archiveBrowseVersion = AtomicLong(0)

    /** One browse level the listener can return to. */
    private data class ArchiveBrowseFrame(
        val entry: ArchiveDirectory.Entry,
        val query: String,
        val station: String,
        val page: Int,
        val canLoadMore: Boolean,
        val title: String,
        val episodes: List<ArchiveEpisodeUi>,
        val wfmuShowCode: String?,
        val yearFrom: Int?,
        val yearTo: Int?,
        val oldestFirst: Boolean,
        val years: List<Int>,
        val selectedYear: Int?,
        val usesInternetArchive: Boolean
    )

    /** The browse that is open: which entry, which query, which page. */
    private var archiveBrowseEntry: ArchiveDirectory.Entry? = null
    private var archiveBrowseQuery = ""
    private var archiveBrowsePage = 1
    private var archiveBrowseStation = ""
    private var archiveCanLoadMore = false
    private var archiveBrowseWfmuShowCode: String? = null
    private var archiveBrowseYearFrom: Int? = null
    private var archiveBrowseYearTo: Int? = null
    private var archiveBrowseOldestFirst = false
    private var archiveBrowseYears: List<Int> = emptyList()
    private var archiveBrowseUsesInternetArchive = false
    private val archiveBrowseBackStack = mutableListOf<ArchiveBrowseFrame>()

    /** The broadcast that plays, when one of the archives plays. */
    @Volatile
    private var archivePlayback: ArchiveEpisode? = null
    private var archivePositionSavedAt = 0L
    private var archiveActiveTrackKey = ""

    /** The entries of the hub: the stations, the collections and the genres. */
    private fun archiveDirectoryUi(): List<ArchiveEntryUi> {
        val entries = ArrayList<ArchiveEntryUi>()
        for (entry in ArchiveDirectory.stations()) {
            entries.add(ArchiveEntryUi(entry.id, entry.name, entry.detail, ArchiveEntrySection.STATION))
        }
        for (entry in ArchiveDirectory.collections()) {
            entries.add(ArchiveEntryUi(entry.id, entry.name, entry.detail, ArchiveEntrySection.COLLECTION))
        }
        for (genre in ArchiveDirectory.genres()) {
            entries.add(ArchiveEntryUi("genre:${genre.lowercase()}", genre,
                "Broadcasts of that genre on the Internet Archive", ArchiveEntrySection.GENRE))
        }
        return entries
    }

    /** The remembered broadcasts, the last one first. */
    private fun archiveSavedUi(): List<ArchiveEpisodeUi> {
        val rows = synchronized(dataLock) { ArrayList(archiveShows) }
        return rows.sortedByDescending { it.lastPlayedAtMs }
            .filter { it.lastPlayedAtMs > 0L || it.favorite }
            .map { record -> episodeUi(record) }
    }

    /** A row of the store as a row of the UI. */
    private fun episodeUi(record: ArchiveShowRecord): ArchiveEpisodeUi {
        return ArchiveEpisodeUi(
            savedId = record.savedId,
            source = record.source,
            station = record.station,
            showTitle = record.showTitle,
            dj = record.dj ?: "",
            description = record.description ?: "",
            audioUrl = record.audioUrl,
            artworkUrl = record.artworkUrl ?: "",
            durationSeconds = record.durationSeconds,
            broadcastDateMs = record.broadcastDateMs,
            offsetSeconds = record.offsetSeconds,
            webUrl = record.webUrl ?: "",
            streamOnly = record.streamOnly,
            podcast = net.programmierecke.radiodroid2.archives.ArchiveSource.byKey(record.source)?.isPodcast == true,
            favorite = record.favorite,
            lastPositionMs = record.lastPositionMs
        )
    }

    /** A broadcast of a browse as a row of the UI, with what the store knows. */
    private fun episodeUi(episode: ArchiveEpisode): ArchiveEpisodeUi {
        val record = synchronized(dataLock) { archiveShows.firstOrNull { it.savedId == episode.savedId() } }
        return ArchiveEpisodeUi(
            savedId = episode.savedId(),
            source = episode.source.key,
            station = episode.station,
            showTitle = episode.showTitle,
            dj = episode.dj ?: "",
            description = episode.description ?: "",
            audioUrl = episode.audioUrl,
            artworkUrl = episode.artworkUrl ?: "",
            durationSeconds = episode.durationSeconds,
            broadcastDateMs = episode.broadcastDateMs,
            offsetSeconds = episode.offsetSeconds,
            webUrl = episode.webUrl ?: "",
            streamOnly = episode.streamOnly,
            podcast = episode.source.isPodcast,
            favorite = record?.favorite ?: false,
            lastPositionMs = record?.lastPositionMs ?: 0L
        )
    }

    /** The shows of WFMU as rows of the browse; a tap opens their episodes. */
    private fun wfmuShowRows(shows: List<WfmuHtml.Show>): List<ArchiveEpisodeUi> {
        return shows.map { show ->
            ArchiveEpisodeUi(
                savedId = "wfmu-show:${show.code}",
                source = "wfmu",
                station = "WFMU",
                showTitle = show.name,
                dj = show.dj ?: "",
                description = "The archives of that show on wfmu.org",
                audioUrl = "",
                artworkUrl = "",
                durationSeconds = 0L,
                broadcastDateMs = 0L,
                offsetSeconds = 0L,
                webUrl = "https://wfmu.org/playlists/${show.code}",
                streamOnly = false
            )
        }
    }

    /** Copies the private browse facts into every archive state update. */
    private fun UiState.withArchiveBrowse(
        loading: Boolean = archiveLoading,
        episodes: List<ArchiveEpisodeUi> = archiveEpisodes,
        error: String? = archiveError,
        title: String = archiveBrowseTitle
    ): UiState = copy(
        archiveLoading = loading,
        archiveEpisodes = episodes,
        archiveError = error,
        archiveBrowseTitle = title,
        archiveCanGoBack = archiveBrowseBackStack.isNotEmpty(),
        archiveCanLoadMore = archiveCanLoadMore,
        archiveBrowseUsesInternetArchive = archiveBrowseUsesInternetArchive,
        archiveYears = archiveBrowseYears,
        archiveSelectedYear = archiveBrowseYearFrom,
        archiveOldestFirst = archiveBrowseOldestFirst
    )

    /** Resets the browse facts that belong to one top-level archive entry. */
    private fun resetArchiveBrowse(usesInternetArchive: Boolean) {
        archiveBrowseBackStack.clear()
        archiveBrowseWfmuShowCode = null
        archiveBrowseYearFrom = null
        archiveBrowseYearTo = null
        archiveBrowseOldestFirst = false
        archiveBrowseYears = emptyList()
        archiveBrowseUsesInternetArchive = usesInternetArchive
        archiveCanLoadMore = false
    }

    /** The years that appear in the rows of a browse, newest first. */
    private fun yearsOfArchiveRows(rows: List<ArchiveEpisodeUi>): List<Int> {
        val calendar = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        return rows.mapNotNull { row ->
            if (row.broadcastDateMs <= 0L) null
            else {
                calendar.timeInMillis = row.broadcastDateMs
                calendar.get(java.util.Calendar.YEAR)
            }
        }.distinct().sortedDescending()
    }

    /** A snapshot of the browse that stands, before a drill-down replaces it. */
    private fun snapshotArchiveBrowse(): ArchiveBrowseFrame? {
        val entry = archiveBrowseEntry ?: return null
        val state = _state.value
        return ArchiveBrowseFrame(
            entry = entry,
            query = archiveBrowseQuery,
            station = archiveBrowseStation,
            page = archiveBrowsePage,
            canLoadMore = archiveCanLoadMore,
            title = state.archiveBrowseTitle,
            episodes = state.archiveEpisodes,
            wfmuShowCode = archiveBrowseWfmuShowCode,
            yearFrom = archiveBrowseYearFrom,
            yearTo = archiveBrowseYearTo,
            oldestFirst = archiveBrowseOldestFirst,
            years = archiveBrowseYears,
            selectedYear = archiveBrowseYearFrom,
            usesInternetArchive = archiveBrowseUsesInternetArchive
        )
    }

    /** Restores one browse level exactly as it stood before the drill-down. */
    private fun restoreArchiveBrowse(frame: ArchiveBrowseFrame) {
        archiveBrowseEntry = frame.entry
        archiveBrowseQuery = frame.query
        archiveBrowseStation = frame.station
        archiveBrowsePage = frame.page
        archiveCanLoadMore = frame.canLoadMore
        archiveBrowseWfmuShowCode = frame.wfmuShowCode
        archiveBrowseYearFrom = frame.yearFrom
        archiveBrowseYearTo = frame.yearTo
        archiveBrowseOldestFirst = frame.oldestFirst
        archiveBrowseYears = frame.years
        archiveBrowseUsesInternetArchive = frame.usesInternetArchive
        update {
            it.withArchiveBrowse(
                loading = false,
                episodes = frame.episodes,
                error = null,
                title = frame.title
            )
        }
    }

    /** Reads the open Internet Archive browse again after a sort/filter change. */
    private fun reloadInternetArchiveBrowse() {
        val entry = archiveBrowseEntry ?: return
        if (!archiveBrowseUsesInternetArchive || _state.value.archiveLoading) return
        archiveBrowsePage = 1
        archiveCanLoadMore = false
        update { it.withArchiveBrowse(loading = true, episodes = emptyList(), error = null) }
        launchArchiveBrowse(entry.kind, archiveBrowseQuery, archiveBrowseStation, 1)
    }

    private fun isCurrentArchiveBrowse(version: Long): Boolean {
        return version == archiveBrowseVersion.get()
    }

    /** Starts one browse generation; older network answers cannot overwrite it. */
    private fun launchArchiveBrowse(kind: ArchiveDirectory.Kind, query: String, station: String, page: Int) {
        val version = archiveBrowseVersion.incrementAndGet()
        archiveJob?.cancel()
        archiveJob = scope.launch { readTheArchiveBrowse(kind, query, station, page, version) }
    }

    override fun openArchiveEntry(entryId: String) {
        val entry = archiveDirectoryUi().firstOrNull { it.id == entryId }
        val directoryEntry = ArchiveDirectory.byId(entryId)
        val kind = directoryEntry?.kind ?: when {
            entryId.startsWith("genre:") -> ArchiveDirectory.Kind.INTERNET_ARCHIVE_SEARCH
            else -> ArchiveDirectory.Kind.INTERNET_ARCHIVE_STATION
        }
        val query = when {
            directoryEntry != null -> directoryEntry.query
            entryId.startsWith("genre:") ->
                ArchiveDirectory.genreQuery(entryId.removePrefix("genre:").replaceFirstChar { it.uppercase() })
            entryId.startsWith("ia-") -> {
                // The collections of the hub carry their query in the directory.
                ArchiveDirectory.collections().firstOrNull { it.id == entryId }?.query ?: "collection:(radio)"
            }
            else -> "identifier:(${entryId.uppercase()}*)"
        }
        val station = entry?.name ?: directoryEntry?.name ?: entryId
        archiveBrowseEntry = ArchiveDirectory.Entry(entryId, kind, station, "", query)
        archiveBrowseQuery = query
        archiveBrowseStation = station
        archiveBrowsePage = 1
        resetArchiveBrowse(kind == ArchiveDirectory.Kind.INTERNET_ARCHIVE_STATION
            || kind == ArchiveDirectory.Kind.INTERNET_ARCHIVE_SEARCH)
        update {
            it.withArchiveBrowse(
                loading = true,
                episodes = emptyList(),
                error = null,
                title = station
            )
        }
        launchArchiveBrowse(kind, query, station, 1)
    }

    /** Reads the first page of a browse and puts the rows into the state. */
    private suspend fun readTheArchiveBrowse(kind: ArchiveDirectory.Kind, query: String,
                                             station: String, page: Int, version: Long) {
        when (kind) {
            ArchiveDirectory.Kind.WFMU -> {
                val answer = wfmu.showDirectory()
                if (!isCurrentArchiveBrowse(version)) return
                val shows = answer.value
                if (answer.successful && shows != null) {
                    update {
                        it.copy(
                            archiveLoading = false,
                            archiveEpisodes = wfmuShowRows(shows),
                            archiveBrowseTitle = "The shows of WFMU"
                        )
                    }
                } else {
                    update { it.copy(archiveLoading = false, archiveError = answer.errorMessage) }
                }
            }
            ArchiveDirectory.Kind.KEXP -> {
                val since = System.currentTimeMillis() - KexpArchiveClient.ARCHIVE_SPAN_MS + 86_400_000L
                val answer = kexpArchive.recentShows(since)
                if (!isCurrentArchiveBrowse(version)) return
                val slots = answer.value
                if (answer.successful && slots != null) {
                    val nowMs = System.currentTimeMillis()
                    val rows = slots.mapIndexed { index, slot ->
                        val hourMs = slot.startMs - slot.startMs % 3_600_000L
                        val episode = ArchiveEpisode(
                            "hour-$hourMs", ArchiveSource.KEXP, "KEXP 90.3",
                            slot.programName, slot.hostNames.ifBlank { null }, slot.tagline,
                            "", slot.imageUri, 0L, hourMs, 0L, null, false
                        )
                        episodeUi(episode).copy(
                            liveInProgress = kexpNewestSlotIsInProgress(slot.startMs, nowMs, index == 0)
                        )
                    }
                    update { it.copy(archiveLoading = false, archiveEpisodes = rows) }
                } else {
                    update { it.copy(archiveLoading = false, archiveError = answer.errorMessage) }
                }
            }
            ArchiveDirectory.Kind.KOOP -> {
                archiveCanLoadMore = false
                val answer = koopArchive.recentEpisodes()
                if (!isCurrentArchiveBrowse(version)) return
                val episodes = answer.value
                if (answer.successful && episodes != null) {
                    update { it.copy(archiveLoading = false, archiveEpisodes = episodes.map { episode -> episodeUi(episode) }) }
                } else {
                    update { it.copy(archiveLoading = false, archiveError = answer.errorMessage) }
                }
            }
            ArchiveDirectory.Kind.WWOZ -> {
                archiveCanLoadMore = false
                val answer = wwozArchive.recentEpisodes()
                if (!isCurrentArchiveBrowse(version)) return
                val episodes = answer.value
                if (answer.successful && episodes != null) {
                    update { it.copy(archiveLoading = false, archiveEpisodes = episodes.map { episode -> episodeUi(episode) }) }
                } else {
                    update { it.copy(archiveLoading = false, archiveError = answer.errorMessage) }
                }
            }
            ArchiveDirectory.Kind.PODCAST -> {
                archiveCanLoadMore = false
                val definition = PodcastFeed.byId(query)
                if (definition == null) {
                    update { it.copy(archiveLoading = false, archiveError = "That podcast feed is not available.") }
                } else {
                    val answer = podcastArchive.episodes(definition)
                    if (!isCurrentArchiveBrowse(version)) return
                    val episodes = answer.value
                    if (answer.successful && episodes != null) {
                        update { it.copy(archiveLoading = false, archiveEpisodes = episodes.map { episode -> episodeUi(episode) }) }
                    } else {
                        update { it.copy(archiveLoading = false, archiveError = answer.errorMessage) }
                    }
                }
            }
            else -> {
                val sort = if (archiveBrowseOldestFirst) "year asc" else "year desc"
                val answer = archiveIa.search(query, archiveBrowseYearFrom, archiveBrowseYearTo,
                    page, sort, station)
                if (!isCurrentArchiveBrowse(version)) return
                val found = answer.value
                if (answer.successful && found != null) {
                    val rows = found.episodes.map { episode -> episodeUi(episode) }
                    archiveCanLoadMore =
                        found.numFound > page.toLong() * InternetArchiveClient.ROWS_PER_PAGE
                    if (page == 1 && archiveBrowseYears.isEmpty()) {
                        archiveBrowseYears = yearsOfArchiveRows(rows)
                    }
                    if (page == 1) {
                        update { it.withArchiveBrowse(loading = false, episodes = rows, error = null) }
                    } else {
                        update {
                            it.withArchiveBrowse(
                                loading = false,
                                episodes = _state.value.archiveEpisodes + rows,
                                error = null
                            )
                        }
                    }
                } else {
                    archiveCanLoadMore = false
                    update { it.withArchiveBrowse(loading = false, error = answer.errorMessage) }
                }
            }
        }
    }

    override fun goArchiveBack() {
        archiveBrowseVersion.incrementAndGet()
        archiveJob?.cancel()
        if (archiveBrowseBackStack.isEmpty()) {
            closeArchiveBrowse()
            return
        }
        val frame = archiveBrowseBackStack.removeAt(archiveBrowseBackStack.lastIndex)
        restoreArchiveBrowse(frame)
    }

    override fun closeArchiveBrowse() {
        archiveBrowseVersion.incrementAndGet()
        archiveBrowseEntry = null
        archiveBrowseQuery = ""
        archiveBrowseStation = ""
        archiveBrowsePage = 1
        resetArchiveBrowse(false)
        archiveJob?.cancel()
        update {
            it.withArchiveBrowse(
                loading = false,
                episodes = emptyList(),
                error = null,
                title = ""
            )
        }
    }

    override fun browseArchivesMore() {
        val entry = archiveBrowseEntry ?: return
        if (!archiveCanLoadMore || _state.value.archiveLoading) return
        archiveBrowsePage++
        update { it.copy(archiveLoading = true) }
        launchArchiveBrowse(entry.kind, archiveBrowseQuery, archiveBrowseStation, archiveBrowsePage)
    }

    override fun setArchiveOldestFirst(oldestFirst: Boolean) {
        if (!archiveBrowseUsesInternetArchive || archiveBrowseOldestFirst == oldestFirst) return
        archiveBrowseOldestFirst = oldestFirst
        reloadInternetArchiveBrowse()
    }

    override fun selectArchiveYear(year: Int?) {
        if (!archiveBrowseUsesInternetArchive || archiveBrowseYearFrom == year) return
        archiveBrowseYearFrom = year
        archiveBrowseYearTo = year
        reloadInternetArchiveBrowse()
    }

    override fun searchArchives(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        archiveBrowseEntry = ArchiveDirectory.Entry(
            "search:$trimmed", ArchiveDirectory.Kind.INTERNET_ARCHIVE_SEARCH, trimmed, "", trimmed)
        archiveBrowseQuery = trimmed
        archiveBrowseStation = "Internet Archive"
        archiveBrowsePage = 1
        resetArchiveBrowse(true)
        update {
            it.withArchiveBrowse(
                loading = true,
                episodes = emptyList(),
                error = null,
                title = "Search: $trimmed"
            )
        }
        launchArchiveBrowse(ArchiveDirectory.Kind.INTERNET_ARCHIVE_SEARCH, trimmed, "Internet Archive", 1)
    }

    /** Plays a historical broadcast, continuing where the listener stopped. */
    override fun playArchiveEpisode(savedId: String) {
        if (savedId.startsWith("wfmu-show:")) {
            openTheEpisodesOfAWfmuShow(savedId.removePrefix("wfmu-show:"))
            return
        }
        archiveJob?.cancel()
        update {
            it.copy(
                archiveLoading = true,
                archiveError = null,
                statusMessage = "Opening the broadcast…"
            )
        }
        archiveJob = scope.launch {
            val episodeWithAudio = resolveArchiveEpisode(savedId)
            if (episodeWithAudio == null) {
                update {
                    it.copy(
                        archiveLoading = false,
                        archiveError = "That broadcast cannot be played."
                    )
                }
                return@launch
            }
            val episode = episodeWithAudio.first
            val tracks = episodeWithAudio.second
            val playbackAddress = episodeWithAudio.third
            playArchive(episode, tracks, playbackAddress)
            update { it.copy(archiveLoading = false) }
        }
    }

    /** The episodes of one show of WFMU, in place of the directory. */
    private fun openTheEpisodesOfAWfmuShow(code: String) {
        val showRow = _state.value.archiveEpisodes.firstOrNull { it.savedId == "wfmu-show:$code" }
        snapshotArchiveBrowse()?.let { frame ->
            if (archiveBrowseBackStack.none { it.wfmuShowCode == frame.wfmuShowCode && it.title == frame.title }) {
                archiveBrowseBackStack.add(frame)
            }
        }
        archiveBrowseWfmuShowCode = code
        archiveCanLoadMore = false
        archiveBrowseUsesInternetArchive = false
        update {
            it.withArchiveBrowse(
                loading = true,
                episodes = emptyList(),
                error = null,
                title = showRow?.showTitle ?: "The archives of that show"
            )
        }
        val version = archiveBrowseVersion.incrementAndGet()
        archiveJob?.cancel()
        archiveJob = scope.launch {
            val answer = wfmu.episodes(code, showRow?.dj)
            if (!isCurrentArchiveBrowse(version)) return@launch
            val episodes = answer.value
            if (answer.successful && episodes != null) {
                val rows = episodes.map { episode -> episodeUi(episode) }
                update {
                    it.withArchiveBrowse(
                        loading = false,
                        episodes = rows,
                        error = null,
                        title = rows.firstOrNull()?.showTitle?.substringBefore(" from ")
                            ?: showRow?.showTitle
                            ?: "The archives of that show"
                    )
                }
            } else {
                update { it.withArchiveBrowse(loading = false, error = answer.errorMessage) }
            }
        }
    }

    /**
     * Brings the address of the audio and the playlist of one broadcast
     * together: WFMU resolves its playlist file, the Internet Archive names
     * the audio in the metadata of the item, and the hour of KEXP comes with
     * its songs.
     */
    private suspend fun resolveArchiveEpisode(savedId: String): Triple<ArchiveEpisode, List<ArchiveTrack>, String>? {
        val record = synchronized(dataLock) { archiveShows.firstOrNull { it.savedId == savedId } }
        val browseRow = _state.value.archiveEpisodes.firstOrNull { it.savedId == savedId }
        if (savedId.startsWith("internet-archive:")) {
            val identifier = savedId.removePrefix("internet-archive:")
            val station = record?.station ?: browseRow?.station ?: "Internet Archive"
            val item = archiveIa.itemWithTracks(identifier, station)
            val resolved = item.value
            if (item.successful && resolved != null) {
                return Triple(resolved.episode, resolved.tracks, resolved.episode.audioUrl)
            }
            return null
        }
        if (savedId.startsWith("kexp:hour-")) {
            val hourMs = savedId.removePrefix("kexp:hour-").toLongOrNull() ?: return null
            val hour = kexpArchive.hour(hourMs)
            val resolvedHour = hour.value
            if (hour.successful && resolvedHour != null) return Triple(resolvedHour.episode, resolvedHour.tracks, resolvedHour.episode.audioUrl)
            return null
        }
        if (savedId.startsWith("wfmu:")) {
            val audioUrl = record?.audioUrl ?: browseRow?.audioUrl ?: return null
            val resolved = wfmu.resolveAudio(audioUrl)
            val directUrl = resolved.value
            if (!resolved.successful || directUrl == null) return null
            val base = record?.let { recordToEpisode(it) }
                ?: browseRow?.let { rowToEpisode(it, audioUrl) }
                ?: return null
            val episode = withResolvedAudio(base, directUrl)
            val showId = episode.id.substringBefore('@')
            val playlist = wfmu.playlist(showId)
            val tracks: List<ArchiveTrack> =
                if (playlist.successful) playlist.value?.tracks ?: emptyList() else emptyList()
            return Triple(episode, tracks, episode.audioUrl)
        }
        if (savedId.startsWith("koop:")) {
            val base = record?.let { recordToEpisode(it) }
                ?: browseRow?.let { rowToEpisode(it, it.audioUrl) }
                ?: return null
            val playbackAnswer = koopArchive.authorizedPlaybackUrl(base.audioUrl)
            val playbackAddress = playbackAnswer.value
            if (!playbackAnswer.successful || playbackAddress == null) return null
            val audioStartMs = base.broadcastDateMs - base.offsetSeconds * 1000L
            val tracksAnswer = koopArchive.tracks(base.id, audioStartMs)
            val tracks = if (tracksAnswer.successful) tracksAnswer.value ?: emptyList() else emptyList()
            return Triple(base, tracks, playbackAddress)
        }
        if (savedId.startsWith("wwoz:") || savedId.startsWith("kvrx:") || savedId.startsWith("the-current:")) {
            val audioUrl = record?.audioUrl ?: browseRow?.audioUrl ?: return null
            val base = record?.let { recordToEpisode(it) }
                ?: browseRow?.let { rowToEpisode(it, audioUrl) }
                ?: return null
            val playbackUrl = if (base.source == ArchiveSource.KVRX || base.source == ArchiveSource.THE_CURRENT) {
                try {
                    net.programmierecke.radiodroid2.desktop.core.PlaybackRedirectResolver.resolve(http, audioUrl)
                } catch (_: Exception) {
                    audioUrl
                }
            } else {
                audioUrl
            }
            return Triple(base, emptyList(), playbackUrl)
        }
        return null
    }

    /** A row of the store as the broadcast it stands for. */
    private fun recordToEpisode(record: ArchiveShowRecord): ArchiveEpisode {
        val source = ArchiveSource.byKey(record.source) ?: ArchiveSource.INTERNET_ARCHIVE
        return ArchiveEpisode(
            record.savedId.substringAfter(':'), source, record.station, record.showTitle,
            record.dj, record.description, record.audioUrl, record.artworkUrl,
            record.durationSeconds, record.broadcastDateMs, record.offsetSeconds,
            record.webUrl, record.streamOnly
        )
    }

    /** A row of the UI as the broadcast it stands for. */
    private fun rowToEpisode(row: ArchiveEpisodeUi, audioUrl: String): ArchiveEpisode {
        val source = ArchiveSource.byKey(row.source) ?: ArchiveSource.INTERNET_ARCHIVE
        return ArchiveEpisode(
            row.savedId.substringAfter(':'), source, row.station, row.showTitle,
            row.dj.ifBlank { null }, row.description.ifBlank { null }, audioUrl,
            row.artworkUrl.ifBlank { null }, row.durationSeconds, row.broadcastDateMs,
            row.offsetSeconds, row.webUrl.ifBlank { null }, row.streamOnly
        )
    }

    private fun withResolvedAudio(episode: ArchiveEpisode, audioUrl: String): ArchiveEpisode {
        return ArchiveEpisode(
            episode.id, episode.source, episode.station, episode.showTitle, episode.dj,
            episode.description, audioUrl, episode.artworkUrl, episode.durationSeconds,
            episode.broadcastDateMs, episode.offsetSeconds, episode.webUrl, episode.streamOnly
        )
    }

    /** Starts the playback of one broadcast, at the place where it stopped. */
    private fun playArchive(episode: ArchiveEpisode, tracks: List<ArchiveTrack>, playbackAddress: String) {
        if (archivePlayback != null && archivePlayback?.savedId() != episode.savedId()) {
            saveArchivePlaybackPosition()
        }
        val record = rememberArchiveEpisode(episode)
        val resumeMs = record?.lastPositionMs ?: 0L
        stopHelpers()
        recordingPlaybackFile = null
        currentStation = null
        pipeline.reset()
        lastFedRawTitle = ""
        eventCounter.set(0)
        scrobbleEngine.reset()
        archivePlayback = episode
        archivePositionSavedAt = System.currentTimeMillis()
        archiveActiveTrackKey = ""
        desiredPlaying = true
        userPaused = false
        reconnectController.onPlaybackStarted()
        beginPlaybackHealthClock()
        val generation = activeGeneration
        val isMultiFile = tracks.any { it.hasAudioUrl() }
        val firstTrack = if (isMultiFile) tracks.firstOrNull() else null
        update {
            it.copy(
                nowPlaying = NowPlayingUi(
                    stationKey = "archive:${episode.savedId()}",
                    stationName = episode.station,
                    title = firstTrack?.title?.ifBlank { episode.showTitle } ?: episode.showTitle,
                    artist = firstTrack?.artist?.ifBlank { episode.dj ?: "" } ?: (episode.dj ?: ""),
                    album = firstTrack?.album ?: "",
                    playbackState = "Connecting",
                    minimumSeconds = settings.minimumListeningSeconds,
                    metadataNote = if (episode.streamOnly)
                        "Streaming only - this recording may only be streamed from the archive." else "",
                    recordingPlayback = false,
                    archivePlayback = true,
                    playbackKind = if (episode.source.isPodcast) "podcast" else "archive"
                ),
                archivePlaying = episodeUi(episode),
                archiveTracks = tracks.map { track ->
                    ArchiveTrackUi(
                        track.offsetSeconds,
                        track.artist,
                        track.title,
                        track.album ?: "",
                        track.audioUrl ?: "",
                        track.durationSeconds
                    )
                },
                archiveCurrentTrackIndex = if (isMultiFile) 0 else null,
                archivePositionMs = 0L,
                archiveDurationMs = episode.durationSeconds * 1000L,
                archiveError = null,
                statusMessage = "Playing ${episode.showTitle}"
            )
        }
        val startSeconds = if (resumeMs > 0L) resumeMs / 1000.0
        else episode.offsetSeconds.toDouble()
        vlcControl {
            if (generation != activeGeneration || archivePlayback?.savedId() != episode.savedId()) return@vlcControl
            val started = play(playbackAddress, generation, settings.volume, settings.muted, startSeconds)
            if (!started) {
                update {
                    it.copy(nowPlaying = it.nowPlaying.copy(
                        playbackState = "Error",
                        error = "That broadcast could not be played"
                    ))
                }
            }
        }
    }

    /** Writes that a broadcast was opened; the row comes back for the place. */
    private fun rememberArchiveEpisode(episode: ArchiveEpisode): ArchiveShowRecord? {
        synchronized(dataLock) {
            val existing = archiveShows.firstOrNull { it.savedId == episode.savedId() }
            if (existing == null) {
                val record = ArchiveShowRecord()
                record.savedId = episode.savedId()
                record.source = episode.source.key
                record.station = episode.station
                record.showTitle = episode.showTitle
                record.dj = episode.dj
                record.description = episode.description
                record.audioUrl = episode.audioUrl
                record.artworkUrl = episode.artworkUrl
                record.durationSeconds = episode.durationSeconds
                record.broadcastDateMs = episode.broadcastDateMs
                record.offsetSeconds = episode.offsetSeconds
                record.webUrl = episode.webUrl
                record.streamOnly = episode.streamOnly
                archiveShows.add(record)
                store.saveArchiveShows(ArrayList(archiveShows))
                return record
            }
            // The place of the audio can change between the plays of one
            // broadcast, and the newer address wins.
            existing.audioUrl = episode.audioUrl
            existing.station = episode.station
            existing.showTitle = episode.showTitle
            existing.dj = episode.dj
            existing.description = episode.description
            existing.artworkUrl = episode.artworkUrl
            if (episode.durationSeconds > 0L) existing.durationSeconds = episode.durationSeconds
            if (episode.broadcastDateMs > 0L) existing.broadcastDateMs = episode.broadcastDateMs
            existing.webUrl = episode.webUrl
            existing.streamOnly = episode.streamOnly
            return existing
        }
    }

    /** Writes the place of the listener, at most every five seconds. */
    private fun tickArchivePosition() {
        val episode = archivePlayback ?: return
        if (!_state.value.nowPlaying.isPlaying) return
        val positionMs = vlc.positionMs()
        val durationMs = vlc.durationMs()
        if (durationMs > 0L) {
            synchronized(dataLock) {
                archiveShows.firstOrNull { it.savedId == episode.savedId() }?.let { record ->
                    record.durationSeconds = durationMs / 1000L
                }
            }
        }
        val currentTrackIndex = _state.value.archiveCurrentTrackIndex
            ?: currentArchiveTrackIndex(_state.value.archiveTracks, positionMs)
        val currentTrack = currentTrackIndex?.let { index -> _state.value.archiveTracks.getOrNull(index) }
        val now = System.currentTimeMillis()

        val trackKey = if (currentTrackIndex != null && currentTrack != null) {
            archiveTrackBroadcastId(episode.savedId(), currentTrackIndex, currentTrack)
        } else {
            ""
        }
        if (trackKey != archiveActiveTrackKey) {
            archiveActiveTrackKey = trackKey
            if (currentTrack != null) {
                scrobbleEngine.onTrackChanged(
                    currentTrack.artist,
                    currentTrack.title,
                    currentTrack.album.ifBlank { episode.showTitle },
                    trackKey,
                    now,
                    now
                )
            } else {
                scrobbleEngine.onTrackChanged("", "", "", "archive:${episode.savedId()}#untracked", now, now)
            }
        }
        if (currentTrack != null) {
            scrobbleEngine.tick(now)
        }

        update { state ->
            val updatedNowPlaying = if (state.nowPlaying.archivePlayback) {
                if (currentTrack != null) {
                    val trackTitle = currentTrack.title.ifBlank { currentTrack.artist }
                    state.nowPlaying.copy(
                        title = trackTitle,
                        artist = if (currentTrack.title.isBlank()) "" else currentTrack.artist,
                        album = currentTrack.album
                    )
                } else {
                    state.nowPlaying.copy(
                        title = episode.showTitle,
                        artist = episode.dj ?: "",
                        album = ""
                    )
                }
            } else state.nowPlaying
            state.copy(
                archivePositionMs = positionMs,
                archiveDurationMs = durationMs,
                nowPlaying = updatedNowPlaying
            )
        }
        if (now - archivePositionSavedAt < 5_000L) return
        archivePositionSavedAt = now
        synchronized(dataLock) {
            archiveShows.firstOrNull { it.savedId == episode.savedId() }?.let { record ->
                record.lastPositionMs = positionMs
                record.lastPlayedAtMs = now
            }
            store.saveArchiveShows(ArrayList(archiveShows))
        }
        update { it.copy(archiveSaved = archiveSavedUi()) }
    }

    /** Jumps to a place in the broadcast that plays. */
    override fun seekArchive(positionMs: Long) {
        if (archivePlayback == null) return
        val targetMs = positionMs.coerceAtLeast(0L)
        vlcControlExecutor.execute {
            try {
                vlc.seekToMs(targetMs)
            } catch (_: Throwable) {
            }
        }
    }

    /** Jumps to a song of the broadcast that plays. */
    override fun seekArchiveTrack(index: Int) {
        val episode = archivePlayback ?: return
        val track = _state.value.archiveTracks.getOrNull(index) ?: return
        if (track.audioUrl.isNotBlank()) {
            val generation = ++activeGeneration
            desiredPlaying = true
            userPaused = false
            archiveActiveTrackKey = ""
            beginPlaybackHealthClock()
            update { state ->
                val trackTitle = track.title.ifBlank { track.artist.ifBlank { episode.showTitle } }
                state.copy(
                    archiveCurrentTrackIndex = index,
                    archivePositionMs = 0L,
                    archiveDurationMs = track.durationSeconds * 1000L,
                    archiveError = null,
                    nowPlaying = state.nowPlaying.copy(
                        title = trackTitle,
                        artist = if (track.title.isBlank()) "" else track.artist,
                        album = track.album,
                        playbackState = "Connecting",
                        isPlaying = false,
                        isPaused = false,
                        error = null
                    )
                )
            }
            vlcControl {
                if (generation != activeGeneration || archivePlayback?.savedId() != episode.savedId()) return@vlcControl
                val started = play(track.audioUrl, generation, settings.volume, settings.muted, 0.0)
                if (!started) {
                    update {
                        it.copy(nowPlaying = it.nowPlaying.copy(
                            playbackState = "Error",
                            error = "That song could not be played"
                        ))
                    }
                }
            }
            return
        }
        val offset = track.offsetSeconds ?: return
        val targetMs = offset * 1000L
        val wasPaused = userPaused || _state.value.nowPlaying.isPaused
        update { it.copy(archivePositionMs = targetMs) }
        if (wasPaused) {
            val now = System.currentTimeMillis()
            userPaused = false
            desiredPlaying = true
            reconnectController.onUserResumed()
            stallDetector.onPlaybackResumed(now)
            vlcControlExecutor.execute {
                try {
                    vlc.setPaused(false)
                    vlc.seekToMs(targetMs)
                } catch (_: Throwable) {
                }
            }
            updatePlaybackState("Playing", true, false)
        } else {
            seekArchive(targetMs)
        }
    }

    override fun toggleArchiveFavorite(savedId: String) {
        synchronized(dataLock) {
            val existing = archiveShows.firstOrNull { it.savedId == savedId }
            if (existing != null) {
                existing.favorite = !existing.favorite
                existing.addedAtMs = if (existing.favorite) System.currentTimeMillis() else 0L
            } else {
                _state.value.archiveEpisodes.firstOrNull { it.savedId == savedId }?.let { row ->
                    val record = ArchiveShowRecord()
                    record.savedId = row.savedId
                    record.source = row.source
                    record.station = row.station
                    record.showTitle = row.showTitle
                    record.dj = row.dj.ifBlank { null }
                    record.description = row.description.ifBlank { null }
                    record.audioUrl = row.audioUrl
                    record.artworkUrl = row.artworkUrl.ifBlank { null }
                    record.durationSeconds = row.durationSeconds
                    record.broadcastDateMs = row.broadcastDateMs
                    record.offsetSeconds = row.offsetSeconds
                    record.webUrl = row.webUrl.ifBlank { null }
                    record.streamOnly = row.streamOnly
                    record.favorite = true
                    record.addedAtMs = System.currentTimeMillis()
                    archiveShows.add(record)
                }
            }
            store.saveArchiveShows(ArrayList(archiveShows))
        }
        val favoriteNow = synchronized(dataLock) {
            archiveShows.firstOrNull { it.savedId == savedId }?.favorite ?: false
        }
        update {
            it.copy(
                archiveSaved = archiveSavedUi(),
                archiveEpisodes = withFavoriteMarks(_state.value.archiveEpisodes),
                archivePlaying = it.archivePlaying?.let { playing ->
                    if (playing.savedId == savedId) playing.copy(favorite = favoriteNow) else playing
                }
            )
        }
    }

    /** Puts the favourite marks of the store onto the rows of the browse. */
    private fun withFavoriteMarks(rows: List<ArchiveEpisodeUi>): List<ArchiveEpisodeUi> {
        val favorites = synchronized(dataLock) { archiveShows.filter { it.favorite }.map { it.savedId }.toSet() }
        return rows.map { row -> row.copy(favorite = favorites.contains(row.savedId)) }
    }

    /** Picks a random vintage broadcast out of the collections of the archive. */
    override fun playRandomArchive() {
        archiveJob?.cancel()
        update { it.copy(archiveLoading = true, archiveError = null) }
        archiveJob = scope.launch {
            val seed = System.currentTimeMillis()
            val queries = listOf(
                "collection:(radio)", "aircheck AND collection:(radioprograms)",
                "collection:(oldtimeradio)", "collection:(etree)")
            val firstQuery = (seed % queries.size).toInt()
            var found: net.programmierecke.radiodroid2.archives.ia.InternetArchiveJson.SearchAnswer? = null
            for (step in queries.indices) {
                val chosen = queries[(firstQuery + step) % queries.size]
                val answer = archiveIa.random(chosen, "Internet Archive", seed)
                if (answer.successful && answer.value != null && answer.value!!.episodes.isNotEmpty()) {
                    found = answer.value
                    break
                }
            }
            val answerPage = found
            if (answerPage == null) {
                update { it.copy(archiveLoading = false, archiveError = "The archive could not be read.") }
                return@launch
            }
            val start = (seed / 7 % answerPage.episodes.size).toInt()
            val attempts = minOf(6, answerPage.episodes.size)
            var played = false
            for (step in 0 until attempts) {
                val pick = answerPage.episodes[(start + step) % answerPage.episodes.size]
                val item = archiveIa.itemWithTracks(pick.id, pick.station)
                val resolved = item.value
                if (item.successful && resolved != null) {
                    playArchive(resolved.episode, resolved.tracks, resolved.episode.audioUrl)
                    update { it.copy(archiveLoading = false) }
                    played = true
                    break
                }
            }
            if (!played) {
                update { it.copy(archiveLoading = false, archiveError = "No playable broadcast was found in this archive page.") }
            }
        }
    }

    private fun saveArchivePlaybackPosition(positionMs: Long = _state.value.archivePositionMs.coerceAtLeast(0L)) {
        val episode = archivePlayback ?: return
        synchronized(dataLock) {
            archiveShows.firstOrNull { it.savedId == episode.savedId() }?.let { record ->
                record.lastPositionMs = positionMs
                record.lastPlayedAtMs = System.currentTimeMillis()
            }
            store.saveArchiveShows(ArrayList(archiveShows))
        }
    }

    private fun finishArchivePlayback() {
        if (archivePlayback == null) return
        val currentIdx = _state.value.archiveCurrentTrackIndex
        if (currentIdx != null) {
            val nextIdx = currentIdx + 1
            val nextTrack = _state.value.archiveTracks.getOrNull(nextIdx)
            if (nextTrack != null && nextTrack.audioUrl.isNotBlank()) {
                seekArchiveTrack(nextIdx)
                return
            }
        }
        saveArchivePlaybackPosition(0L)
        desiredPlaying = false
        userPaused = false
        stallDetector.onPlaybackPaused()
        silenceScrobbleOutput(System.currentTimeMillis())
        update {
            it.copy(
                nowPlaying = it.nowPlaying.copy(
                    playbackState = "Finished",
                    isPlaying = false,
                    isPaused = false,
                    error = null
                ),
                archivePositionMs = it.archiveDurationMs,
                archiveSaved = archiveSavedUi()
            )
        }
    }

    private fun failFinitePlayback(message: String) {
        if (!desiredPlaying) return
        desiredPlaying = false
        stallDetector.onPlaybackPaused()
        if (archivePlayback != null) saveArchivePlaybackPosition()
        silenceScrobbleOutput(System.currentTimeMillis())
        vlcControl { this.stop() }
        update {
            it.copy(
                nowPlaying = it.nowPlaying.copy(
                    playbackState = "Error",
                    error = message,
                    isPlaying = false,
                    isPaused = false
                ),
                archiveError = if (archivePlayback != null) message else it.archiveError,
                archiveSaved = archiveSavedUi()
            )
        }
    }

    /** Stops the playback of a broadcast and writes the place of the listener. */
    private fun stopArchivePlayback() {
        if (archivePlayback == null) return
        // The ticker already publishes the playhead. Reading libVLC here would
        // put a native call back on the click that is trying to leave playback.
        saveArchivePlaybackPosition()
        archivePlayback = null
        archiveActiveTrackKey = ""
        update {
            it.copy(
                archivePlaying = null,
                archiveTracks = emptyList(),
                archiveCurrentTrackIndex = null,
                archivePositionMs = 0L,
                archiveDurationMs = 0L,
                archiveSaved = archiveSavedUi()
            )
        }
    }

    // ------------------------------------------------- recording schedules

    private fun schedulesUi(): List<ScheduleUi> {
        val zone = TimeZone.getDefault()
        val now = System.currentTimeMillis()
        val locale = Locale.getDefault()
        synchronized(dataLock) {
            return schedules.sortedWith(compareBy({ it.startMinuteOfDay }, { it.uid })).map { s ->
                val next = ScheduleOccurrence.nextFireAt(s.getKind(), s.startMinuteOfDay, s.daysOfWeek,
                    s.oneTimeAt, now, zone)
                val time = ScheduleText.timeOfDay(s.startMinuteOfDay, locale)
                val whenText = when (s.getKind()) {
                    ScheduleKind.ONE_TIME -> ScheduleText.dateTime(s.oneTimeAt, locale)
                    ScheduleKind.WEEKLY -> time + " · " + ScheduleText.daysOfWeek(s.daysOfWeek, locale)
                    else -> time + " · every day"
                }
                val summary = buildString {
                    append(whenText)
                    append(" · ")
                    append(s.durationMinutes)
                    append(" min")
                    if (s.title.isNotBlank()) {
                        append(" · ")
                        append(s.title)
                    }
                    if (s.lastResult != ScheduleResult.NONE.code) {
                        append(" · last: ")
                        append(s.getLastResult().name.lowercase(Locale.ROOT).replace('_', ' '))
                    }
                }
                ScheduleUi(
                    uid = s.uid,
                    stationKey = s.stationUuid,
                    stationName = s.stationName,
                    streamUrl = s.streamUrl,
                    title = s.title,
                    kind = s.getKind().name,
                    hour = s.startMinuteOfDay / 60,
                    minute = s.startMinuteOfDay % 60,
                    durationMinutes = s.durationMinutes,
                    daysOfWeek = s.daysOfWeek,
                    enabled = s.enabled,
                    paddingBeforeSeconds = s.paddingBeforeSeconds,
                    paddingAfterSeconds = s.paddingAfterSeconds,
                    lastResult = s.getLastResult().name,
                    lastStartedAt = s.lastStartedAt,
                    lastRecordingName = s.lastRecordingName,
                    inProgress = s.inProgress || recordingSession?.scheduleUid == s.uid,
                    summary = summary,
                    nextFireAtMillis = if (next == ScheduleOccurrence.NONE) 0L else next
                )
            }
        }
    }

    override fun saveSchedule(schedule: ScheduleUi) {
        val kind = try {
            ScheduleKind.valueOf(schedule.kind.trim().uppercase(Locale.ROOT))
        } catch (_: Throwable) {
            ScheduleKind.DAILY
        }
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val minute = (schedule.hour.coerceIn(0, 23)) * 60 + schedule.minute.coerceIn(0, 59)
        var stationKey = schedule.stationKey.trim()
        var stationName = schedule.stationName.trim()
        var streamUrl = schedule.streamUrl.trim()
        catalog[stationKey]?.let { station ->
            if (stationName.isBlank()) stationName = station.name
            if (streamUrl.isBlank()) streamUrl = station.playbackUrl
        }
        if (streamUrl.isBlank()) {
            update { it.copy(schedules = schedulesUi(), statusMessage = "Choose a station or enter a stream URL") }
            return
        }
        if (stationKey.isBlank()) stationKey = streamUrl
        synchronized(dataLock) {
            val existing = if (schedule.uid != 0) schedules.firstOrNull { it.uid == schedule.uid } else null
            val s = existing ?: ScheduledRecording()
            if (existing == null) {
                s.uid = (schedules.maxOfOrNull { it.uid } ?: 0) + 1
                s.createdAt = now
                schedules.add(s)
            }
            s.stationUuid = stationKey
            s.stationName = stationName
            s.streamUrl = streamUrl
            s.title = schedule.title.trim()
            s.setKind(kind)
            s.startMinuteOfDay = minute
            s.durationMinutes = schedule.durationMinutes.coerceIn(1, 24 * 60)
            s.daysOfWeek = schedule.daysOfWeek
            s.enabled = schedule.enabled
            s.paddingBeforeSeconds = schedule.paddingBeforeSeconds.coerceIn(0, 600)
            s.paddingAfterSeconds = schedule.paddingAfterSeconds.coerceIn(0, 600)
            if (kind == ScheduleKind.ONE_TIME) {
                if (existing == null || s.oneTimeAt <= now) {
                    s.oneTimeAt = ScheduleOccurrence.nextTimeOfDay(minute, now, zone)
                }
            } else {
                s.oneTimeAt = 0L
            }
            store.saveSchedules(schedules)
        }
        registerOsTask(scheduleUidOrNull(schedules, schedule.uid))
        update { it.copy(schedules = schedulesUi(), statusMessage = "Recording schedule saved") }
    }

    /** The uid of the schedule that was just saved (newest match). */
    private fun scheduleUidOrNull(schedules: List<ScheduledRecording>, uid: Int): Int {
        if (uid != 0) return uid
        return schedules.maxByOrNull { it.createdAt }?.uid ?: schedules.maxOfOrNull { it.uid } ?: 0
    }

    /**
     * Registers the firing times of a schedule with the operating system, so
     * the recording happens even when the desktop app is closed. On a
     * development run (no packaged executable) the in-app timers remain the
     * only mechanism and the note says so.
     */
    private fun registerOsTask(uid: Int) {
        if (uid <= 0) return
        synchronized(this) {
            val schedule = synchronized(dataLock) { schedules.firstOrNull { it.uid == uid } } ?: return
            if (!schedule.enabled || !schedule.isUsable()) {
                unregisterOsTask(uid)
                return
            }
            if (osScheduler.canRegister()) {
                val error = osScheduler.register(schedule, java.time.ZoneId.systemDefault())
                osSchedulerNote = if (error == null) {
                    "This recording runs even when RadioDroid is closed."
                } else {
                    "This recording cannot run when RadioDroid is closed. It still runs while the app is open."
                }
                diagnostics.summary("Schedule", "os_task", mapOf(
                    "uid" to uid.toString(),
                    "result" to if (error == null) "registered" else "failed"
                ))
            } else {
                osSchedulerNote = OsRecordingScheduler.describe(osScheduler, registeredOsTaskCount())
            }
            update { s -> s.copy(osSchedulingNote = osSchedulerNote) }
        }
    }

    private fun unregisterOsTask(uid: Int) {
        if (uid <= 0) return
        if (!osScheduler.canRegister()) return
        val error = osScheduler.unregister(uid)
        if (error != null) {
            diagnostics.summary("Schedule", "os_task", mapOf(
                "uid" to uid.toString(), "result" to "unregister-failed"
            ))
        } else {
            diagnostics.summary("Schedule", "os_task", mapOf(
                "uid" to uid.toString(), "result" to "unregistered"
            ))
        }
    }

    /** How many OS tasks of the current schedules are registered. */
    fun registeredOsTaskCount(): Int {
        if (!osScheduler.canRegister()) return 0
        val uids = synchronized(dataLock) { schedules.map { it.uid } }
        return uids.count { osScheduler.registered(it) }
    }

    /** The OS scheduling status for the settings screen. */
    fun osSchedulingDescription(): String {
        return osSchedulerNote.ifBlank {
            OsRecordingScheduler.describe(osScheduler, registeredOsTaskCount())
        }
    }

    override fun deleteSchedule(uid: Int) {
        if (recordingSession?.scheduleUid == uid) stopRecording()
        synchronized(dataLock) {
            schedules.removeAll { it.uid == uid }
            store.saveSchedules(schedules)
        }
        unregisterOsTask(uid)
        update { it.copy(schedules = schedulesUi(), statusMessage = "Recording schedule deleted") }
    }

    override fun toggleSchedule(uid: Int, enabled: Boolean) {
        synchronized(dataLock) {
            schedules.firstOrNull { it.uid == uid }?.enabled = enabled
            store.saveSchedules(schedules)
        }
        registerOsTask(uid)
        update { it.copy(schedules = schedulesUi()) }
    }

    override fun runScheduleNow(uid: Int) {
        val schedule = synchronized(dataLock) { schedules.firstOrNull { it.uid == uid } } ?: return
        val station = stationForSchedule(schedule)
        val now = System.currentTimeMillis()
        val stopAt = now + schedule.durationMinutes * 60_000L + schedule.paddingAfterSeconds * 1000L
        val title = if (schedule.title.isBlank()) schedule.stationName else schedule.title
        if (beginRecording(station, title, schedule.uid, stopAt, manual = false)) {
            synchronized(dataLock) {
                schedule.inProgress = true
                schedule.lastStartedAt = now
                store.saveSchedules(schedules)
            }
            update { it.copy(schedules = schedulesUi()) }
        }
    }

    private fun stationForSchedule(schedule: ScheduledRecording): DesktopStation {
        catalog[schedule.stationUuid]?.let { return it }
        val station = DesktopStation.fromJson(JSONObject()
            .put("stationuuid", schedule.stationUuid)
            .put("name", schedule.stationName.ifBlank { schedule.stationUuid })
            .put("url", schedule.streamUrl)
            .put("url_resolved", schedule.streamUrl))
        catalog[station.key()] = station
        return station
    }

    // -------------------------------------------------------------- alarms

    private fun alarmsUi(): List<AlarmUi> {
        val zone = TimeZone.getDefault()
        val now = System.currentTimeMillis()
        val locale = Locale.getDefault()
        synchronized(dataLock) {
            return alarms.sortedWith(compareBy({ it.minuteOfDay() }, { it.id })).map { a ->
                val next = a.nextFireAt(now, zone)
                val time = String.format(Locale.US, "%02d:%02d", a.hour, a.minute)
                val days = if (!a.repeating) "Once"
                else if (a.weekDays == 0 || a.weekDays == ScheduleOccurrence.EVERY_DAY) "Every day"
                else ScheduleOccurrenceDays.shortNames(a.weekDays, locale)
                AlarmUi(
                    id = a.id,
                    stationKey = a.stationKey,
                    stationName = a.stationName,
                    streamUrl = a.streamUrl,
                    hour = a.hour,
                    minute = a.minute,
                    repeating = a.repeating,
                    weekDays = a.weekDays,
                    enabled = a.enabled,
                    summary = "$time · $days · ${a.stationName.ifBlank { a.streamUrl }}",
                    nextFireAtMillis = if (next == ScheduleOccurrence.NONE) 0L else next
                )
            }
        }
    }

    override fun saveAlarm(alarm: AlarmUi) {
        var stationKey = alarm.stationKey.trim()
        var stationName = alarm.stationName.trim()
        var streamUrl = alarm.streamUrl.trim()
        catalog[stationKey]?.let { station ->
            if (stationName.isBlank()) stationName = station.name
            if (streamUrl.isBlank()) streamUrl = station.playbackUrl
        }
        if (streamUrl.isBlank()) {
            update { it.copy(alarms = alarmsUi(), statusMessage = "Choose a station or enter a stream URL") }
            return
        }
        if (stationKey.isBlank()) stationKey = streamUrl
        synchronized(dataLock) {
            val existing = if (alarm.id != 0) alarms.firstOrNull { it.id == alarm.id } else null
            val a = existing ?: DesktopAlarm()
            if (existing == null) {
                a.id = (alarms.maxOfOrNull { it.id } ?: 0) + 1
                alarms.add(a)
            }
            a.stationKey = stationKey
            a.stationName = stationName
            a.streamUrl = streamUrl
            a.hour = alarm.hour.coerceIn(0, 23)
            a.minute = alarm.minute.coerceIn(0, 59)
            a.repeating = alarm.repeating
            a.weekDays = alarm.weekDays
            a.enabled = alarm.enabled
            store.saveAlarms(alarms)
        }
        update { it.copy(alarms = alarmsUi(), statusMessage = "Alarm saved") }
    }

    override fun deleteAlarm(id: Int) {
        synchronized(dataLock) {
            alarms.removeAll { it.id == id }
            store.saveAlarms(alarms)
        }
        update { it.copy(alarms = alarmsUi(), statusMessage = "Alarm deleted") }
    }

    override fun toggleAlarm(id: Int, enabled: Boolean) {
        synchronized(dataLock) {
            alarms.firstOrNull { it.id == id }?.enabled = enabled
            store.saveAlarms(alarms)
        }
        update { it.copy(alarms = alarmsUi()) }
    }

    // ---------------------------------------------------- import/add station

    override fun importFromFile() {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Import stations from playlist"
        chooser.fileFilter = FileNameExtensionFilter("Playlists (*.m3u, *.m3u8, *.pls, *.opml, *.json)", "m3u", "m3u8", "pls", "opml", "json")
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return
        val file = chooser.selectedFile ?: return
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                if (bytes.size > 4 * 1024 * 1024) {
                    update { it.copy(importNote = "Playlist is larger than 4 MB", statusMessage = "Import failed") }
                    return@launch
                }
                val text = String(bytes, Charsets.UTF_8)
                val summary = importContent(text, null, file.name)
                update { it.copy(importNote = summary, statusMessage = summary) }
            } catch (failure: Throwable) {
                diagnostics.log(net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.WARN,
                    "Import", "Playlist file import failed: $failure")
                val message = "The playlist file could not be read."
                update { it.copy(importNote = message, statusMessage = message) }
            }
        }
    }

    override fun importFromUrl(url: String) {
        val target = url.trim().toHttpUrlOrNull()
        if (target == null || (target.scheme != "http" && target.scheme != "https")) {
            update { it.copy(importNote = "Enter a valid playlist address", statusMessage = "Import failed") }
            return
        }
        scope.launch {
            var fetchedText: String? = null
            var fetchedUrl: String? = null
            var fetchError: String? = null
            try {
                withContext(Dispatchers.IO) {
                    val client = http.newBuilder().callTimeout(25, TimeUnit.SECONDS).build()
                    val request = Request.Builder().url(target)
                        .header("User-Agent", "RadioDroidDesktop/1.0")
                        .header("Accept", "*/*").get().build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful || response.body == null) {
                            fetchError = "The server refused the playlist."
                        } else {
                            val body = response.body!!
                            if (body.source().request(4L * 1024 * 1024 + 1)) {
                                fetchError = "Playlist is larger than 4 MB"
                            } else {
                                fetchedText = body.string()
                                fetchedUrl = response.request.url.toString()
                            }
                        }
                    }
                }
            } catch (failure: Throwable) {
                diagnostics.log(net.programmierecke.radiodroid2.logging.DiagnosticsLog.Severity.WARN,
                    "Import", "Playlist download failed: $failure")
                fetchError = "The playlist address could not be reached."
            }
            val text = fetchedText
            if (text == null) {
                val message = fetchError ?: "The playlist could not be imported. Check the address and try again."
                update { it.copy(importNote = message, statusMessage = message) }
                return@launch
            }
            val summary = importContent(text, fetchedUrl, "URL playlist")
            update { it.copy(importNote = summary, statusMessage = summary) }
        }
    }

    /**
     * The Xtream Codes workflow, as on Android: the account is asked, the live
     * catalogue is read (with its category labels), and the stations land in
     * Imported Stations and in the folder tree under "Imported Playlists" -
     * one folder per server (named by its host), one sub-folder per category.
     * The account itself is never stored.
     */
    override fun importFromXtream(server: String, username: String, password: String) {
        val credentials = XtreamCredentials(server, username, password)
        if (!credentials.isComplete) {
            update {
                it.copy(
                    importNote = "The Xtream server did not accept the address or the account.",
                    statusMessage = "Xtream import failed"
                )
            }
            return
        }
        update { it.copy(importNote = "Reading the Xtream account...", statusMessage = "Xtream import started") }
        scope.launch {
            val client = XtreamClient(XtreamClient.withTimeouts(http), credentials)
            var error: String? = null
            var stations: List<ImportStation> = emptyList()
            try {
                if (!client.authenticate()) {
                    error = "The Xtream server did not accept the address or the account."
                } else {
                    stations = client.getLiveCatalog()
                }
            } catch (failure: XtreamException) {
                error = when (failure.kind) {
                    XtreamException.Kind.NETWORK ->
                        "Could not reach the Xtream server. Check the connection and server address."
                    XtreamException.Kind.HTTP ->
                        "The Xtream server refused the request."
                    else -> "The server did not return a compatible station list."
                }
            } catch (_: Throwable) {
                error = "The server did not return a compatible station list."
            }
            if (error != null) {
                diagnostics.summary("Import", "xtream", mapOf("result" to "failed"))
                update { it.copy(importNote = error, statusMessage = "Xtream import failed") }
                return@launch
            }
            if (stations.isEmpty()) {
                diagnostics.summary("Import", "xtream", mapOf("result" to "empty"))
                update {
                    it.copy(
                        importNote = "The account holds no live stations.",
                        statusMessage = "Xtream import found nothing"
                    )
                }
                return@launch
            }
            // The folder name of the source is the host of the server, so two
            // accounts of one server stay apart. The address itself never
            // reaches the log.
            val sourceName = try {
                java.net.URI(credentials.baseUrl).host ?: credentials.baseUrl
            } catch (_: Throwable) {
                credentials.baseUrl
            }
            val summary = importStationsIntoFolders(stations, sourceName)
            diagnostics.summary("Import", "xtream", mapOf(
                "parsed" to stations.size.toString(), "added" to summary.first.toString(),
                "updated" to summary.second.toString(), "destination" to "xtream"
            ))
            update {
                it.copy(
                    importNote = "Imported ${summary.first} and updated ${summary.second} stations " +
                        "from the Xtream account (${stations.size} channels read)",
                    statusMessage = "Xtream import finished"
                )
            }
        }
    }

    /**
     * The four Radio Browser lists (Top Vote, Changed Lately, Top Click,
     * Currently Heard) as one import with one sub-folder per category,
     * exactly the "Top categories" source of the Android import screen.
     */
    override fun importTopCategories() {
        update { it.copy(importNote = "Reading the top categories...", statusMessage = "Top categories started") }
        scope.launch {
            val kinds = listOf(
                RadioBrowserClient.BrowseMode.TOP_VOTE to "Top Vote",
                RadioBrowserClient.BrowseMode.CHANGED_LATELY to "Changed Lately",
                RadioBrowserClient.BrowseMode.TOP_CLICK to "Top Click",
                RadioBrowserClient.BrowseMode.TRENDING to "Currently Heard"
            )
            val all = ArrayList<ImportStation>()
            for ((mode, label) in kinds) {
                val result = try {
                    withContext(Dispatchers.IO) { directory.browse(mode, "") }
                } catch (_: Throwable) {
                    null
                }
                if (result == null || result.error != null) continue
                for (station in result.stations) {
                    all.add(ImportStation().apply {
                        name = station.name
                        streamUrl = station.playbackUrl
                        logoUrl = station.favicon
                        bitrate = station.bitrate
                        codec = station.codec
                        country = station.country
                        language = station.language
                        tags = station.tags
                        group = label
                        hls = station.isHls
                        radioBrowserUuid = station.key()
                    })
                }
            }
            if (all.isEmpty()) {
                diagnostics.summary("Import", "top_categories", mapOf("result" to "failed"))
                update {
                    it.copy(
                        importNote = "The top categories could not be read",
                        statusMessage = "Top categories failed"
                    )
                }
                return@launch
            }
            val summary = importStationsIntoFolders(all, "Top Categories")
            diagnostics.summary("Import", "top_categories", mapOf(
                "parsed" to all.size.toString(), "added" to summary.first.toString(),
                "updated" to summary.second.toString()
            ))
            update {
                it.copy(
                    importNote = "Imported ${summary.first} and updated ${summary.second} stations " +
                        "from the top categories (${all.size} stations read)",
                    statusMessage = "Top categories finished"
                )
            }
        }
    }

    /**
     * Merges parsed stations into Imported Stations and the folder tree under
     * "Imported Playlists": one folder per [sourceName], one sub-folder per
     * station group (category). A station that already exists keeps its
     * place; its name, logo and address are refreshed. Nothing the user moved
     * elsewhere is dragged back into the tree.
     */
    private fun importStationsIntoFolders(stations: List<ImportStation>, sourceName: String): Pair<Int, Int> {
        var added = 0
        var updated = 0
        synchronized(foldersLock) {
            val root = findOrCreateFolder(null, "Imported Playlists")
            val sourceFolder = findOrCreateFolder(root?.id, sourceName)
            for (entry in stations) {
                if (!entry.isUsable()) continue
                entry.ensureUuid()
                val station = DesktopStation.fromJson(JSONObject()
                    .put("stationuuid", entry.stationUuid)
                    .put("name", entry.getDisplayName())
                    .put("url", entry.streamUrl)
                    .put("url_resolved", entry.streamUrl)
                    .put("homepage", "")
                    .put("favicon", entry.logoUrl ?: "")
                    .put("tags", entry.tags ?: "")
                    .put("country", entry.country ?: "")
                    .put("language", entry.language ?: "")
                    .put("codec", entry.codec ?: "")
                    .put("bitrate", entry.bitrate)
                    .put("lastcheckok", 1)
                    .put("hls", if (entry.hls) 1 else 0))
                synchronized(dataLock) {
                    val existingIndex = importedStations.indexOfFirst { it.key() == station.key() }
                    if (existingIndex < 0) {
                        importedStations.add(station)
                        importedKeys.add(station.key())
                        catalog[station.key()] = station
                        added++
                    } else {
                        // A re-import refreshes name, logo and address in place
                        // and keeps the position in the list.
                        importedStations[existingIndex] = station
                        catalog[station.key()] = station
                        updated++
                    }
                }
                val group = entry.group.trim()
                if (group.isNotEmpty() && sourceFolder != null) {
                    val categoryFolder = findOrCreateFolder(sourceFolder.id, group)
                    if (categoryFolder != null) {
                        folderAssignments[station.key()] = categoryFolder.id
                    }
                }
            }
            store.saveFolders(folders)
            store.saveFolderAssignments(folderAssignments)
        }
        synchronized(dataLock) { store.saveImportedStations(importedStations) }
        update {
            it.copy(
                importedStations = importedStationsUi(),
                folders = foldersUi(),
                folderAssignments = synchronized(foldersLock) { LinkedHashMap(folderAssignments) },
                stations = if (it.browseKind == BrowseKind.LOCAL) localStationsUi() else it.stations
            )
        }
        return added to updated
    }

    /** Finds a folder by name under a parent, or creates it. */
    private fun findOrCreateFolder(parentId: String?, name: String): FavoriteFolder? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        folders.firstOrNull {
            it.parentId == parentId && it.name.equals(clean, ignoreCase = true)
        }?.let { return it }
        return FolderManager.create(folders, clean, parentId)
    }

    private fun importContent(text: String, baseUrl: String?, fileNameHint: String?): String {
        val format = PlaylistFormatDetector.detect(text, fileNameHint)
        val candidates = ArrayList<DesktopStation>()
        var skipped = 0
        if (format == PlaylistFormat.UNKNOWN) {
            return "Unrecognised playlist format (supported: M3U, PLS, OPML, JSON)"
        }
        if (format == PlaylistFormat.JSON) {
            candidates.addAll(RadioBrowserClient.parseStations(text))
        } else {
            val parsed: List<ImportStation> = try {
                when (format) {
                    PlaylistFormat.M3U -> M3uImportParser.parse(text, baseUrl)
                    PlaylistFormat.PLS -> PlsImportParser.parse(text, baseUrl)
                    PlaylistFormat.OPML -> OpmlImportParser.parse(text, baseUrl)
                    else -> emptyList()
                }
            } catch (_: Throwable) {
                emptyList()
            }
            for (entry in parsed) {
                if (!entry.isUsable()) { skipped++; continue }
                entry.ensureUuid()
                val station = DesktopStation.fromJson(JSONObject()
                    .put("stationuuid", entry.stationUuid)
                    .put("name", entry.getDisplayName())
                    .put("url", entry.streamUrl)
                    .put("url_resolved", entry.streamUrl)
                    .put("homepage", "")
                    .put("favicon", entry.logoUrl ?: "")
                    .put("tags", entry.tags ?: "")
                    .put("country", entry.country ?: "")
                    .put("language", entry.language ?: "")
                    .put("codec", entry.codec ?: "")
                    .put("bitrate", entry.bitrate)
                    .put("lastcheckok", 1)
                    .put("hls", if (entry.hls) 1 else 0))
                candidates.add(station)
            }
        }
        var added = 0
        synchronized(dataLock) {
            val existingKeys = importedStations.map { it.key().lowercase() }.toMutableSet()
            val existingStreams = importedStations.map { it.playbackUrl.trim().lowercase() }.toMutableSet()
            for (station in candidates) {
                val key = station.key().lowercase()
                val stream = station.playbackUrl.trim().lowercase()
                if (key.isEmpty() || key in existingKeys || stream in existingStreams) {
                    skipped++
                    continue
                }
                importedStations.add(station)
                importedKeys.add(station.key())
                catalog[station.key()] = station
                existingKeys.add(key)
                existingStreams.add(stream)
                added++
            }
            if (added > 0) store.saveImportedStations(importedStations)
        }
        update {
            it.copy(
                importedStations = importedStationsUi(),
                stations = if (_state.value.tab == AppTab.IMPORTED || _state.value.browseKind == BrowseKind.LOCAL) {
                    if (_state.value.browseKind == BrowseKind.LOCAL) localStationsUi() else it.stations
                } else it.stations
            )
        }
        return "Imported $added stations from ${fileNameHint ?: "playlist"} (${format.key}); skipped $skipped"
    }

    override fun addStation(name: String, url: String, homepage: String) {
        val cleanName = name.trim()
        val parsed = url.trim().toHttpUrlOrNull()
        if (cleanName.isEmpty() || parsed == null || (parsed.scheme != "http" && parsed.scheme != "https")) {
            update { it.copy(importNote = "Enter a station name and a valid stream address", statusMessage = "Station not added") }
            return
        }
        val stream = parsed.toString()
        val hls = net.programmierecke.radiodroid2.importing.M3uImportParser.isHlsUrl(stream)
        val uuid = UUID.nameUUIDFromBytes("radiodroid-import:$stream".toByteArray(Charsets.UTF_8)).toString()
        synchronized(dataLock) {
            if (importedStations.any { it.playbackUrl.equals(stream, ignoreCase = true) || it.key() == uuid }) {
                update { it.copy(importNote = "That station is already in Imported Stations", statusMessage = "Station already imported") }
                return
            }
            val station = DesktopStation.fromJson(JSONObject()
                .put("stationuuid", uuid)
                .put("name", cleanName)
                .put("url", stream)
                .put("url_resolved", stream)
                .put("homepage", homepage.trim())
                .put("favicon", "")
                .put("hls", if (hls) 1 else 0)
                .put("lastcheckok", 1))
            importedStations.add(station)
            importedKeys.add(station.key())
            catalog[station.key()] = station
            store.saveImportedStations(importedStations)
        }
        val message = "Added station: $cleanName"
        update { it.copy(importedStations = importedStationsUi(), importNote = message, statusMessage = message) }
    }

    override fun removeImportedStation(key: String) {
        val wasCurrent = currentStation?.key() == key
        synchronized(dataLock) {
            importedStations.removeAll { it.key() == key }
            importedKeys.remove(key)
            store.saveImportedStations(importedStations)
        }
        val removedFavorite = synchronized(favoriteKeys) { favoriteKeys.remove(key) }
        if (removedFavorite) store.saveFavorites(favoriteKeys.mapNotNull { catalog[it] })
        synchronized(foldersLock) {
            folderAssignments.remove(key)
            store.saveFolderAssignments(folderAssignments)
        }
        catalog.remove(key)
        if (wasCurrent) stopPlayback()
        update {
            it.copy(
                importedStations = importedStationsUi(),
                favorites = favoriteStationsUi(),
                favoriteKeys = favoriteKeys.toSet(),
                folders = foldersUi(),
                folderAssignments = synchronized(foldersLock) { LinkedHashMap(folderAssignments) },
                statusMessage = "Imported station removed"
            )
        }
    }

    override fun setSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            sleepTimerEndsAt = 0L
            update { it.copy(sleepTimerRemainingSeconds = 0, statusMessage = "Sleep timer off") }
        } else {
            sleepTimerEndsAt = System.currentTimeMillis() + minutes * 60_000L
            update {
                it.copy(
                    sleepTimerRemainingSeconds = minutes * 60,
                    statusMessage = "Sleep timer set for $minutes min"
                )
            }
        }
    }

    private fun tickTimers(now: Long) {
        // Time shift buffer status for the recordings screen and the rewind.
        val spool = spoolFor(currentStation)
        val buffered = if (spool != null) TimeshiftSpool.bufferedMillis(spool) else 0L
        if (_state.value.timeshiftBufferedMillis / 500L != buffered / 500L
            || _state.value.timeshiftOn != (spool != null)
            || _state.value.nowPlaying.behindLive != behindLive
        ) {
            update { s ->
                s.copy(
                    timeshiftBufferedMillis = buffered,
                    timeshiftOn = spool != null,
                    nowPlaying = s.nowPlaying.copy(behindLive = behindLive)
                )
            }
        }
        // Sleep timer
        if (sleepTimerEndsAt > 0L) {
            val remaining = ((sleepTimerEndsAt - now + 999L) / 1000L).toInt().coerceAtLeast(0)
            if (remaining <= 0) {
                sleepTimerEndsAt = 0L
                update { it.copy(sleepTimerRemainingSeconds = 0, statusMessage = "Sleep timer stopped playback") }
                stopPlayback()
            } else if (remaining != _state.value.sleepTimerRemainingSeconds) {
                update { it.copy(sleepTimerRemainingSeconds = remaining) }
            }
        }
        // Recording elapsed display
        val active = recordingSession
        if (active != null) {
            val elapsed = ((now - active.record.startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
            val bytes = active.controls?.bytes() ?: 0L
            if (elapsed != _state.value.recordingElapsedSeconds || bytes != _state.value.recordingBytes) {
                update { it.copy(recordingElapsedSeconds = elapsed, recordingBytes = bytes) }
            }
            if (active.stopAtMillis > 0L && now >= active.stopAtMillis) {
                stopRecording()
            }
        }
        checkSchedules(now)
        checkAlarms(now)
        tickArchivePosition()
        tickSrm(now)
    }

    private fun checkSchedules(now: Long) {
        val zone = TimeZone.getDefault()
        val since = lastScheduleCheckAt
        lastScheduleCheckAt = now
        var changed = false
        synchronized(dataLock) {
            if (schedules.isEmpty()) return
            var nextDue: ScheduledRecording? = null
            var nextFire = 0L
            for (schedule in schedules) {
                if (!schedule.enabled || !schedule.isUsable() || schedule.inProgress) continue
                val next = ScheduleOccurrence.nextFireAt(schedule.getKind(), schedule.startMinuteOfDay,
                    schedule.daysOfWeek, schedule.oneTimeAt, since, zone)
                if (next == ScheduleOccurrence.NONE) continue
                val startAt = next - schedule.paddingBeforeSeconds * 1000L
                if (startAt <= now && next != schedule.lastStartedAt) {
                    if (nextDue == null || next < nextFire) {
                        nextDue = schedule
                        nextFire = next
                    }
                }
            }
            if (nextDue == null) return
            val schedule = nextDue!!
            schedule.lastStartedAt = nextFire
            diagnostics.summary("Schedule", "schedule_fire", mapOf(
                "uid" to schedule.uid.toString(),
                "station" to schedule.stationName,
                "at" to nextFire.toString()
            ))
            if (recordingSession != null) {
                schedule.lastResult = ScheduleResult.DEFERRED.code
                changed = true
                return@synchronized
            }
            val station = stationForSchedule(schedule)
            val stopAt = nextFire + schedule.durationMinutes * 60_000L + schedule.paddingAfterSeconds * 1000L
            val title = if (schedule.title.isBlank()) schedule.stationName else schedule.title
            val ok = beginRecording(station, title, schedule.uid, stopAt, manual = false)
            schedule.inProgress = ok
            if (!ok) schedule.lastResult = ScheduleResult.FAILED.code
            if (ok && schedule.getKind() == ScheduleKind.ONE_TIME) schedule.enabled = false
            changed = true
        }
        if (changed) {
            synchronized(dataLock) { store.saveSchedules(schedules) }
            update { it.copy(schedules = schedulesUi()) }
        }
    }

    private fun checkAlarms(now: Long) {
        val zone = TimeZone.getDefault()
        val since = lastAlarmCheckAt
        lastAlarmCheckAt = now
        var fired: DesktopAlarm? = null
        var fireAt = 0L
        synchronized(dataLock) {
            for (alarm in alarms) {
                if (!alarm.enabled) continue
                val next = alarm.nextFireAt(since, zone)
                if (next == ScheduleOccurrence.NONE || next > now || next <= since) continue
                fired = alarm
                fireAt = next
                break
            }
            val alarm = fired ?: return
            alarm.lastFiredAt = fireAt
            if (!alarm.repeating) alarm.enabled = false
            store.saveAlarms(alarms)
        }
        val alarm = fired ?: return
        val station = catalog[alarm.stationKey] ?: DesktopStation.fromJson(JSONObject()
            .put("stationuuid", alarm.stationKey)
            .put("name", alarm.stationName.ifBlank { alarm.stationKey })
            .put("url", alarm.streamUrl)
            .put("url_resolved", alarm.streamUrl)).also { catalog[it.key()] = it }
        update { it.copy(alarms = alarmsUi(), statusMessage = "Alarm: playing ${station.name}") }
        selectStation(station.key())
    }

    private object ScheduleOccurrenceDays {
        fun shortNames(mask: Int, locale: Locale): String {
            val bits = intArrayOf(ScheduleOccurrence.MONDAY, ScheduleOccurrence.TUESDAY,
                ScheduleOccurrence.WEDNESDAY, ScheduleOccurrence.THURSDAY, ScheduleOccurrence.FRIDAY,
                ScheduleOccurrence.SATURDAY, ScheduleOccurrence.SUNDAY)
            val names = ArrayList<String>()
            for (bit in bits) if ((mask and bit) != 0) names.add(ScheduleText.dayShortName(bit, locale))
            return if (names.isEmpty()) "No days" else names.joinToString(", ")
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun update(transform: (UiState) -> UiState) {
        _state.update(transform)
    }

    private fun isGenericStreamTitle(rawTitle: String, station: DesktopStation): Boolean {
        val title = rawTitle.trim()
        if (title.isEmpty()) return true
        if (title.equals(station.name.trim(), ignoreCase = true)) return true
        val lower = title.lowercase()
        if (lower in setOf("stream", "live", "unknown", "unknown - unknown", "radio", "no title")) return true
        // VLC falls back to the tail of the stream URL - the path, and for a
        // playlist URL also the query string. Neither is a song.
        try {
            val uri = java.net.URI(station.getPlaybackUrl())
            val path = (uri.path ?: "").trim('/').lowercase()
            if (path.isNotEmpty() && lower == path) return true
            val raw = station.getPlaybackUrl().lowercase()
            val afterLastSlash = raw.substringAfterLast('/')
            val afterLastQuestion = raw.substringAfter('?')
            if (afterLastSlash.isNotEmpty() && lower == afterLastSlash) return true
            if (afterLastQuestion.isNotEmpty() && lower == afterLastQuestion) return true
            if (lower.startsWith("?") && raw.contains(lower)) return true
        } catch (_: Throwable) {
            val path = try {
                java.net.URI(station.getPlaybackUrl()).path.orEmpty().trim('/').lowercase()
            } catch (_: Throwable) {
                ""
            }
            return path.isNotEmpty() && lower == path
        }
        return false
    }

    private fun settingsUi(): SettingsUi = SettingsUi(
        darkTheme = settings.darkTheme,
        lastFmEnabled = settings.lastFmEnabled,
        listenBrainzEnabled = settings.listenBrainzEnabled,
        useLastFmArtwork = settings.useLastFmArtwork,
        saveDataArtwork = settings.saveDataArtwork,
        preferredQuality = settings.preferredQuality,
        scrobbleRadioEnabled = settings.scrobbleRadioEnabled,
        srmEnabled = settings.srmEnabled,
        rewindEnabled = settings.rewindEnabled,
        rewindInMiniPlayer = settings.rewindInMiniPlayer,
        timeshiftMinutes = settings.timeshiftMinutes,
        prerecordSeconds = settings.prerecordSeconds,
        recordNameFormat = settings.recordNameFormat,
        equalizerEnabled = settings.equalizerEnabled,
        equalizerLevels = settings.equalizerLevels,
        equalizerPreamp = settings.equalizerPreamp,
        lyricsEnabled = settings.lyricsEnabled,
        minimumListeningSeconds = settings.minimumListeningSeconds,
        closeAction = settings.closeAction
    )

    private fun authUi(): AuthUi = AuthUi(
        lastFmHasApiKey = DesktopBuildConfig.lastFmApiKey().isNotBlank()
            && DesktopBuildConfig.lastFmApiSecret().isNotBlank(),
        lastFmUsername = credentials.lastFmUsername.ifBlank { settings.lastFmUsername },
        lastFmConnected = credentials.lastFmSessionKey.isNotBlank(),
        listenBrainzUsername = credentials.listenBrainzUsername.ifBlank { settings.listenBrainzUsername },
        listenBrainzConnected = credentials.listenBrainzToken.isNotBlank(),
        vaultDescription = vault.description,
        lastFmNote = iconNoteLfm,
        listenBrainzNote = iconNoteLb,
        busy = authBusy
    )

    private fun favoriteStationsUi(): List<StationUi> =
        synchronized(favoriteKeys) { favoriteKeys.mapNotNull { catalog[it]?.let { s -> stationToUi(s) } } }

    private fun importedStationsUi(): List<StationUi> =
        synchronized(dataLock) { importedStations.map { stationToUi(it) } }

    private fun historyUi(): List<HistoryUi> {
        synchronized(dataLock) {
            return history.asReversed().take(250).map {
                HistoryUi(it.stationId, it.stationName, it.artist, it.title, it.album,
                    it.source, it.rule, it.startedAtMillis)
            }
        }
    }

    private fun scrobbleUi(): List<ScrobbleUi> {
        synchronized(dataLock) {
            return scrobbles.asReversed().take(200).map {
                ScrobbleUi(it.timestampMillis, it.service, it.action, it.artist, it.title,
                    it.status, it.detail)
            }
        }
    }

    private fun stationToUi(station: DesktopStation): StationUi {
        val favicon = station.favicon
        val cached = if (favicon.isBlank()) {
            null
        } else {
            iconCache[favicon] ?: artwork.getCachedPath(favicon)?.also { path ->
                iconCache[favicon] = path
            }
        }
        if (favicon.isNotBlank() && cached == null && iconLoading.add(favicon)) {
            scope.launch {
                val path = try {
                    withContext(Dispatchers.IO) { artwork.fetchToCache(favicon) }
                } catch (_: Throwable) {
                    null
                }
                iconLoading.remove(favicon)
                if (path != null) {
                    iconCache[favicon] = path
                    update { s ->
                        s.copy(
                            stations = s.stations.map { if (it.favicon == favicon) it.copy(iconPath = path) else it },
                            favorites = s.favorites.map { if (it.favicon == favicon) it.copy(iconPath = path) else it },
                            importedStations = s.importedStations.map { if (it.favicon == favicon) it.copy(iconPath = path) else it }
                        )
                    }
                }
            }
        }
        return StationUi(
            key = station.key(),
            name = station.name,
            subtitle = station.describe(),
            tags = station.tags,
            country = station.country,
            countryCode = station.getCountryCode(),
            state = station.getState(),
            language = station.getLanguage(),
            codec = station.codec,
            bitrate = station.bitrate,
            votes = station.votes,
            clickCount = station.clickCount,
            hls = station.isHls,
            favicon = favicon,
            iconPath = cached,
            imported = importedKeys.contains(station.key())
        )
    }

    @Synchronized
    fun shutdown() {
        if (shutDown) return
        shutDown = true
        browseJob?.cancel()
        searchJob?.cancel()
        reconnectJob?.cancel()
        customJob?.cancel()
        discoveryJob?.cancel()
        sleepTimerEndsAt = 0L
        try {
            recordingSession?.controls?.stop()
            recordingSession?.icy?.stop()
        } catch (_: Throwable) {
        }
        try {
            icy.stop()
        } catch (_: Throwable) {
        }
        try {
            vlcControlExecutor.execute {
                try {
                    vlc.release()
                } catch (_: Throwable) {
                }
            }
            vlcControlExecutor.shutdown()
            if (!vlcControlExecutor.awaitTermination(2_500L, TimeUnit.MILLISECONDS)) {
                vlcControlExecutor.shutdownNow()
            }
        } catch (_: Throwable) {
            try {
                vlc.release()
            } catch (_: Throwable) {
            }
        }
        try {
            scrobbleEngine.shutdown()
        } catch (_: Throwable) {
        }
        try {
            resetSrm(clearMetadata = false)
            srmExecutor?.shutdownNow()
            srmExecutor = null
        } catch (_: Throwable) {
        }
        try {
            store.saveSettings(settings)
        } catch (_: Throwable) {
        }
        scope.cancel()
    }
}
