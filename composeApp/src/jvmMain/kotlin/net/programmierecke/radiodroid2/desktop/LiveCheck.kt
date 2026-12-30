package net.programmierecke.radiodroid2.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.StateFlow
import net.programmierecke.radiodroid2.desktop.core.AppStore
import net.programmierecke.radiodroid2.desktop.core.DesktopBuildConfig
import net.programmierecke.radiodroid2.desktop.core.DesktopStation
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.exitProcess

/**
 * Headless live verification harness.
 *
 * It drives the real DesktopBackend (real Radio Browser directory, real
 * libVLC playback, real ICY metadata reader, real metadata normalizer and
 * real scrobble policy) against live internet radio. When capture-scrobble is
 * enabled, the Last.fm and ListenBrainz API endpoints are pointed at a local
 * HTTP capture server so the protocol traffic can be verified without a user
 * account (no real Last.fm/ListenBrainz account is contacted).
 *
 * Environment:
 *   LIVE_DURATION_SECONDS   how long to listen (default 120)
 *   LIVE_SEARCH             search Radio Browser before choosing a station
 *   LIVE_STATION_MATCH      substring of the station name to choose
 *   LIVE_STATION_INDEX      index into the result list (default 0)
 *   LIVE_MIN_SCROBBLE_SECONDS  override the 30 s scrobble minimum (default 30)
 *   LIVE_CAPTURE_SCROBBLE   "0" to use the real API endpoints (default "1")
 */
fun main() {
    val durationSeconds = System.getenv("LIVE_DURATION_SECONDS")?.toIntOrNull() ?: 120
    val searchQuery = System.getenv("LIVE_SEARCH").orEmpty().trim()
    val stationMatch = System.getenv("LIVE_STATION_MATCH").orEmpty().trim()
    val stationIndex = System.getenv("LIVE_STATION_INDEX")?.toIntOrNull() ?: 0
    val minScrobble = (System.getenv("LIVE_MIN_SCROBBLE_SECONDS")?.toIntOrNull() ?: 30).coerceAtLeast(1)
    val captureScrobble = System.getenv("LIVE_CAPTURE_SCROBBLE") != "0"
    val authCheck = System.getenv("LIVE_AUTH_CHECK") == "1"
    val authOnly = System.getenv("LIVE_AUTH_ONLY") == "1"
    val customCheck = System.getenv("LIVE_CUSTOM_CHECK") == "1"
    val reconnectAt = System.getenv("LIVE_RECONNECT_AT_SECONDS")?.toIntOrNull() ?: 0
    val srmCheck = System.getenv("LIVE_SRM_CHECK") == "1"
    val archivesCheck = System.getenv("LIVE_ARCHIVES_CHECK") == "1"
    val backupCheck = System.getenv("LIVE_BACKUP_CHECK") != "0"
    val recordingCheck = System.getenv("LIVE_RECORDING_CHECK") == "1"
    val parityCheck = System.getenv("LIVE_PARITY_CHECK") == "1"
    val scheduleCheck = System.getenv("LIVE_SCHEDULE_CHECK") == "1"
    val recordingStart = System.getenv("LIVE_RECORDING_START_SECONDS")?.toIntOrNull() ?: 3
    val recordingStop = System.getenv("LIVE_RECORDING_STOP_SECONDS")?.toIntOrNull() ?: 30
    val keepData = System.getenv("LIVE_KEEP_DATA") == "1"
    val stationUrl = System.getenv("LIVE_STATION_URL").orEmpty().trim()
    val kexpCheck = System.getenv("LIVE_KEXP_CHECK") == "1"
    val hlsRecordCheck = System.getenv("LIVE_HLS_RECORD_CHECK") == "1"
    val rewindCheck = System.getenv("LIVE_REWIND_CHECK") == "1"
    val headlessCheck = System.getenv("LIVE_HEADLESS_CHECK") == "1"
    val xtreamCheck = System.getenv("LIVE_XTREAM_CHECK") == "1"
    val equalizerCheck = System.getenv("LIVE_EQUALIZER_CHECK") == "1"
    val scrobbleOptOutCheck = System.getenv("LIVE_SCROBBLE_OPT_OUT") == "1"
    val scrobbleDisableAt = System.getenv("LIVE_SCROBBLE_DISABLE_AT_SECONDS")?.toIntOrNull() ?: 0
    if (srmCheck) {
        // SRM_ONLY now runs the real recognition engine when it is available:
        // the invariants are "no stream/channel metadata" and "only SRM-sourced
        // history"; a confirmed match is logged but not required within the
        // short window of a live check.
    }
    val effectiveCustomCheck = customCheck && !srmCheck

    val dataDir = Files.createTempDirectory("radiodroid-live-").toFile()
    System.setProperty("radiodroid.dataDir", dataDir.absolutePath)

    var captureServer: HttpServer? = null
    var customServer: HttpServer? = null
    val captured = Collections.synchronizedList(ArrayList<String>())
    if (captureScrobble || authCheck) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            handleCapture(exchange, captured)
        }
        server.start()
        captureServer = server
        val port = server.address.port
        System.setProperty("radiodroid.lastfm.apiBase", "http://127.0.0.1:$port/2.0/")
        System.setProperty("radiodroid.listenbrainz.apiBase", "http://127.0.0.1:$port/1/")
    }

    val store = AppStore(dataDir)
    val seeded = store.loadSettings()
    seeded.volume = 22
    seeded.muted = false
    seeded.useLastFmArtwork = true
    seeded.srmEnabled = srmCheck
    seeded.minimumListeningSeconds = minScrobble
    seeded.lastFmEnabled = captureScrobble
    seeded.listenBrainzEnabled = captureScrobble
    seeded.lastFmUsername = if (captureScrobble) "livecheck" else ""
    seeded.listenBrainzUsername = if (captureScrobble) "livecheck" else ""
    store.saveSettings(seeded)
    if (captureScrobble) {
        CredentialVault(dataDir).save(StoredCredentials(
            lastFmSessionKey = "livecheck-session-key",
            lastFmUsername = "livecheck",
            listenBrainzToken = "livecheck-token",
            listenBrainzUsername = "livecheck"
        ))
    }

    println("LIVE_CHECK start duration=${durationSeconds}s search='$searchQuery' match='$stationMatch' index=$stationIndex minScrobble=${minScrobble}s capture=$captureScrobble")
    println("LIVE_CHECK dataDir=${dataDir.absolutePath}")
    println("LIVE_CHECK lastFmKeyConfigured=${DesktopBuildConfig.lastFmApiKey().isNotBlank()}")

    val backend = DesktopBackend()
    var exitCode = 1
    var authResultOk = true
    var archivesResultOk = false
    try {
        waitUntil(20_000) { backend.state.value.vlcAvailable || backend.state.value.vlcError != null }
        val initial = backend.state.value
        println("LIVE_CHECK vlcAvailable=${initial.vlcAvailable} backend='${initial.vlcBackend}' error=${initial.vlcError}")
        println("LIVE_CHECK scrobbleRadioConnectors=${backend.scrobbleRadioConnectorCount()}")

        if (authCheck) {
            backend.connectLastFm("livecheck", "livecheck-password")
            waitUntil(20_000) {
                val auth = backend.state.value.auth
                auth.lastFmConnected || (!auth.busy && auth.lastFmNote.isNotBlank())
            }
            val afterLfm = backend.state.value.auth
            val lfmOk = afterLfm.lastFmConnected
            println("LIVE_CHECK auth lastFmConnected=$lfmOk vault='${afterLfm.vaultDescription}' note='${afterLfm.lastFmNote}'")

            backend.connectListenBrainz("livecheck", "livecheck-token")
            waitUntil(20_000) {
                val auth = backend.state.value.auth
                auth.listenBrainzConnected || (!auth.busy && auth.listenBrainzNote.isNotBlank())
            }
            val afterLb = backend.state.value.auth
            val lbOk = afterLb.listenBrainzConnected
            println("LIVE_CHECK auth listenBrainzConnected=$lbOk note='${afterLb.listenBrainzNote}'")

            val vaultFile = File(dataDir, "credentials.dat")
            val rawVault = if (vaultFile.isFile) String(vaultFile.readBytes(), Charsets.ISO_8859_1) else ""
            // DPAPI / owner-only fallback write credentials.dat; Keychain and
            // Secret Service keep the blob out of the file system entirely.
            val plaintextAbsent = !rawVault.contains("livecheck-session-key")
                && !rawVault.contains("livecheck-token") && !rawVault.contains("livecheck-password")
            val capturedKinds = summarizeCaptured(captured)
            val authTrafficObserved = capturedKinds.contains("lastfm-auth:1")
                && capturedKinds.contains("listenbrainz-validate:1")

            backend.disconnectLastFm()
            backend.disconnectListenBrainz()
            waitUntil(5_000) {
                val auth = backend.state.value.auth
                !auth.lastFmConnected && !auth.listenBrainzConnected
            }
            val afterDisconnect = backend.state.value.auth
            val disconnected = !afterDisconnect.lastFmConnected && !afterDisconnect.listenBrainzConnected
                && !vaultFile.isFile
            authResultOk = lfmOk && lbOk && plaintextAbsent && authTrafficObserved && disconnected
            println("LIVE_AUTH_RESULT ok=$authResultOk lastFmConnected=$lfmOk listenBrainzConnected=$lbOk plaintextAbsent=$plaintextAbsent vaultExists=${vaultFile.isFile} authTraffic=[$capturedKinds] disconnected=$disconnected")
            if (authOnly) {
                throw AuthOnlyDone()
            }
        }

        if (archivesCheck) {
            // The archives of the desktop, end to end through the same
            // backend that the screen calls: the directory of WFMU, the
            // episodes of one show, a real playback with a seek to a song
            // with a start time, the remembering of the place, an hour of
            // KEXP with its playlist, a browse of the Internet Archive and
            // the search over the historical broadcasts.
            val archivesOk = runArchivesCheck(backend, captured, minScrobble)
            archivesResultOk = archivesOk
            throw ArchivesOnlyDone()
        }

        waitUntil(35_000) { !backend.state.value.stationsLoading }
        if (searchQuery.isNotEmpty()) {
            backend.search(searchQuery)
            waitUntil(35_000) { !backend.state.value.stationsLoading && backend.state.value.browseKind == BrowseKind.SEARCH }
            Thread.sleep(300)
            waitUntil(15_000) { !backend.state.value.stationsLoading }
        }
        val directoryState = backend.state.value
        println("LIVE_CHECK directory stations=${directoryState.stations.size} mirror=${directoryState.stationsMirror} cached=${directoryState.stationsFromCache} error=${directoryState.stationsError}")
        directoryState.stations.take(10).forEachIndexed { index, station ->
            println("LIVE_CHECK station[$index] name='${station.name}' subtitle='${station.subtitle}' hls=${station.hls}")
        }

        var chosen: StationUi? = chooseStation(directoryState, stationMatch, stationIndex)
        if (stationUrl.isNotEmpty()) {
            // An explicit station URL (the Melodía and HLS verifications):
            // add it as a station and use it for the whole run.
            backend.addStation("Live Check Station", stationUrl, "")
            chosen = backend.state.value.importedStations.firstOrNull { it.name == "Live Check Station" }
            if (chosen == null) {
                println("LIVE_CHECK_RESULT ok=false reason=could-not-add-station-url")
                return
            }
            println("LIVE_CHECK stationUrl added key='${chosen!!.key}' hls=${chosen!!.hls}")
        }
        val station = chosen ?: run {
            println("LIVE_CHECK_RESULT ok=false reason=no-matching-station")
            return
        }
        println("LIVE_CHECK selected name='${station.name}' subtitle='${station.subtitle}'")

        if (srmCheck) {
            // Simulate an existing SRM_ONLY per-station config (as imported
            // from an Android backup) before playback starts. The config is
            // seeded through the portable backup importer.
            val srmConfig = "[\"SRM_ONLY\",\"JSON\",\"\",\"artist\",\"title\",\"\",\"\",\"\",60,90]"
            val seedJson = "{\"format\":\"radiodroid-portable-backup\",\"version\":1,\"settings\":{" +
                "\"station_metadata_config_${station.key.replace("\"", "\\\"")}\":" +
                "{\"type\":\"string\",\"value\":${org.json.JSONObject.quote(srmConfig)}}}}"
            val seedFile = File(dataDir, "srm-seed.json")
            seedFile.writeText(seedJson)
            val seedSummary = backend.importBackupFrom(seedFile)
            println("LIVE_CHECK srm seed '$seedSummary'")
            // Saving SRM_ONLY through the editor is accepted exactly when the
            // bundled recognition engine is available.
            val engineAvailable = backend.srmEngineAvailable()
            backend.openMetadataEditor(station.key)
            backend.saveCustomMetadata(backend.state.value.customMetadata.copy(
                mode = "SRM_ONLY", format = "JSON", url = "", artist = "artist", title = "title"
            ))
            val editorState = backend.state.value.customMetadata
            val editorAccepted = !editorState.open && editorState.configured
            println("LIVE_CHECK srm engineAvailable=$engineAvailable editorAccepted=$editorAccepted" +
                " expectedAccepted=$engineAvailable note='${editorState.note}'")
            if (engineAvailable != editorAccepted) {
                println("LIVE_CHECK srm EDITOR POLICY VIOLATION: acceptance must follow engine availability")
            }
            backend.closeMetadataEditor()
        }

        if (effectiveCustomCheck) {
            val cs = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val fixedTimestamp = System.currentTimeMillis()
            cs.createContext("/nowplaying") { exchange ->
                val json = "{\"track\":{\"artist\":\"Local Metadata Artist\",\"title\":\"Local Metadata Title\"," +
                    "\"album\":\"Local Album\",\"artwork\":\"\",\"timestamp\":$fixedTimestamp}}"
                val bytes = json.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            cs.start()
            customServer = cs
            val endpoint = "http://127.0.0.1:${cs.address.port}/nowplaying"
            backend.openMetadataEditor(station.key)
            backend.saveCustomMetadata(backend.state.value.customMetadata.copy(
                mode = "CUSTOM",
                format = "JSON",
                url = endpoint,
                artist = "track.artist",
                title = "track.title",
                album = "track.album",
                artwork = "track.artwork",
                timestamp = "track.timestamp",
                refreshSeconds = 15,
                maxAgeSeconds = 90
            ))
            println("LIVE_CHECK custom endpoint configured='$endpoint' configuredState=${backend.state.value.customMetadata.configured}")
        }

        if (scrobbleOptOutCheck) {
            backend.openMetadataEditor(station.key)
            backend.saveCustomMetadata(backend.state.value.customMetadata.copy(scrobbleEnabled = false))
            println("LIVE_CHECK scrobble opt-out saved before playback configured=${backend.state.value.customMetadata.configured} scrobbleEnabled=${backend.state.value.customMetadata.scrobbleEnabled}")
        }

        backend.selectStation(station.key)

        var playingObserved = false
        var metadataObserved = false
        var artworkObserved = false
        var customObserved = false
        var errorObserved: String? = null
        var reconnectObserved = false
        var reconnectReturnedPlaying = false
        var reconnectRequestedSecond = -1
        var srmClean = srmCheck
        val seenTracks = LinkedHashSet<String>()
        val seenStates = LinkedHashSet<String>()
        var maxHistory = 0
        var maxListened = 0
        var maxInputBytes = 0L
        var maxDecodedAudio = 0
        var maxBuffersPlayed = 0
        var printedHistory = 0
        var printedScrobbles = 0
        var kexpTitleOrder = ArrayList<String>()
        var kexpJumping = false
        var equalizerBytesAtApply = 0L
        var equalizerDecodedAtApply = 0L
        var equalizerStillPlaying = false
        val startedAt = System.currentTimeMillis()

        for (second in 1..durationSeconds) {
            Thread.sleep(1000)
            val st = backend.state.value
            val np = st.nowPlaying
            if (kexpCheck && np.source == "DISCOVERY" && np.artist.isNotBlank() && np.title.isNotBlank()) {
                val pair = "${np.artist} - ${np.title}"
                if (kexpTitleOrder.isEmpty() || kexpTitleOrder.last() != pair) {
                    kexpTitleOrder.add(pair)
                    println("LIVE_CHECK kexp title+ t=${second}s '$pair'")
                    // A title that comes back after a different one is a jump
                    // backwards; the synchronizer must never allow it.
                    val firstIndex = kexpTitleOrder.indexOf(pair)
                    if (firstIndex < kexpTitleOrder.size - 1) {
                        kexpJumping = true
                        println("LIVE_CHECK kexp JUMPING VIOLATION '$pair' repeated at t=${second}s")
                    }
                }
            }
            seenStates.add(np.playbackState)
            if (srmCheck) {
                val allowedSource = np.source.isBlank() || np.source == "SRM"
                var violation: String? = null
                if (!allowedSource) violation = "source=${np.source}"
                if (np.streamTitle.isNotBlank()) violation = "streamTitle='${np.streamTitle}'"
                for (entry in st.history) {
                    if (entry.source != "SRM") {
                        violation = "history source=${entry.source} '${entry.artist} - ${entry.title}'"
                        break
                    }
                }
                if (violation != null) {
                    if (srmClean) {
                        println("LIVE_CHECK srm VIOLATION t=${second}s $violation title='${np.title}' artist='${np.artist}' history=${st.history.size} note='${np.metadataNote}'")
                    }
                    srmClean = false
                }
            }
            if (rewindCheck && second == 18) {
                val before = backend.state.value.nowPlaying
                backend.rewindOrGoLive()
                waitUntil(8_000) { backend.state.value.nowPlaying.behindLive }
                val behind = backend.state.value.nowPlaying.behindLive
                println("LIVE_CHECK rewind t=${second}s behindLive=$behind state='${backend.state.value.nowPlaying.playbackState}' before='${before.playbackState}'")
            }
            if (rewindCheck && second == 28) {
                backend.rewindOrGoLive()
                waitUntil(10_000) {
                    val now = backend.state.value.nowPlaying
                    !now.behindLive && (now.isPlaying || now.playbackState == "Connecting")
                }
                println("LIVE_CHECK rewind back-to-live t=${second}s behindLive=${backend.state.value.nowPlaying.behindLive} state='${backend.state.value.nowPlaying.playbackState}'")
            }
            if (equalizerCheck && second == 12) {
                val diagNow = backend.audioDiagnostics()
                equalizerBytesAtApply = Regex("inputBytesRead=(\\d+)").find(diagNow)
                    ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                equalizerDecodedAtApply = Regex("decodedAudio=(\\d+)").find(diagNow)
                    ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                backend.updateSettings(backend.state.value.settings.copy(
                    equalizerEnabled = true, equalizerPreamp = 200,
                    equalizerLevels = "0,600,0,0,0,400,0,0,0,-300"
                ))
                println("LIVE_CHECK equalizer applied t=${second}s enabled=${backend.state.value.settings.equalizerEnabled} bytesAtApply=$equalizerBytesAtApply decodedAtApply=$equalizerDecodedAtApply")
            }
            if (hlsRecordCheck && second == 12) {
                backend.startRecording("LiveCheck Hls Programme")
                println("LIVE_CHECK hls recording start t=${second}s note='${backend.state.value.recordingNote}'")
            }
            if (hlsRecordCheck && second == 42) {
                backend.stopRecording()
                println("LIVE_CHECK hls recording stop t=${second}s bytes=${backend.state.value.recordingBytes}")
            }
            if (rewindCheck && second == 45) {
                val beforeCount = backend.state.value.recordings.size
                backend.saveTimeshiftClip(0)
                println("LIVE_CHECK timeshift clip t=${second}s note='${backend.state.value.recordingNote}' recordings=${backend.state.value.recordings.size} before=$beforeCount buffered=${backend.state.value.timeshiftBufferedMillis}ms")
            }
            if (equalizerCheck && second == 20) {
                equalizerStillPlaying = backend.state.value.nowPlaying.isPlaying
                println("LIVE_CHECK equalizer stillPlaying t=${second}s playing=$equalizerStillPlaying")
            }
            if (np.playbackState == "Playing") playingObserved = true
            if (np.playbackState.startsWith("Reconnecting")) reconnectObserved = true
            if (recordingCheck && second == recordingStart) {
                backend.startRecording("LiveCheck Programme")
                println("LIVE_CHECK recording start requested t=${second}s note='${backend.state.value.recordingNote}'")
            }
            if (recordingCheck && second == recordingStop) {
                backend.stopRecording()
                println("LIVE_CHECK recording stop requested t=${second}s bytes=${backend.state.value.recordingBytes}")
            }
            if (scrobbleDisableAt > 0 && second == scrobbleDisableAt) {
                backend.openMetadataEditor(station.key)
                backend.saveCustomMetadata(backend.state.value.customMetadata.copy(scrobbleEnabled = false))
                println("LIVE_CHECK scrobble disabled mid-track t=${second}s capture=[${summarizeCaptured(captured)}]")
            }
            if (reconnectAt > 0 && second == reconnectAt) {
                backend.reconnect()
                reconnectRequestedSecond = second
                println("LIVE_CHECK reconnect requested t=${second}s state=${backend.state.value.nowPlaying.playbackState}")
            }
            if (reconnectRequestedSecond > 0 && second > reconnectRequestedSecond + 1
                && np.playbackState == "Playing" && !reconnectReturnedPlaying
            ) {
                reconnectReturnedPlaying = true
                println("LIVE_CHECK reconnect returned to Playing t=${second}s diag=[${backend.audioDiagnostics()}]")
            }
            if (!np.error.isNullOrBlank()) errorObserved = np.error
            if (np.source == "CUSTOM_URL" && np.artist == "Local Metadata Artist"
                && np.title == "Local Metadata Title" && np.album == "Local Album"
            ) {
                if (!customObserved) {
                    println("LIVE_CHECK custom metadata observed t=${second}s source=${np.source}/${np.freshness} rule=${np.rule}")
                }
                customObserved = true
            }
            if (np.title.isNotBlank() && np.title != station.name && np.artist.isNotBlank()) {
                metadataObserved = true
                seenTracks.add((np.artist + " - " + np.title).trim())
            } else if (np.title.isNotBlank() && np.title != station.name && np.source.isNotBlank()) {
                metadataObserved = true
                seenTracks.add(np.title.trim())
            }
            if (!np.artworkPath.isNullOrBlank()) artworkObserved = true
            maxHistory = maxOf(maxHistory, st.history.size)
            maxListened = maxOf(maxListened, np.listenedSeconds)
            // History is newest first; print newly recorded track events.
            while (printedHistory < st.history.size) {
                val entry = st.history[st.history.size - 1 - printedHistory]
                printedHistory++
                println("LIVE_CHECK history+ t=${second}s station='${entry.stationName}' artist='${entry.artist}' title='${entry.title}' album='${entry.album}' source=${entry.source} rule='${entry.rule}'")
            }
            while (printedScrobbles < st.scrobbles.size) {
                val record = st.scrobbles[st.scrobbles.size - 1 - printedScrobbles]
                printedScrobbles++
                println("LIVE_CHECK scrobble+ t=${second}s service='${record.service}' action='${record.action}' artist='${record.artist}' title='${record.title}' status=${record.status} detail='${record.detail}'")
            }

            if (second % 5 == 0 || second == 1) {
                val diag = backend.audioDiagnostics()
                Regex("inputBytesRead=(\\d+)").find(diag)?.groupValues?.get(1)?.toLongOrNull()?.let { if (it > maxInputBytes) maxInputBytes = it }
                Regex("decodedAudio=(\\d+)").find(diag)?.groupValues?.get(1)?.toIntOrNull()?.let { if (it > maxDecodedAudio) maxDecodedAudio = it }
                Regex("audioBuffersPlayed=(\\d+)").find(diag)?.groupValues?.get(1)?.toIntOrNull()?.let { if (it > maxBuffersPlayed) maxBuffersPlayed = it }
                val scrobbleCounts = summarizeCaptured(captured)
                println("LIVE_CHECK t=${second}s state=${np.playbackState} title='${np.title}' artist='${np.artist}' source=${np.source}/${np.freshness} listened=${np.listenedSeconds}s min=${np.minimumSeconds}s history=${st.history.size} tracks=${seenTracks.size} artwork=${!np.artworkPath.isNullOrBlank()} scrobbles=${st.scrobbles.size} reconnectAttempt=${np.reconnectAttempt} error=${np.error} diag=[$diag] discovery=[${backend.discoveryDiagnostic()}] srm=[${backend.srmDiagnostic()}] capture=[$scrobbleCounts]")
            }
        }

        // Recording, cue-sheet timeline and played-back recording.
        var recordingOk = !recordingCheck
        var recordingPlayOk = !recordingCheck
        if (recordingCheck) {
            waitUntil(15_000) { !backend.state.value.recordingActive }
            val rec = backend.state.value.recordings.firstOrNull()
            val recDir = File(dataDir, "recordings")
            val audioFile = rec?.let { File(recDir, it.fileName) }
            val sidecarFile = rec?.let { File(recDir, it.fileName + ".cue.txt") }
            val cueText = if (sidecarFile != null && sidecarFile.isFile) sidecarFile.readText() else ""
            recordingOk = rec != null && rec.status == "RECORDED" && rec.exists && audioFile != null &&
                audioFile.isFile && audioFile.length() > 50_000L && rec.sizeBytes == audioFile.length() &&
                rec.timeline.isNotEmpty() && cueText.contains("FILE \"") && cueText.contains("INDEX 01")
            if (recordingOk && rec != null) {
                backend.playRecording(rec.id)
                waitUntil(15_000) {
                    val np = backend.state.value.nowPlaying
                    np.recordingPlayback && np.playbackState == "Playing"
                }
                Thread.sleep(2500)
                val diag = backend.audioDiagnostics()
                val bytes = Regex("inputBytesRead=(\\d+)").find(diag)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val decoded = Regex("decodedAudio=(\\d+)").find(diag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                recordingPlayOk = backend.state.value.nowPlaying.recordingPlayback &&
                    backend.state.value.nowPlaying.playbackState == "Playing" && (bytes > 0L || decoded > 0)
                println("LIVE_RECORDING_PLAYBACK ok=$recordingPlayOk state=${backend.state.value.nowPlaying.playbackState} diag=[$diag]")
                backend.stopPlayback()
            }
            val cuePreview = cueText.replace("\n", " | ").take(260)
            println("LIVE_RECORDING_RESULT ok=$recordingOk file='${audioFile?.name}' bytes=${audioFile?.length() ?: 0} container=${rec?.container} timeline=${rec?.timeline?.size ?: 0} cue='$cuePreview' playOk=$recordingPlayOk")
        }

        // Folder, import and station-management workflow check.
        var parityOk = !parityCheck
        if (parityCheck) {
            val playlistServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val pPort = playlistServer.address.port
            val playlist = "#EXTM3U\n#EXTINF:-1 group-title=\"LiveCheck\",LiveCheck One\nhttp://127.0.0.1:$pPort/one.mp3\n#EXTINF:-1,LiveCheck Two\nhttp://127.0.0.1:$pPort/two.aac\n"
            playlistServer.createContext("/playlist.m3u") { exchange ->
                val bytes = playlist.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "audio/x-mpegurl")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            playlistServer.start()
            try {
                val before = backend.state.value.importedStations.size
                backend.importFromUrl("http://127.0.0.1:$pPort/playlist.m3u")
                waitUntil(10_000) { backend.state.value.importedStations.size >= before + 2 || backend.state.value.importNote.startsWith("Import failed") || backend.state.value.importNote.startsWith("Unrecognised") }
                val imported = backend.state.value.importedStations
                val importedOk = imported.size >= before + 2 && imported.any { it.name == "LiveCheck One" }
                val folder = try {
                    backend.createFolder("LiveCheck Folder", null)
                    backend.state.value.folders.firstOrNull { it.name == "LiveCheck Folder" }
                } catch (_: Throwable) { null }
                var folderOk = folder != null
                if (folder != null) {
                    backend.moveStationToFolder(station.key, folder.id)
                    folderOk = backend.state.value.folderAssignments[station.key] == folder.id &&
                        (backend.state.value.folders.firstOrNull { it.id == folder.id }?.stationCount ?: 0) >= 1
                    backend.deleteFolder(folder.id)
                    folderOk = folderOk && backend.state.value.folders.none { it.id == folder.id } &&
                        backend.state.value.folderAssignments[station.key].isNullOrBlank()
                }
                val importedOne = backend.state.value.importedStations.firstOrNull { it.name == "LiveCheck One" }
                var removeOk = true
                if (importedOne != null) {
                    backend.removeImportedStation(importedOne.key)
                    removeOk = backend.state.value.importedStations.none { it.key == importedOne.key }
                }
                parityOk = importedOk && folderOk && removeOk
                println("LIVE_PARITY_RESULT ok=$parityOk importedOk=$importedOk note='${backend.state.value.importNote}' folderOk=$folderOk removeOk=$removeOk importedCount=${backend.state.value.importedStations.size}")
            } finally {
                playlistServer.stop(0)
            }
        }

        var scheduleOk = !scheduleCheck
        if (scheduleCheck) {
            val now = System.currentTimeMillis()
            backend.saveSchedule(ScheduleUi(
                uid = 0,
                stationKey = station.key,
                stationName = station.name,
                kind = "DAILY",
                hour = 8,
                minute = 0,
                durationMinutes = 1,
                daysOfWeek = 127,
                enabled = true
            ))
            val saved = backend.state.value.schedules.firstOrNull { it.stationKey == station.key }
            var ran = false
            var inProgressSeen = false
            var finishedOk = false
            if (saved != null) {
                backend.runScheduleNow(saved.uid)
                waitUntil(5_000) { backend.state.value.recordingActive }
                waitUntil(2_000) { backend.state.value.schedules.any { it.uid == saved.uid && it.inProgress } }
                inProgressSeen = backend.state.value.recordingActive &&
                    backend.state.value.schedules.any { it.uid == saved.uid && it.inProgress }
                if (backend.state.value.recordingActive) {
                    Thread.sleep(4000)
                    backend.stopRecording()
                    waitUntil(10_000) { !backend.state.value.recordingActive }
                }
                val after = backend.state.value.schedules.firstOrNull { it.uid == saved.uid }
                val rec = backend.state.value.recordings.firstOrNull { it.title.contains(saved.stationName) || it.fileName.contains(saved.stationName) }
                finishedOk = after != null && after.lastResult != "NONE" && rec != null &&
                    (rec.status == "RECORDED" || rec.status == "INCOMPLETE") && rec.sizeBytes > 20_000L
                ran = (after?.lastStartedAt ?: 0L) > 0L
                backend.deleteSchedule(saved.uid)
            }
            scheduleOk = saved != null && ran && inProgressSeen && finishedOk &&
                backend.state.value.schedules.none { it.stationKey == station.key && it.title.isEmpty() }
            println("LIVE_SCHEDULE_RESULT ok=$scheduleOk saved=${saved != null} ran=$ran inProgress=$inProgressSeen finished=$finishedOk")
        }

        // ---- the equalizer kept the pipeline running -------------------------
        var equalizerOk = !equalizerCheck
        if (equalizerCheck) {
            val diag = backend.audioDiagnostics()
            val bytes = Regex("inputBytesRead=(\\d+)").find(diag)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val decoded = Regex("decodedAudio=(\\d+)").find(diag)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            // The still-playing witness is taken during the loop, because a
            // later check (the HLS recording playback) may stop playback.
            equalizerOk = (bytes > equalizerBytesAtApply || decoded > equalizerDecodedAtApply) &&
                equalizerStillPlaying
            println("LIVE_EQUALIZER_RESULT ok=$equalizerOk stillPlayingWitness=$equalizerStillPlaying bytes=$bytes bytesAtApply=$equalizerBytesAtApply decoded=$decoded decodedAtApply=$equalizerDecodedAtApply")
        }

        // ---- the HLS recording of the playing station ----------------------
        var hlsRecordOk = !hlsRecordCheck
        var hlsRecordPlayOk = !hlsRecordCheck
        if (hlsRecordCheck) {
            waitUntil(20_000) { !backend.state.value.recordingActive }
            val rec = backend.state.value.recordings.firstOrNull { it.title.contains("LiveCheck Hls") }
            val recDir = File(dataDir, "recordings")
            val audioFile = rec?.let { File(recDir, it.fileName) }
            hlsRecordOk = rec != null && rec.status == "RECORDED" && rec.exists
                && audioFile != null && audioFile.isFile && audioFile.length() > 100_000L
                && rec.container.isNotBlank()
            if (hlsRecordOk && rec != null) {
                backend.playRecording(rec.id)
                waitUntil(15_000) {
                    val np = backend.state.value.nowPlaying
                    np.recordingPlayback && np.playbackState == "Playing"
                }
                Thread.sleep(2500)
                val diag = backend.audioDiagnostics()
                val bytes = Regex("inputBytesRead=(\\d+)").find(diag)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                hlsRecordPlayOk = backend.state.value.nowPlaying.recordingPlayback
                    && backend.state.value.nowPlaying.playbackState == "Playing" && bytes > 0L
                println("LIVE_HLS_PLAYBACK ok=$hlsRecordPlayOk state=${backend.state.value.nowPlaying.playbackState} diag=[$diag]")
                backend.stopPlayback()
            }
            val file = audioFile
            println("LIVE_HLS_RECORD_RESULT ok=$hlsRecordOk file='${file?.name}' bytes=${file?.length() ?: 0} container=${rec?.container} timeline=${rec?.timeline?.size ?: 0} status=${rec?.status}")
        }

        // ---- the KEXP 5-play timeline --------------------------------------
        var kexpOk = !kexpCheck
        if (kexpCheck) {
            kexpOk = !kexpJumping && kexpTitleOrder.isNotEmpty()
            println("LIVE_KEXP_RESULT ok=$kexpOk titles=${kexpTitleOrder.size} jumping=$kexpJumping order=${kexpTitleOrder.joinToString(" | ")}")
        }

        // ---- rewind / time shift ---------------------------------------------
        var rewindOk = !rewindCheck
        if (rewindCheck) {
            val finalNp = backend.state.value.nowPlaying
            rewindOk = !finalNp.behindLive
            println("LIVE_REWIND_RESULT ok=$rewindOk behindLive=${finalNp.behindLive} bufferedMs=${backend.state.value.timeshiftBufferedMillis} clipSaved=${backend.state.value.recordings.any { it.detail == "Saved from the time shift buffer" }}")
        }

        // ---- the headless capture process of an OS task ---------------------
        var headlessOk = !headlessCheck
        if (headlessCheck) {
            val headlessDir = Files.createTempDirectory("radiodroid-headless-").toFile()
            val previousDataDir = System.getProperty("radiodroid.dataDir")
            try {
                System.setProperty("radiodroid.dataDir", headlessDir.absolutePath)
                val headlessStore = AppStore.defaultStore()
                val zone = java.util.TimeZone.getDefault()
                val now = System.currentTimeMillis()
                val calendar = java.util.Calendar.getInstance()
                calendar.timeInMillis = now + 60_000L
                val minuteOfDay = calendar.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                    calendar.get(java.util.Calendar.MINUTE)
                val realSchedule = net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording()
                realSchedule.uid = 1
                realSchedule.stationUuid = station.key
                realSchedule.stationName = station.name
                // The stream URL is taken from the catalogue record; it never
                // goes into the log.
                realSchedule.streamUrl = backend.streamUrlOf(station.key)
                realSchedule.title = "Headless Live Check"
                realSchedule.setKind(net.programmierecke.radiodroid2.recording.schedule.ScheduleKind.ONE_TIME)
                realSchedule.durationMinutes = 1
                realSchedule.startMinuteOfDay = minuteOfDay
                realSchedule.oneTimeAt = net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence
                    .nextTimeOfDay(minuteOfDay, now, zone)
                realSchedule.enabled = true
                headlessStore.saveSchedules(listOf(realSchedule))
                val exit = HeadlessRecorder.run(1)
                val schedulesAfter = headlessStore.loadSchedules()
                val recordingsAfter = headlessStore.loadRecordings()
                val files = headlessStore.getRecordingsDir().listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".part") } ?: emptyList()
                val scheduleResult = schedulesAfter.firstOrNull()?.getLastResult()
                headlessOk = exit == 0 && recordingsAfter.isNotEmpty() &&
                    recordingsAfter.any { it.status == "RECORDED" || it.status == "INCOMPLETE" } &&
                    (scheduleResult == net.programmierecke.radiodroid2.recording.schedule.ScheduleResult.RECORDED ||
                        scheduleResult == net.programmierecke.radiodroid2.recording.schedule.ScheduleResult.INCOMPLETE) &&
                    files.isNotEmpty()
                println("LIVE_HEADLESS_RESULT ok=$headlessOk exit=$exit recordings=${recordingsAfter.size} " +
                    "files=${files.joinToString { it.name + "(" + it.length() + "B)" }} " +
                    "scheduleResult=${scheduleResult?.name} " +
                    "cue=${headlessStore.getRecordingsDir().listFiles()?.any { it.name.endsWith(".cue.txt") }}")
            } finally {
                if (previousDataDir != null) System.setProperty("radiodroid.dataDir", previousDataDir)
                headlessDir.deleteRecursively()
            }
        }

        // ---- the Xtream import against a local mock account -----------------
        var xtreamOk = !xtreamCheck
        if (xtreamCheck) {
            val xtreamServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            try {
                val port = xtreamServer.address.port
                xtreamServer.createContext("/player_api.php") { exchange ->
                    val query = exchange.getRequestURI().getQuery()
                    val response = when {
                        query.contains("action=get_live_categories") ->
                            "[{\"category_id\":\"7\",\"category_name\":\"Radio\"}]"
                        query.contains("action=get_live_streams") ->
                            "[{\"stream_id\":\"42\",\"name\":\"LiveCheck Xtream One\",\"category_id\":\"7\"," +
                                "\"container_extension\":\"ts\",\"bitrate\":128}," +
                                "{\"stream_id\":\"43\",\"name\":\"LiveCheck Xtream Two\",\"category_id\":\"7\"," +
                                "\"container_extension\":\"m3u8\"}]"
                        else ->
                            "{\"user_info\":{\"auth\":1,\"status\":\"Active\"," +
                                "\"allowed_output_formats\":[\"ts\",\"m3u8\"]}}"
                    }
                    val bytes = response.toByteArray(StandardCharsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                xtreamServer.start()
                backend.importFromXtream("http://127.0.0.1:$port/get.php", "alice", "s3cret")
                waitUntil(10_000) {
                    val note = backend.state.value.importNote
                    note.startsWith("Imported") || note.startsWith("The Xtream") ||
                        note.startsWith("Could not reach") || note.startsWith("The server")
                }
                val note = backend.state.value.importNote
                val importedOne = backend.state.value.importedStations.firstOrNull { it.name == "LiveCheck Xtream One" }
                val folders = backend.state.value.folders
                val importedPlaylists = folders.firstOrNull { it.name == "Imported Playlists" }
                val radioFolder = folders.firstOrNull { it.name == "Radio" }
                val assignment = importedOne?.let { backend.state.value.folderAssignments[it.key] }
                xtreamOk = importedOne != null && importedPlaylists != null && radioFolder != null &&
                    assignment == radioFolder.id && note.startsWith("Imported")
                println("LIVE_XTREAM_RESULT ok=$xtreamOk note='$note' imported=${backend.state.value.importedStations.count { it.name.startsWith("LiveCheck Xtream") }} " +
                    "folder=${radioFolder?.path} assigned=${assignment != null}")
            } finally {
                xtreamServer.stop(0)
            }
        }

        // Portable backup round-trip through the real backend and the
        // Android-compatible .rdbackup writer/reader.
        var backupOk = !backupCheck
        var backupSummary = "skipped"
        if (backupCheck) {
            val backupFile = File(dataDir, "live-check.rdbackup")
            if (station.key !in backend.state.value.favoriteKeys) backend.toggleFavorite(station.key)
            val exported = backend.exportBackupTo(backupFile)
            val parsed = net.programmierecke.radiodroid2.desktop.core.PortableBackupInterchange.parse(backupFile.readBytes())
            backend.toggleFavorite(station.key)
            val removed = station.key !in backend.state.value.favoriteKeys
            val imported = backend.importBackupFrom(backupFile)
            val restored = station.key in backend.state.value.favoriteKeys
            val historyAfter = backend.state.value.history.size
            backupOk = backupFile.isFile && parsed.favorites.any { it.key() == station.key }
                && parsed.source == "portable" && removed && restored && historyAfter >= maxHistory
            backupSummary = "exported='$exported' imported='$imported' parsedSource=${parsed.source} parsedFavorites=${parsed.favorites.size} parsedHistory=${parsed.history.size} removed=$removed restored=$restored historyAfter=$historyAfter"
            println("LIVE_BACKUP_RESULT ok=$backupOk $backupSummary")
        }

        val finalState = backend.state.value
        val counts = summarizeCaptured(captured)
        println("LIVE_CHECK final state=${finalState.nowPlaying.playbackState} title='${finalState.nowPlaying.title}' artist='${finalState.nowPlaying.artist}' album='${finalState.nowPlaying.album}' source=${finalState.nowPlaying.source}/${finalState.nowPlaying.freshness} rule=${finalState.nowPlaying.rule}")
        println("LIVE_CHECK seenStates=$seenStates")
        println("LIVE_CHECK seenTracks=$seenTracks")
        println("LIVE_CHECK capturedScrobbles=$captured")
        println("LIVE_CHECK scrobbleRecords=${finalState.scrobbles.size}")
        println("LIVE_CHECK discovery=[${backend.discoveryDiagnostic()}]")
        val customOk = !effectiveCustomCheck || customObserved
        val reconnectOk = reconnectAt <= 0 || reconnectReturnedPlaying
        val nowPlayingSubmissions = captured.count {
            it.startsWith("lastfm-nowplaying ") || it.startsWith("listenbrainz-nowplaying ")
        }
        val completedSubmissions = captured.count {
            it.startsWith("lastfm-scrobble ") || it.startsWith("listenbrainz-single ")
        }
        val scrobbleOptOutOk = when {
            scrobbleOptOutCheck -> nowPlayingSubmissions == 0 && completedSubmissions == 0
            scrobbleDisableAt > 0 -> completedSubmissions == 0
            else -> true
        }
        println("LIVE_SCROBBLE_OPTOUT_RESULT active=${scrobbleOptOutCheck || scrobbleDisableAt > 0} ok=$scrobbleOptOutOk nowPlayingSubmissions=$nowPlayingSubmissions completedSubmissions=$completedSubmissions")
        // A URL-played station (Melodía, HLS) may legitimately have no track
        // metadata at all: the instant.audio record runs ahead of the audio
        // and the freshness rule refuses it. The run then asserts playback
        // and recording, never a made-up title.
        val metadataOk = if (stationUrl.isNotEmpty()) {
            println("LIVE_CHECK metadata: url-run station, track titles are not required (title='${finalState.nowPlaying.title}')")
            playingObserved
        } else if (srmCheck) srmClean else metadataObserved
        val ok = authResultOk && playingObserved && metadataOk && maxInputBytes > 0 && customOk && reconnectOk &&
            scrobbleOptOutOk && backupOk && recordingOk && recordingPlayOk && parityOk && scheduleOk &&
            hlsRecordOk && hlsRecordPlayOk && kexpOk && rewindOk && equalizerOk && headlessOk && xtreamOk
        println("LIVE_CHECK_RESULT ok=$ok vlcAvailable=${finalState.vlcAvailable} playingObserved=$playingObserved metadataObserved=$metadataObserved tracks=${seenTracks.size} trackChanges=${seenTracks.size > 1} artworkObserved=$artworkObserved customCheck=$effectiveCustomCheck customObserved=$customObserved srmCheck=$srmCheck srmClean=$srmClean maxHistory=$maxHistory maxListened=$maxListened maxInputBytes=$maxInputBytes maxDecodedAudio=$maxDecodedAudio maxBuffersPlayed=$maxBuffersPlayed reconnectAttempted=${reconnectAt > 0} reconnectObserved=$reconnectObserved reconnectReturnedPlaying=$reconnectReturnedPlaying error=$errorObserved scrobbleRecords=${finalState.scrobbles.size} scrobbleOptOutOk=$scrobbleOptOutOk backupOk=$backupOk recordingCheck=$recordingCheck recordingOk=$recordingOk recordingPlayOk=$recordingPlayOk parityCheck=$parityCheck parityOk=$parityOk scheduleCheck=$scheduleCheck scheduleOk=$scheduleOk hlsRecordCheck=$hlsRecordCheck hlsRecordOk=$hlsRecordOk hlsRecordPlayOk=$hlsRecordPlayOk kexpCheck=$kexpCheck kexpOk=$kexpOk rewindCheck=$rewindCheck rewindOk=$rewindOk equalizerCheck=$equalizerCheck equalizerOk=$equalizerOk headlessCheck=$headlessCheck headlessOk=$headlessOk xtreamCheck=$xtreamCheck xtreamOk=$xtreamOk capture=[$counts] duration=${(System.currentTimeMillis() - startedAt) / 1000}s")
        exitCode = if (ok) 0 else 1
    } catch (_: AuthOnlyDone) {
        exitCode = if (authResultOk) 0 else 1
    } catch (_: ArchivesOnlyDone) {
        println("LIVE_ARCHIVES_RESULT ok=$archivesResultOk")
        exitCode = if (archivesResultOk) 0 else 1
    } catch (failure: Throwable) {
        println("LIVE_CHECK failed: ${failure.javaClass.simpleName}: ${failure.message}")
        failure.printStackTrace()
        exitCode = 1
    } finally {
        backend.shutdown()
        captureServer?.stop(0)
        customServer?.stop(0)
        if (!keepData) {
            try {
                dataDir.deleteRecursively()
            } catch (_: Throwable) {
            }
        } else {
            println("LIVE_CHECK kept dataDir=${dataDir.absolutePath}")
        }
    }
    exitProcess(exitCode)
}

private class AuthOnlyDone : RuntimeException()

private class ArchivesOnlyDone : RuntimeException()

/**
 * Walks the archives of the desktop end to end through the backend that
 * the screen calls: the directory of WFMU, the episodes of one show, a
 * real playback with a seek to a song that carries its start time, the
 * remembering of the place, an hour of KEXP with its playlist, a browse of
 * the Internet Archive and the search over the historical broadcasts.
 */
private fun runArchivesCheck(backend: DesktopBackend, captured: MutableList<String>, minScrobbleSeconds: Int): Boolean {
    var ok = true
    fun step(name: String, pass: Boolean, detail: String = "") {
        println("LIVE_ARCHIVES $name pass=$pass $detail")
        if (!pass) ok = false
    }

    fun browseRows(entryId: String): List<ArchiveEpisodeUi> {
        backend.openArchiveEntry(entryId)
        waitUntil(45_000) {
            backend.state.value.archiveEpisodes.isNotEmpty()
                    || backend.state.value.archiveError != null
        }
        return backend.state.value.archiveEpisodes
    }

    fun stopArchivePlayback() {
        backend.stopPlayback()
        waitUntil(10_000) { backend.state.value.archivePlaying == null }
    }

    fun playRows(rows: List<ArchiveEpisodeUi>, attempts: Int): Pair<ArchiveEpisodeUi, Long>? {
        for (candidate in rows.filter { it.audioUrl.isNotBlank() }.take(attempts)) {
            backend.playArchiveEpisode(candidate.savedId)
            val opened = waitUntilReturn(35_000) { backend.state.value.archivePlaying != null }
            if (!opened) continue
            val moved = waitUntilReturn(25_000) { backend.state.value.archivePositionMs > 0L }
            if (moved) {
                return candidate to backend.state.value.archivePositionMs
            }
            stopArchivePlayback()
        }
        return null
    }

    // 1. The directory of the shows of WFMU.
    backend.openArchiveEntry("wfmu")
    waitUntil(40_000) {
        backend.state.value.archiveEpisodes.isNotEmpty()
                || backend.state.value.archiveError != null
    }
    val shows = backend.state.value.archiveEpisodes
    step("wfmu_shows", shows.isNotEmpty(),
        "count=${shows.size} first=${shows.firstOrNull()?.showTitle} error=${backend.state.value.archiveError}")
    if (shows.isEmpty()) return false

    // 2. The episodes of the first show.
    backend.playArchiveEpisode(shows[0].savedId)
    waitUntil(40_000) {
        backend.state.value.archiveEpisodes.any { it.savedId.startsWith("wfmu:") }
                || backend.state.value.archiveError != null
    }
    val firstEpisodeRows = backend.state.value.archiveEpisodes.filter { it.savedId.startsWith("wfmu:") }
    step("wfmu_episodes", firstEpisodeRows.isNotEmpty(),
        "count=${firstEpisodeRows.size} first=${firstEpisodeRows.firstOrNull()?.showTitle}")
    if (firstEpisodeRows.isEmpty()) return false

    // 3. Back restores the show directory, and the same show opens again.
    backend.goArchiveBack()
    val backRows = backend.state.value.archiveEpisodes
    step("wfmu_back", backRows.any { it.savedId == shows[0].savedId },
        "count=${backRows.size} first=${backRows.firstOrNull()?.savedId} title=${backend.state.value.archiveBrowseTitle}")
    backend.playArchiveEpisode(shows[0].savedId)
    waitUntil(40_000) {
        backend.state.value.archiveEpisodes.any { it.savedId.startsWith("wfmu:") }
                || backend.state.value.archiveError != null
    }
    val episodes = backend.state.value.archiveEpisodes.filter { it.savedId.startsWith("wfmu:") }
    step("wfmu_episodes_after_back", episodes.isNotEmpty(),
        "count=${episodes.size} first=${episodes.firstOrNull()?.showTitle}")
    if (episodes.isEmpty()) return false

    // 4. A real playback of the first episode.
    backend.playArchiveEpisode(episodes[0].savedId)
    waitUntil(45_000) { backend.state.value.archivePlaying != null }
    waitUntil(25_000) { backend.state.value.nowPlaying.isPlaying }
    waitUntil(25_000) { backend.state.value.archivePositionMs > 0 }
    val positionMs = backend.state.value.archivePositionMs
    step("wfmu_play", positionMs > 0, "positionMs=$positionMs")

    // 5. A seek to a song that carries its start time.
    waitUntil(30_000) { backend.state.value.archiveTracks.any { it.offsetSeconds != null } }
    val tracks = backend.state.value.archiveTracks
    val targetIndex = tracks.indexOfFirst { it.offsetSeconds != null && it.offsetSeconds!! > 60 }
    if (targetIndex >= 0) {
        val targetMs = tracks[targetIndex].offsetSeconds!! * 1000L
        backend.seekArchiveTrack(targetIndex)
        val seeked = waitUntilReturn(15_000) {
            Math.abs(backend.state.value.archivePositionMs - targetMs) < 20_000
        }
        step("wfmu_seek", seeked,
            "targetMs=$targetMs positionMs=${backend.state.value.archivePositionMs} song=${tracks[targetIndex].title}")
        if (seeked) {
            val nowPlayingCaptured = waitUntilReturn(12_000) {
                synchronized(captured) {
                    captured.any { it.startsWith("lastfm-nowplaying") || it.startsWith("listenbrainz-nowplaying") }
                }
            }
            val completedCaptured = waitUntilReturn((minScrobbleSeconds + 18) * 1000L) {
                synchronized(captured) {
                    captured.any { it.startsWith("lastfm-scrobble") || it.startsWith("listenbrainz-single") }
                }
            }
            step("wfmu_scrobble", nowPlayingCaptured && completedCaptured,
                "minimum=${minScrobbleSeconds}s nowPlaying=$nowPlayingCaptured completed=$completedCaptured capture=[${summarizeCaptured(captured)}]")
        }
    } else {
        step("wfmu_seek", false, "no song with a start time in ${tracks.size} tracks")
    }

    // 6. The place of the listener is remembered: stop, play again.
    backend.stopPlayback()
    waitUntil(10_000) { backend.state.value.archivePlaying == null }
    val savedPosition = backend.state.value.archiveSaved
        .firstOrNull { it.savedId == episodes[0].savedId }?.lastPositionMs ?: 0L
    backend.playArchiveEpisode(episodes[0].savedId)
    val resumedOpened = waitUntilReturn(45_000) {
        backend.state.value.archivePlaying != null && backend.state.value.nowPlaying.isPlaying
    }
    waitUntil(25_000) { backend.state.value.archivePositionMs > 0 }
    val resumedMs = backend.state.value.archivePositionMs
    step("wfmu_resume", resumedOpened && savedPosition > 0 && resumedMs >= savedPosition - 5_000,
        "opened=$resumedOpened saved=$savedPosition resumed=$resumedMs error=${backend.state.value.archiveError}")

    // 7. An hour of KEXP with its playlist; the places of the songs must
    //    be places inside the file, never moments of the wall clock.
    backend.openArchiveEntry("kexp")
    waitUntil(40_000) {
        backend.state.value.archiveEpisodes.isNotEmpty()
                || backend.state.value.archiveError != null
    }
    val hours = backend.state.value.archiveEpisodes
    val afternoon = hours.firstOrNull { it.showTitle == "The Afternoon Show" } ?: hours.firstOrNull()
    step("kexp_shows", afternoon != null, "count=${hours.size} pick=${afternoon?.showTitle}")
    if (afternoon != null) {
        backend.playArchiveEpisode(afternoon.savedId)
        waitUntil(45_000) { backend.state.value.archivePlaying != null }
        waitUntil(30_000) { backend.state.value.archiveTracks.isNotEmpty() }
        val kexpTracks = backend.state.value.archiveTracks
        val sane = kexpTracks.isNotEmpty()
                && kexpTracks.all { it.offsetSeconds != null && it.offsetSeconds!! in 0 until 6 * 3600 }
        step("kexp_tracks", sane,
            "count=${kexpTracks.size} first=${kexpTracks.firstOrNull()?.let { "${it.offsetSeconds}s ${it.title}" }}")
        backend.stopPlayback()
    } else {
        step("kexp_tracks", false, "no hour to open")
    }

    // 8. KOOP: real recent recordings, their fresh playback session and
    //    playback through the desktop backend.
    val koop = browseRows("koop")
    step("koop_episodes", koop.isNotEmpty(),
        "count=${koop.size} first=${koop.firstOrNull()?.showTitle} error=${backend.state.value.archiveError}")
    val koopPlayed = playRows(koop, 2)
    step("koop_play", koopPlayed != null,
        "picked=${koopPlayed?.first?.showTitle} positionMs=${koopPlayed?.second ?: 0L}")
    stopArchivePlayback()

    // 9. WWOZ: the published time-shifted recordings. They document no
    //    separate tracklist, so playback itself is the integration test.
    val wwoz = browseRows("wwoz")
    step("wwoz_episodes", wwoz.isNotEmpty(),
        "count=${wwoz.size} first=${wwoz.firstOrNull()?.showTitle} error=${backend.state.value.archiveError}")
    val wwozPlayed = playRows(wwoz, 2)
    step("wwoz_play", wwozPlayed != null,
        "picked=${wwozPlayed?.first?.showTitle} positionMs=${wwozPlayed?.second ?: 0L}")
    stopArchivePlayback()

    // 10. KVRX: real podcast episodes. The rows must carry finite audio;
    //    they are not represented as broadcast recordings.
    val kvrx = browseRows("kvrx-podcast-network")
    val kvrxDuration = kvrx.firstOrNull()?.durationSeconds ?: 0L
    step("kvrx_episodes", kvrx.isNotEmpty() && kvrxDuration > 0L,
        "count=${kvrx.size} first=${kvrx.firstOrNull()?.showTitle} duration=$kvrxDuration")
    val kvrxPlayed = playRows(kvrx, 1)
    step("kvrx_play", kvrxPlayed != null,
        "picked=${kvrxPlayed?.first?.showTitle} positionMs=${kvrxPlayed?.second ?: 0L}")
    stopArchivePlayback()

    // 11. The Current: real podcast playback plus the same free seeking
    //     that the Android episode screen exposes.
    val current = browseRows("the-current-song-of-the-day")
    val currentDuration = current.firstOrNull()?.durationSeconds ?: 0L
    step("current_episodes", current.isNotEmpty() && currentDuration > 0L,
        "count=${current.size} first=${current.firstOrNull()?.showTitle} duration=$currentDuration")
    val currentPlayed = playRows(current, 1)
    step("current_play", currentPlayed != null,
        "picked=${currentPlayed?.first?.showTitle} positionMs=${currentPlayed?.second ?: 0L}")
    if (currentPlayed != null) {
        val durationMs = backend.state.value.archiveDurationMs
        val targetMs = when {
            durationMs > 120_000L -> 90_000L
            durationMs > 20_000L -> durationMs / 2L
            else -> 0L
        }
        backend.seekArchive(targetMs)
        val seeked = targetMs > 0L && waitUntilReturn(15_000) {
            Math.abs(backend.state.value.archivePositionMs - targetMs) < 15_000L
        }
        step("current_seek", seeked,
            "targetMs=$targetMs positionMs=${backend.state.value.archivePositionMs} durationMs=$durationMs")
    } else {
        step("current_seek", false, "no playable episode")
    }
    stopArchivePlayback()

    // 12. A browse of the Internet Archive (the captures of KALX).
    backend.openArchiveEntry("kalx")
    waitUntil(45_000) {
        backend.state.value.archiveEpisodes.isNotEmpty()
                || backend.state.value.archiveError != null
    }
    val kalx = backend.state.value.archiveEpisodes
    step("ia_browse", kalx.isNotEmpty(),
        "count=${kalx.size} first=${kalx.firstOrNull()?.showTitle} error=${backend.state.value.archiveError}")

    // 8. The search over the historical broadcasts.
    backend.searchArchives("aircheck")
    waitUntil(45_000) {
        backend.state.value.archiveEpisodes.isNotEmpty()
                || backend.state.value.archiveError != null
    }
    val found = backend.state.value.archiveEpisodes
    step("ia_search", found.isNotEmpty(),
        "count=${found.size} first=${found.firstOrNull()?.showTitle}")

    // 9. A broadcast can be marked as a favourite.
    if (found.isNotEmpty()) {
        val savedId = found[0].savedId
        backend.toggleArchiveFavorite(savedId)
        waitUntil(10_000) {
            backend.state.value.archiveSaved.any { it.savedId == savedId && it.favorite }
        }
        val favorite = backend.state.value.archiveSaved.any { it.savedId == savedId && it.favorite }
        step("ia_favorite", favorite, "savedId=$savedId")
        backend.toggleArchiveFavorite(savedId)
    } else {
        step("ia_favorite", false, "nothing to mark")
    }

    // 10. The Live Music Archive is browsable as well. Its items use the
    //     mediatype "etree", so a search limited to mediatype "audio" makes
    //     the whole collection look empty even though the concerts exist.
    backend.openArchiveEntry("ia-etree")
    waitUntil(45_000) {
        backend.state.value.archiveEpisodes.isNotEmpty()
                || backend.state.value.archiveError != null
    }
    val liveMusic = backend.state.value.archiveEpisodes
    step("ia_etree_browse", liveMusic.isNotEmpty(),
        "count=${liveMusic.size} first=${liveMusic.firstOrNull()?.showTitle} error=${backend.state.value.archiveError}")
    if (liveMusic.isNotEmpty()) {
        val concert = liveMusic.first()
        backend.playArchiveEpisode(concert.savedId)
        waitUntil(25_000) {
            backend.state.value.archivePlaying?.savedId == concert.savedId &&
                !backend.state.value.archiveLoading
        }
        val etreeTracks = backend.state.value.archiveTracks
        val hasMultiTracks = etreeTracks.size > 1 && etreeTracks.all { it.audioUrl.isNotBlank() }
        step("ia_etree_tracks", hasMultiTracks,
            "count=${etreeTracks.size} first=${etreeTracks.firstOrNull()?.title}")
        if (hasMultiTracks) {
            backend.seekArchiveTrack(1)
            val switched = waitUntilReturn(20_000) {
                backend.state.value.archiveCurrentTrackIndex == 1 &&
                    backend.state.value.nowPlaying.isPlaying &&
                    backend.state.value.archivePositionMs > 500
            }
            step("ia_etree_pick_song", switched,
                "index=${backend.state.value.archiveCurrentTrackIndex} song=${etreeTracks[1].title} posMs=${backend.state.value.archivePositionMs}")
        }
    }

    // 11. A random vintage broadcast out of the collections.
    backend.playRandomArchive()
    waitUntil(45_000) { backend.state.value.archivePlaying != null }
    val random = backend.state.value.archivePlaying
    step("ia_random", random != null, "picked=${random?.showTitle} error=${backend.state.value.archiveError}")

    backend.stopPlayback()
    return ok
}

/** Waits until the condition holds; true when it did within the timeout. */
private fun waitUntilReturn(timeoutMs: Long, condition: () -> Boolean): Boolean {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (condition()) return true
        Thread.sleep(250)
    }
    return condition()
}

private fun handleCapture(exchange: HttpExchange, captured: MutableList<String>) {
    val body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
    val path = exchange.requestURI.path
    val query = exchange.requestURI.rawQuery.orEmpty()
    val host = exchange.requestHeaders.getFirst("Host").orEmpty()
    val methodParam = Regex("method=([^&]+)").find(query)?.groupValues?.get(1)
        ?: Regex("method=([^&]+)").find(body)?.groupValues?.get(1)
        ?: ""
    val kind = when {
        path.contains("/2.0") && methodParam == "track.scrobble" -> "lastfm-scrobble"
        path.contains("/2.0") && methodParam == "track.updateNowPlaying" -> "lastfm-nowplaying"
        path.contains("/2.0") && methodParam == "auth.getMobileSession" -> "lastfm-auth"
        path.contains("/validate-token") -> "listenbrainz-validate"
        body.contains("\"listen_type\":\"playing_now\"") -> "listenbrainz-nowplaying"
        body.contains("\"listen_type\":\"single\"") -> "listenbrainz-single"
        else -> "other:$path"
    }
    val redactedQuery = query
        .replace(Regex("sk=[^&]+"), "sk=[redacted]")
        .replace(Regex("api_key=[^&]+"), "api_key=[redacted]")
        .replace(Regex("api_sig=[^&]+"), "api_sig=[redacted]")
    val redactedBody = body
        .replace(Regex("\"token\"\\s*:\\s*\"[^\"]+\""), "\"token\":\"[redacted]\"")
    captured.add("$kind host=$host query=${redactedQuery.take(320)} body=${redactedBody.take(320)}")
    val response = when {
        path.contains("/validate-token") -> "{\"valid\":true,\"user_name\":\"livecheck\"}"
        path.contains("/2.0") && methodParam == "auth.getMobileSession" ->
            "{\"session\":{\"name\":\"livecheck\",\"key\":\"capture-session-key\",\"subscriber\":0}}"
        path.contains("/2.0") -> "{\"nowplaying\":{},\"scrobbles\":{\"scrobble\":{}},\"user\":{\"name\":\"livecheck\"}}"
        else -> "{\"status\":\"ok\"}"
    }
    val bytes = response.toByteArray(StandardCharsets.UTF_8)
    exchange.responseHeaders.add("Content-Type", "application/json")
    exchange.sendResponseHeaders(200, bytes.size.toLong())
    exchange.responseBody.use { it.write(bytes) }
    if (captured.size > 200) {
        synchronized(captured) {
            while (captured.size > 200) captured.removeAt(0)
        }
    }
}

private fun summarizeCaptured(captured: List<String>): String {
    synchronized(captured) {
        val counts = LinkedHashMap<String, Int>()
        for (entry in captured) {
            val kind = entry.substringBefore(' ')
            counts[kind] = (counts[kind] ?: 0) + 1
        }
        return counts.entries.joinToString(",") { "${it.key}:${it.value}" }
    }
}

private fun chooseStation(state: UiState, match: String, index: Int): StationUi? {
    val stations = state.stations
    if (stations.isEmpty()) return null
    if (match.isNotBlank()) {
        val found = stations.firstOrNull { it.name.contains(match, ignoreCase = true) }
        if (found != null) return found
        println("LIVE_CHECK no station matched '$match'; falling back to index $index")
    }
    return stations.getOrNull(index.coerceIn(0, stations.size - 1))
}

private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (condition()) return
        Thread.sleep(100)
    }
}
