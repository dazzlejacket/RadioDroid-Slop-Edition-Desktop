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
import net.programmierecke.radiodroid2.desktop.core.RadioBrowserClient
import net.programmierecke.radiodroid2.desktop.core.ScrobbleEngine
import net.programmierecke.radiodroid2.desktop.core.ScrobbleRecord
import net.programmierecke.radiodroid2.players.exoplayer.ReconnectController
import net.programmierecke.radiodroid2.players.exoplayer.RetryPolicy
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataNormalizer
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient
import okhttp3.OkHttpClient
import java.io.File
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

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
        update {
            it.copy(
                nowPlaying = NowPlayingUi(
                    stationKey = station.key(),
                    stationName = station.name,
                    title = station.name,
                    playbackState = "Connecting",
                    minimumSeconds = settings.minimumListeningSeconds,
                    customActive = config?.mode == StationMetadataConfig.Mode.CUSTOM,
                    metadataNote = if (config?.mode == StationMetadataConfig.Mode.SRM_ONLY)
                        "SRM_ONLY is not available on desktop; using stream metadata." else ""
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

        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode != StationMetadataConfig.Mode.CUSTOM) {
            icy.start(station.playbackUrl, icyListenerFor(station, generation))
        } else {
            icy.stop()
        }
        startCustomPoller(station, mode)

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
            if (icyName.isNotBlank()) {
                update { s ->
                    s.copy(nowPlaying = s.nowPlaying.copy(
                        metadataNote = if (configs[station.key()]?.mode == StationMetadataConfig.Mode.SRM_ONLY)
                            "Stream reports: $icyName" else s.nowPlaying.metadataNote
                    ))
                }
            }
        }

        override fun onStreamTitle(streamTitle: String, streamUrl: String) {
            if (generation != activeGeneration) return
            if (currentStation?.key() != station.key()) return
            lastIcyActivityAt = System.currentTimeMillis()
            update { s -> s.copy(nowPlaying = s.nowPlaying.copy(streamTitle = streamTitle)) }
            val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
            if (mode == StationMetadataConfig.Mode.CUSTOM) return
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
        if (mode == StationMetadataConfig.Mode.CUSTOM) return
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
        val config = configs[station.key()] ?: return
        if (mode != StationMetadataConfig.Mode.CUSTOM || config.url.isBlank()) return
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

    private fun acceptMetadata(station: DesktopStation, result: MetadataPipeline.Result, artworkHint: String?) {
        val metadata = result.metadata
        val hasSong = metadata.hasSong()
        val now = System.currentTimeMillis()
        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        val modeNote = if (mode == StationMetadataConfig.Mode.SRM_ONLY)
            "SRM_ONLY is not available on desktop; using stream metadata." else ""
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
                customActive = mode == StationMetadataConfig.Mode.CUSTOM,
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
                        if (mode != StationMetadataConfig.Mode.CUSTOM) {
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
        s.darkTheme = settingsUi.darkTheme
        s.lastFmEnabled = settingsUi.lastFmEnabled
        s.listenBrainzEnabled = settingsUi.listenBrainzEnabled
        s.useLastFmArtwork = settingsUi.useLastFmArtwork
        s.minimumListeningSeconds = settingsUi.minimumListeningSeconds.coerceIn(1, 3600)
        scope.launch(Dispatchers.IO) { store.saveSettings(s) }
        reconfigureScrobble()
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
            update { s ->
                s.copy(nowPlaying = s.nowPlaying.copy(
                    customActive = mode == StationMetadataConfig.Mode.CUSTOM,
                    metadataNote = if (mode == StationMetadataConfig.Mode.SRM_ONLY)
                        "SRM_ONLY is not available on desktop; using stream metadata." else ""
                ))
            }
            customJob?.cancel()
            customJob = null
            startCustomPoller(station, mode)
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
            customJob?.cancel()
            customJob = null
            update { s ->
                s.copy(nowPlaying = s.nowPlaying.copy(customActive = false, metadataNote = ""))
            }
        }
    }

    override fun refreshMetadata() {
        val station = currentStation ?: return
        lastFedRawTitle = ""
        val generation = activeGeneration
        val mode = configs[station.key()]?.mode ?: StationMetadataConfig.Mode.AUTOMATIC
        if (mode == StationMetadataConfig.Mode.CUSTOM) {
            startCustomPoller(station, mode)
        } else if (generation != 0L) {
            icy.stop()
            icy.start(station.playbackUrl, icyListenerFor(station, generation))
        }
        val vlcTitle = try {
            vlc.readVlcTitle()
        } catch (_: Throwable) {
            ""
        }
        if (vlcTitle.isNotBlank() && mode != StationMetadataConfig.Mode.CUSTOM) {
            lastFedRawTitle = vlcTitle
            feedStreamTitle(station, vlcTitle)
        }
        update { it.copy(statusMessage = "Refreshing metadata...") }
    }

    override fun setNowPlayingExpanded(expanded: Boolean) {
        update { it.copy(nowPlayingExpanded = expanded) }
    }

    override fun clearStatus() {
        update { it.copy(statusMessage = null) }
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
