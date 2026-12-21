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
    try {
        waitUntil(20_000) { backend.state.value.vlcAvailable || backend.state.value.vlcError != null }
        val initial = backend.state.value
        println("LIVE_CHECK vlcAvailable=${initial.vlcAvailable} backend='${initial.vlcBackend}' error=${initial.vlcError}")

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
            val plaintextAbsent = vaultFile.isFile && !rawVault.contains("livecheck-session-key")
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

        val station = chooseStation(directoryState, stationMatch, stationIndex)
        if (station == null) {
            println("LIVE_CHECK_RESULT ok=false reason=no-matching-station")
            return
        }
        println("LIVE_CHECK selected name='${station.name}' subtitle='${station.subtitle}'")

        if (customCheck) {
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

        backend.selectStation(station.key)

        var playingObserved = false
        var metadataObserved = false
        var artworkObserved = false
        var customObserved = false
        var errorObserved: String? = null
        var reconnectObserved = false
        var reconnectReturnedPlaying = false
        var reconnectRequestedSecond = -1
        val seenTracks = LinkedHashSet<String>()
        val seenStates = LinkedHashSet<String>()
        var maxHistory = 0
        var maxListened = 0
        var maxInputBytes = 0L
        var maxDecodedAudio = 0
        var maxBuffersPlayed = 0
        var printedHistory = 0
        var printedScrobbles = 0
        val startedAt = System.currentTimeMillis()

        for (second in 1..durationSeconds) {
            Thread.sleep(1000)
            val st = backend.state.value
            val np = st.nowPlaying
            seenStates.add(np.playbackState)
            if (np.playbackState == "Playing") playingObserved = true
            if (np.playbackState.startsWith("Reconnecting")) reconnectObserved = true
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
                println("LIVE_CHECK t=${second}s state=${np.playbackState} title='${np.title}' artist='${np.artist}' source=${np.source}/${np.freshness} listened=${np.listenedSeconds}s min=${np.minimumSeconds}s history=${st.history.size} tracks=${seenTracks.size} artwork=${!np.artworkPath.isNullOrBlank()} scrobbles=${st.scrobbles.size} reconnectAttempt=${np.reconnectAttempt} error=${np.error} diag=[$diag] capture=[$scrobbleCounts]")
            }
        }

        val finalState = backend.state.value
        val counts = summarizeCaptured(captured)
        println("LIVE_CHECK final state=${finalState.nowPlaying.playbackState} title='${finalState.nowPlaying.title}' artist='${finalState.nowPlaying.artist}' album='${finalState.nowPlaying.album}' source=${finalState.nowPlaying.source}/${finalState.nowPlaying.freshness} rule=${finalState.nowPlaying.rule}")
        println("LIVE_CHECK seenStates=$seenStates")
        println("LIVE_CHECK seenTracks=$seenTracks")
        println("LIVE_CHECK capturedScrobbles=$captured")
        println("LIVE_CHECK scrobbleRecords=${finalState.scrobbles.size}")
        val customOk = !customCheck || customObserved
        val reconnectOk = reconnectAt <= 0 || reconnectReturnedPlaying
        val ok = authResultOk && playingObserved && metadataObserved && maxInputBytes > 0 && customOk && reconnectOk
        println("LIVE_CHECK_RESULT ok=$ok vlcAvailable=${finalState.vlcAvailable} playingObserved=$playingObserved metadataObserved=$metadataObserved tracks=${seenTracks.size} trackChanges=${seenTracks.size > 1} artworkObserved=$artworkObserved customCheck=$customCheck customObserved=$customObserved maxHistory=$maxHistory maxListened=$maxListened maxInputBytes=$maxInputBytes maxDecodedAudio=$maxDecodedAudio maxBuffersPlayed=$maxBuffersPlayed reconnectAttempted=${reconnectAt > 0} reconnectObserved=$reconnectObserved reconnectReturnedPlaying=$reconnectReturnedPlaying error=$errorObserved scrobbleRecords=${finalState.scrobbles.size} capture=[$counts] duration=${(System.currentTimeMillis() - startedAt) / 1000}s")
        exitCode = if (ok) 0 else 1
    } catch (_: AuthOnlyDone) {
        exitCode = if (authResultOk) 0 else 1
    } catch (failure: Throwable) {
        println("LIVE_CHECK failed: ${failure.javaClass.simpleName}: ${failure.message}")
        failure.printStackTrace()
        exitCode = 1
    } finally {
        backend.shutdown()
        captureServer?.stop(0)
        customServer?.stop(0)
        try {
            dataDir.deleteRecursively()
        } catch (_: Throwable) {
        }
    }
    exitProcess(exitCode)
}

private class AuthOnlyDone : RuntimeException()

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
