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
import net.programmierecke.radiodroid2.desktop.core.AppStore
import net.programmierecke.radiodroid2.desktop.core.ArtworkService
import net.programmierecke.radiodroid2.desktop.core.CustomMetadataService
import net.programmierecke.radiodroid2.desktop.core.DesktopBuildConfig
import net.programmierecke.radiodroid2.desktop.core.DesktopSettings
import net.programmierecke.radiodroid2.desktop.core.DesktopStation
import net.programmierecke.radiodroid2.desktop.core.HistoryEntry
import net.programmierecke.radiodroid2.desktop.core.IcyMetadataReader
import net.programmierecke.radiodroid2.desktop.core.MetadataPipeline
import net.programmierecke.radiodroid2.desktop.core.PortableBackupInterchange
import net.programmierecke.radiodroid2.desktop.core.RadioBrowserClient
import net.programmierecke.radiodroid2.desktop.core.ScrobbleEngine
import net.programmierecke.radiodroid2.desktop.core.ScrobbleRadioService
import net.programmierecke.radiodroid2.desktop.core.ScrobbleRecord
import net.programmierecke.radiodroid2.players.exoplayer.ReconnectController
import net.programmierecke.radiodroid2.players.exoplayer.RetryPolicy
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig
import net.programmierecke.radiodroid2.station.live.metadata.discovery.DiscoveryRegistry
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient
import okhttp3.OkHttpClient
import java.io.File
import java.net.NetworkInterface
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
    private val searcher = TrackMetadataSearcher(http)
    private val vault = CredentialVault(store.dataDir)

    @Volatile
    private var settings: DesktopSettings = store.loadSettings()
    @Volatile
    private var credentials: StoredCredentials = vault.load()
    private val configs: MutableMap<String, StationMetadataConfig> =
        java.util.Collections.synchronizedMap(LinkedHashMap(store.loadCustomConfigs()))
    private val favoriteKeys: MutableSet<String> =
        java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private val catalog = ConcurrentHashMap<String, DesktopStation>()

    private val dataLock = Any()
    private val history = ArrayList<HistoryEntry>()
    private val scrobbles = ArrayList<ScrobbleRecord>()

    private val reconnectController = ReconnectController(RetryPolicy())

    private val vlcListener = object : VlcAudioPlayer.Listener {
        override fun onVlcState(generation: Long, vlcState: VlcAudioPlayer.VlcState) {
            if (generation == 0L || generation != activeGeneration) return
            val now = System.currentTimeMillis()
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
                    reconnectController.onAudioProgress(System.nanoTime() / 1_000_000)
                    val wasPlaying = _state.value.nowPlaying.isPlaying
                    updatePlaybackState("Playing", true, false, clearError = true)
                    if (!wasPlaying) scrobbleEngine.onPlaybackChanged(true, now)
                }
                VlcAudioPlayer.VlcState.PAUSED -> {
                    updatePlaybackState("Paused", false, true)
                    scrobbleEngine.onPlaybackChanged(false, now)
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
                    if (!userPaused && desiredPlaying) {
                        handleFailure(generation, "The stream ended; reconnecting")
                    }
                }
                VlcAudioPlayer.VlcState.ERROR -> handleFailure(generation, "VLC reported a playback error")
            }
        }

        override fun onVlcError(generation: Long, message: String) {
            handleFailure(generation, message)
        }

        override fun onVlcTime(generation: Long, positionMs: Long) {
            // Live streams have no meaningful duration; wall time drives the
            // scrobble policy and reconnect stability window.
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
    private val scrobbleEngine = ScrobbleEngine(http, scrobbleListener)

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

        _state.value = UiState(
            stationsLoading = false,
            favorites = favoriteStationsUi(),
            favoriteKeys = favoriteKeys.toSet(),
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
            vlcError = vlc.initializationError
        )

        startTicker()
        browse(BrowseKind.TOP_CLICK)
    }

    // ---------------------------------------------------------------- playback

    override fun selectStation(key: String) {
        val station = catalog[key] ?: return
        stopHelpers()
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
            config?.isRecognitionOnly() == true -> StationMetadataConfig.desktopUnavailableNote()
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
                    metadataNote = initialNote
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
        icy.stop()
        vlc.stop()
        activeGeneration = generationCounter.incrementAndGet()
        failureHandledGeneration = -1L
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
        attemptStartedAt = System.currentTimeMillis()
        lastIcyActivityAt = 0L
        icyUnavailable = false

        val config = configs[station.key()]
        val mode = config?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode == StationMetadataConfig.Mode.SRM_ONLY) {
            // SRM_ONLY is disabled on desktop. It must never fall back to
            // channel/stream metadata, so no metadata source is started.
            icy.stop()
            customJob?.cancel()
            customJob = null
            discoveryJob?.cancel()
            discoveryJob = null
            discoveryActiveUntil = 0L
            discoveryEntryId = ""
            update { s ->
                if (s.nowPlaying.stationKey != station.key()) s
                else s.copy(nowPlaying = s.nowPlaying.copy(
                    metadataNote = StationMetadataConfig.desktopUnavailableNote(),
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
                icy.stop()
            }
            startCustomPoller(station, mode)
        }

        val started = vlc.play(station.playbackUrl, generation, settings.volume, settings.muted)
        if (!started) {
            handleFailure(generation, "VLC could not start this station")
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
                    s.copy(nowPlaying = s.nowPlaying.copy(metadataNote = "The stream ended its metadata session."))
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
        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode != StationMetadataConfig.Mode.AUTOMATIC) return
        if (System.currentTimeMillis() < discoveryActiveUntil) return
        if (isGenericStreamTitle(rawTitle, station)) return
        val now = System.currentTimeMillis()
        val result = pipeline.process(
            station.key(), station.name, rawTitle, "", "",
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
                        metadataNote = "Custom metadata endpoint unavailable; retrying..."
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

    private fun acceptMetadata(
        station: DesktopStation,
        result: MetadataPipeline.Result,
        artworkHint: String?,
        noteOverride: String? = null
    ) {
        val config = configs[station.key()]
        // SRM_ONLY is disabled on desktop: nothing, especially channel/stream
        // metadata, may be substituted for it.
        if (config?.isRecognitionOnly() == true) return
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

        val artist = if (hasSong) metadata.getSongArtist() else ""
        val title = if (hasSong) metadata.getSongTitle() else ""
        val album = if (hasSong) metadata.getAlbum() else ""

        scrobbleEngine.onTrackChanged(
            artist,
            if (hasSong) TrackMetadataNormalizer.scrobbleTitle(metadata) else "",
            album,
            station.key(),
            now,
            now
        )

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
        } else {
            requestArtwork(station, "", "", "", station.favicon, "station icon")
        }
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
        scope.launch {
            val pair = withContext(Dispatchers.IO) {
                var result: String? = null
                var source = ""
                if (!hintUrl.isNullOrBlank()) {
                    val path = artwork.fetchToCache(hintUrl)
                    if (path != null) {
                        result = path
                        source = hintNote ?: "provided artwork"
                    }
                }
                if (result == null && artist.isNotBlank() && title.isNotBlank()) {
                    val apiKey = DesktopBuildConfig.lastFmApiKey()
                    val useLastFm = settings.useLastFmArtwork && apiKey.isNotBlank()
                    try {
                        val cover = searcher.find(artist, title, album, apiKey, useLastFm)
                        val coverUrl = cover?.url.orEmpty()
                        if (coverUrl.isNotBlank() && !TrackMetadataSearcher.isPlaceholder(coverUrl)) {
                            val path = artwork.fetchToCache(coverUrl)
                            if (path != null) {
                                result = path
                                source = if (useLastFm) "Last.fm album art" else "MusicBrainz cover art"
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }
                if (result == null && station.favicon.isNotBlank()) {
                    val path = artwork.fetchToCache(station.favicon)
                    if (path != null) {
                        result = path
                        source = "station icon"
                    }
                }
                Pair(result, source)
            }
            if (requestId != artworkCounter.get()) return@launch
            val path = pair.first
            val note = when {
                path != null && pair.second.isNotBlank() -> "Artwork: ${pair.second}"
                path != null -> "Artwork cached"
                artist.isNotBlank() -> "No album artwork found for this track"
                else -> "No station artwork available"
            }
            update { s ->
                if (s.nowPlaying.stationKey != station.key()) s
                else s.copy(nowPlaying = s.nowPlaying.copy(artworkPath = path, artworkNote = note))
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
        val station = currentStation ?: return
        val now = System.currentTimeMillis()
        scrobbleEngine.onPlaybackChanged(false, now)
        reconnectController.onAudioInterrupted()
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
                val label = if (decision == ReconnectController.Decision.RETRY_PERIODIC)
                    "Reconnecting in ${seconds}s..." else "Reconnecting in ${seconds}s..."
                scheduleReconnect(station, delayMs, label, message)
            }
        }
    }

    private fun scheduleReconnect(station: DesktopStation, delayMs: Long, label: String, message: String) {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (shutDown || !desiredPlaying || userPaused) return@launch
            if (currentStation?.key() != station.key()) return@launch
            update { s ->
                s.copy(nowPlaying = s.nowPlaying.copy(
                    playbackState = label,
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
                    val station = currentStation
                    if (desiredPlaying && station != null && !userPaused) {
                        // Reconcile UI state with libVLC's real media state when
                        // an event was missed or reordered (Playing -> Buffering).
                        val observed = vlc.observedState()
                        if (observed == VlcAudioPlayer.VlcState.PLAYING
                            && !_state.value.nowPlaying.isPlaying
                            && !_state.value.nowPlaying.isPaused
                        ) {
                            val wasPlaying = _state.value.nowPlaying.isPlaying
                            reconnectController.onAudioProgress(System.nanoTime() / 1_000_000)
                            updatePlaybackState("Playing", true, false, clearError = true)
                            if (!wasPlaying) scrobbleEngine.onPlaybackChanged(true, now)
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
                        if (_state.value.nowPlaying.isPlaying) {
                            reconnectController.onAudioProgress(System.nanoTime() / 1_000_000)
                        }
                    }
                    val listened = scrobbleEngine.getListenedSeconds()
                    val minimum = settings.minimumListeningSeconds
                    if (_state.value.nowPlaying.listenedSeconds != listened
                        || _state.value.nowPlaying.minimumSeconds != minimum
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
        val station = currentStation ?: return
        val nowPlaying = _state.value.nowPlaying
        val now = System.currentTimeMillis()
        if (nowPlaying.isPlaying) {
            userPaused = true
            reconnectController.onUserPaused()
            vlc.setPaused(true)
            scrobbleEngine.onPlaybackChanged(false, now)
            updatePlaybackState("Paused", false, true)
        } else if (nowPlaying.isPaused) {
            userPaused = false
            reconnectController.onUserResumed()
            vlc.setPaused(false)
            scrobbleEngine.onPlaybackChanged(true, now)
            updatePlaybackState("Playing", true, false)
        } else if (nowPlaying.stationKey == null || nowPlaying.playbackState == "Stopped") {
            selectStation(station.key())
        } else if (!nowPlaying.isPlaying && !nowPlaying.isPaused && !desiredPlaying) {
            selectStation(station.key())
        }
    }

    override fun stopPlayback() {
        desiredPlaying = false
        userPaused = false
        reconnectJob?.cancel()
        reconnectJob = null
        customJob?.cancel()
        customJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryActiveUntil = 0L
        discoveryEntryId = ""
        icy.stop()
        vlc.stop()
        activeGeneration = generationCounter.incrementAndGet()
        failureHandledGeneration = -1L
        currentStation = null
        lastFedRawTitle = ""
        reconnectController.onUserStopped()
        scrobbleEngine.onPlaybackChanged(false, System.currentTimeMillis())
        scrobbleEngine.reset()
        pipeline.reset()
        update {
            it.copy(
                nowPlaying = NowPlayingUi(
                    playbackState = "Stopped",
                    minimumSeconds = settings.minimumListeningSeconds
                )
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
        icy.stop()
        vlc.stop()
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
    }

    override fun browse(kind: BrowseKind) {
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

    override fun search(query: String) {
        update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            val kind = if (_state.value.browseKind == BrowseKind.SEARCH) BrowseKind.TOP_CLICK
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
                    stations = if (result.stations.isEmpty()) it.stations else result.stations.map { s -> s.toUi() }
                )
            }
            return
        }
        result.stations.forEach { catalog[it.key()] = it }
        update {
            it.copy(
                stationsLoading = false,
                stationsError = null,
                stations = result.stations.map { s -> s.toUi() },
                stationsMirror = result.mirror,
                stationsFromCache = result.fromCache
            )
        }
    }

    private fun BrowseKind.toWire(): RadioBrowserClient.BrowseMode = when (this) {
        BrowseKind.TOP_CLICK -> RadioBrowserClient.BrowseMode.TOP_CLICK
        BrowseKind.TOP_VOTE -> RadioBrowserClient.BrowseMode.TOP_VOTE
        BrowseKind.TRENDING -> RadioBrowserClient.BrowseMode.TRENDING
        BrowseKind.SEARCH -> RadioBrowserClient.BrowseMode.SEARCH
    }

    override fun toggleFavorite(key: String) {
        val removed = favoriteKeys.remove(key)
        if (!removed) {
            val station = catalog[key] ?: return
            favoriteKeys.add(key)
        }
        val list = favoriteKeys.mapNotNull { catalog[it] }
        store.saveFavorites(list)
        update { it.copy(favorites = favoriteStationsUi(), favoriteKeys = favoriteKeys.toSet()) }
    }

    // ---------------------------------------------------------------- settings

    override fun setVolume(volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        val s = settings
        if (s.volume == clamped) return
        s.volume = clamped
        vlc.setVolume(clamped)
        update { it.copy(volume = clamped) }
        scope.launch(Dispatchers.IO) { store.saveSettings(s) }
    }

    override fun setMuted(muted: Boolean) {
        val s = settings
        if (s.muted == muted) return
        s.muted = muted
        vlc.setMuted(muted)
        update { it.copy(muted = muted) }
        scope.launch(Dispatchers.IO) { store.saveSettings(s) }
    }

    override fun updateSettings(settingsUi: SettingsUi) {
        val s = settings
        val discoveryChanged = s.scrobbleRadioEnabled != settingsUi.scrobbleRadioEnabled
        s.darkTheme = settingsUi.darkTheme
        s.lastFmEnabled = settingsUi.lastFmEnabled
        s.listenBrainzEnabled = settingsUi.listenBrainzEnabled
        s.useLastFmArtwork = settingsUi.useLastFmArtwork
        s.scrobbleRadioEnabled = settingsUi.scrobbleRadioEnabled
        s.minimumListeningSeconds = settingsUi.minimumListeningSeconds.coerceIn(1, 3600)
        scope.launch(Dispatchers.IO) { store.saveSettings(s) }
        reconfigureScrobble()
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
            iconNoteLfm = "Last.fm API key is not configured in this build."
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
            val valid = try {
                withContext(Dispatchers.IO) {
                    val client = if (base.isBlank()) ListenBrainzApiClient(http, token)
                    else ListenBrainzApiClient(http, token, base)
                    client.validateToken()
                }
            } catch (_: Throwable) {
                false
            }
            authBusy = false
            if (!valid) {
                iconNoteLb = "ListenBrainz rejected the token or was unreachable."
                update { it.copy(auth = authUi()) }
                return@launch
            }
            val user = username.trim()
            credentials = credentials.copy(listenBrainzToken = token, listenBrainzUsername = user)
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
                configured = configs.containsKey(key),
                note = if (configs.containsKey(key)) "" else "No custom metadata source saved for this station yet."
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
        if (!StationMetadataConfig.desktopAvailable(mode)) {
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
            update { it.copy(customMetadata = metadata.copy(note = "A custom endpoint URL is required for CUSTOM mode.")) }
            return
        }
        val config = try {
            StationMetadataConfig(
                mode, format, metadata.url, metadata.artist, metadata.title,
                metadata.album, metadata.artwork, metadata.timestamp,
                metadata.refreshSeconds, metadata.maxAgeSeconds
            )
        } catch (failure: IllegalArgumentException) {
            update { it.copy(customMetadata = metadata.copy(note = failure.message ?: "Invalid metadata source")) }
            return
        }
        configs[metadata.stationKey] = config
        store.saveCustomConfigs(configs)
        update {
            it.copy(
                customMetadata = it.customMetadata.copy(open = false, configured = true),
                statusMessage = "Metadata source saved"
            )
        }
        val station = currentStation
        if (station != null && station.key() == metadata.stationKey) {
            reconfigureMetadataSource(station)
        }
    }

    override fun removeCustomMetadata(stationKey: String) {
        configs.remove(stationKey)
        store.saveCustomConfigs(configs)
        update {
            it.copy(
                customMetadata = it.customMetadata.copy(open = false, configured = false),
                statusMessage = "Metadata source removed"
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
        if (!StationMetadataConfig.desktopAvailable(mode)) {
            update {
                it.copy(
                    nowPlaying = it.nowPlaying.copy(
                        metadataNote = StationMetadataConfig.desktopUnavailableNote()
                    ),
                    statusMessage = "Suzuki Recognition is not available on this desktop build"
                )
            }
            return
        }
        lastFedRawTitle = ""
        if (mode == StationMetadataConfig.Mode.CUSTOM) {
            startCustomPoller(station, mode)
        } else {
            reconfigureMetadataSource(station)
            val vlcTitle = try {
                vlc.readVlcTitle()
            } catch (_: Throwable) {
                ""
            }
            if (vlcTitle.isNotBlank() && mode == StationMetadataConfig.Mode.AUTOMATIC) {
                lastFedRawTitle = vlcTitle
                feedStreamTitle(station, vlcTitle)
            }
        }
        update { it.copy(statusMessage = "Refreshing metadata...") }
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
        icy.stop()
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
        val note = if (recognitionOnly) StationMetadataConfig.desktopUnavailableNote() else ""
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
            val message = "Backup export failed: ${failure.message ?: failure.javaClass.simpleName}"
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
            val message = "Backup import failed: ${failure.message ?: failure.javaClass.simpleName}"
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
        val bytes = PortableBackupInterchange.exportBackupZip(
            PortableBackupInterchange.ExportContent(favoriteSnapshot, historySnapshot, configSnapshot, settingsSnapshot)
        )
        file.absoluteFile.parentFile?.mkdirs()
        Files.write(file.toPath(), bytes)
        return "Exported ${favoriteSnapshot.size} favourites, ${historySnapshot.size} history entries, " +
            "${configSnapshot.size} metadata sources and settings to ${file.name}"
    }

    /** Imports a `.rdbackup` zip, raw backup.json or settings-only JSON; testable without a dialog. */
    fun importBackupFrom(file: File): String {
        val result = PortableBackupInterchange.parse(Files.readAllBytes(file.toPath()))
        return applyImportedBackup(result, file.name)
    }

    private fun applyImportedBackup(result: PortableBackupInterchange.ImportResult, fileName: String): String {
        var addedFavorites = 0
        var addedHistory = 0
        var addedConfigs = 0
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

        val patch = result.settings
        val s = settings
        var triedEnableWithoutAccount = false
        patch.darkTheme?.let { s.darkTheme = it }
        patch.useLastFmArtwork?.let { s.useLastFmArtwork = it }
        patch.scrobbleRadioEnabled?.let { s.scrobbleRadioEnabled = it }
        patch.minimumListeningSeconds?.let { s.minimumListeningSeconds = it.coerceIn(1, 3600) }
        patch.volume?.let {
            s.volume = it.coerceIn(0, 100)
            vlc.setVolume(s.volume)
        }
        patch.muted?.let {
            s.muted = it
            vlc.setMuted(s.muted)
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
            append("Imported $addedFavorites favourites, $addedHistory history entries, ")
            append("$addedConfigs metadata sources and ${result.settingsImported} settings from $fileName")
            if (notes.isNotEmpty()) {
                append(". ")
                append(notes.joinToString(" "))
            }
        }
        update {
            it.copy(
                favorites = favoriteStationsUi(),
                favoriteKeys = synchronized(favoriteKeys) { favoriteKeys.toSet() },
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

    /** Last ScrobbleRadio connector decision (diagnostics; no secrets/URLs). */
    fun discoveryDiagnostic(): String = discoveryDiagnostic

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
        // VLC falls back to the last path segment of the stream URL.
        val path = try {
            java.net.URI(station.getPlaybackUrl()).path.orEmpty().trim('/').lowercase()
        } catch (_: Throwable) {
            ""
        }
        return path.isNotEmpty() && lower == path
    }

    private fun settingsUi(): SettingsUi = SettingsUi(
        darkTheme = settings.darkTheme,
        lastFmEnabled = settings.lastFmEnabled,
        listenBrainzEnabled = settings.listenBrainzEnabled,
        useLastFmArtwork = settings.useLastFmArtwork,
        scrobbleRadioEnabled = settings.scrobbleRadioEnabled,
        minimumListeningSeconds = settings.minimumListeningSeconds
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
        favoriteKeys.mapNotNull { catalog[it]?.toUi() }

    private fun historyUi(): List<HistoryUi> {
        synchronized(dataLock) {
            return history.asReversed().take(250).map {
                HistoryUi(it.stationName, it.artist, it.title, it.album,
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

    private fun DesktopStation.toUi(): StationUi = StationUi(
        key = key(),
        name = name,
        subtitle = describe(),
        tags = tags,
        country = country,
        codec = codec,
        bitrate = bitrate,
        votes = votes,
        clickCount = clickCount,
        hls = isHls,
        favicon = favicon
    )

    @Synchronized
    fun shutdown() {
        if (shutDown) return
        shutDown = true
        browseJob?.cancel()
        searchJob?.cancel()
        reconnectJob?.cancel()
        customJob?.cancel()
        discoveryJob?.cancel()
        try {
            icy.stop()
        } catch (_: Throwable) {
        }
        try {
            vlc.release()
        } catch (_: Throwable) {
        }
        try {
            scrobbleEngine.shutdown()
        } catch (_: Throwable) {
        }
        try {
            store.saveSettings(settings)
        } catch (_: Throwable) {
        }
        scope.cancel()
    }
}
