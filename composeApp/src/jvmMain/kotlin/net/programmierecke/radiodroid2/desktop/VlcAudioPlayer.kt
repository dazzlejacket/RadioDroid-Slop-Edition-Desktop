package net.programmierecke.radiodroid2.desktop

import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.base.callback.DefaultAudioCallbackAdapter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real audio playback through VLCJ / libVLC.
 *
 * The desktop app deliberately uses libVLC's native network/audio stack
 * instead of a hand-written demuxer. Stream recovery is still owned by one
 * place (the backend's ported ReconnectController), not by VLC's retry loop.
 *
 * A second, silent media player feeds the Suzuki Recognition tap: libVLC
 * converts the decoded audio of the stream to mono PCM16 at the requested
 * rate and hands it to the audio callback instead of an audio device.
 */
class VlcAudioPlayer(private val listener: Listener) {

    interface Listener {
        fun onVlcState(generation: Long, state: VlcState)
        fun onVlcError(generation: Long, message: String)
        fun onVlcTime(generation: Long, positionMs: Long)
        fun onVlcAudioQuality(generation: Long, quality: net.programmierecke.radiodroid2.station.StreamQuality) {}
    }

    enum class VlcState { CONNECTING, BUFFERING, PLAYING, PAUSED, STOPPED, ENDED, ERROR }

    /** Cumulative libVLC counters used to prove that bytes and audible output are moving. */
    data class AudioProgressSample(
        val inputBytesRead: Long,
        val decodedAudio: Long,
        val audioBuffersPlayed: Long
    )

    private var factory: MediaPlayerFactory? = null
    private var player: MediaPlayer? = null
    private val currentGeneration = java.util.concurrent.atomic.AtomicLong(0)
    @Volatile private var currentUrlIsHls: Boolean = false
    @Volatile private var lastQualitySampleMs: Long = 0L
    @Volatile private var lastReportedQuality: net.programmierecke.radiodroid2.station.StreamQuality? = null
    @Volatile private var requestedVolume: Int = 80
    @Volatile private var requestedMuted: Boolean = false
    @Volatile private var applyVolumeAtFirstTime: Boolean = false

    var available: Boolean = false
        private set
    var initializationError: String? = null
        private set
    var initializationDiagnostics: String = ""
        private set
    var backendDescription: String = "VLCJ / libVLC"
        private set

    private interface PosixLibC : com.sun.jna.Library {
        fun setenv(name: String, value: String, overwrite: Int): Int
        companion object {
            val INSTANCE: PosixLibC? by lazy {
                try {
                    com.sun.jna.Native.load("c", PosixLibC::class.java)
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    private val eventListener = object : MediaPlayerEventAdapter() {
        override fun opening(mediaPlayer: MediaPlayer) = emitState(VlcState.CONNECTING)
        override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) = emitState(VlcState.BUFFERING)
        override fun playing(mediaPlayer: MediaPlayer) {
            applyRequestedVolume(mediaPlayer)
            emitState(VlcState.PLAYING)
            probeAudioQuality(mediaPlayer, force = true)
        }
        override fun paused(mediaPlayer: MediaPlayer) = emitState(VlcState.PAUSED)
        override fun stopped(mediaPlayer: MediaPlayer) = emitState(VlcState.STOPPED)
        override fun finished(mediaPlayer: MediaPlayer) = emitState(VlcState.ENDED)
        override fun error(mediaPlayer: MediaPlayer) {
            val gen = currentGeneration.get()
            if (gen != 0L) {
                listener.onVlcError(gen, "The stream could not be played")
            }
        }
        override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
            val gen = currentGeneration.get()
            if (gen != 0L && newTime >= 0) {
                if (applyVolumeAtFirstTime) {
                    applyVolumeAtFirstTime = false
                    applyRequestedVolume(mediaPlayer)
                }
                listener.onVlcTime(gen, newTime)
                probeAudioQuality(mediaPlayer, force = false)
            }
        }
        override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
            // Live radio normally reports 0; nothing to display as a duration.
        }
    }

    private fun emitState(state: VlcState) {
        val gen = currentGeneration.get()
        if (gen != 0L) listener.onVlcState(gen, state)
    }

    /**
     * libVLC drops a volume written before its audio output exists. The
     * requested value is therefore kept here and written again when playback
     * reaches PLAYING; the user never hears a burst at VLC's default volume.
     */
    private fun applyRequestedVolume(mediaPlayer: MediaPlayer) {
        try {
            mediaPlayer.audio().setVolume(requestedVolume)
            mediaPlayer.audio().setMute(requestedMuted)
        } catch (_: Throwable) {
        }
    }

    private fun probeAudioQuality(mediaPlayer: MediaPlayer, force: Boolean) {
        val gen = currentGeneration.get()
        if (gen == 0L) return
        val now = System.currentTimeMillis()
        if (!force && now - lastQualitySampleMs < 2000L) return
        lastQualitySampleMs = now
        try {
            val info = mediaPlayer.media().info() ?: return
            val tracks = info.audioTracks() ?: return
            val track = tracks.firstOrNull() ?: return
            val codecName = track.codecName() ?: track.codecDescription() ?: ""
            var bitrateBps = track.bitRate()
            if (bitrateBps <= 0) {
                val stats = info.statistics()
                val inputBps = ((stats?.inputBitrate() ?: 0f) * 8_000_000f).toInt()
                val demuxBps = ((stats?.demuxBitrate() ?: 0f) * 8_000_000f).toInt()
                bitrateBps = if (demuxBps > 8_000) demuxBps else if (inputBps > 8_000) inputBps else 0
            }
            val sampleRate = track.rate()
            val channels = track.channels()
            val quality = net.programmierecke.radiodroid2.station.StreamQuality.verified(
                codecName, null, bitrateBps, sampleRate, channels, currentUrlIsHls
            )
            if (!quality.isEmpty() && quality != lastReportedQuality) {
                lastReportedQuality = quality
                listener.onVlcAudioQuality(gen, quality)
            }
        } catch (_: Throwable) {
        }
    }

    fun initialize(): Boolean {
        if (factory != null) return true
        val diag = StringBuilder()
        diag.appendLine("VLC native initialization diagnostics:")
        diag.appendLine("  os.name=${System.getProperty("os.name")} os.arch=${System.getProperty("os.arch")} java.version=${System.getProperty("java.version")}")
        diag.appendLine("  java.home=${System.getProperty("java.home")}")
        diag.appendLine("  user.dir=${System.getProperty("user.dir")}")
        diag.appendLine("  compose.application.resources.dir=${System.getProperty("compose.application.resources.dir", "<unset>")}")
        try {
            ProcessHandle.current().info().command().ifPresent { cmd ->
                diag.appendLine("  process.command=$cmd")
            }
        } catch (_: Throwable) {
        }
        return try {
            val searched = mutableListOf<String>()
            val bundled = findBundledVlc(searched)
            diag.appendLine("  bundled.found=${bundled?.absolutePath ?: "<none>"}")
            if (bundled == null) {
                diag.appendLine("  searched.candidates (${searched.size}):")
                searched.take(25).forEach { diag.appendLine("    - $it") }
            }
            val args = mutableListOf(
                "--no-video",
                "--no-video-title-show",
                "--no-osd",
                "--quiet",
                "--intf=dummy"
            )
            var discovered = false
            var discovery: NativeDiscovery? = null
            if (bundled != null) {
                val libraryDir = bundled.absolutePath
                val bundledHome = if (bundled.name.equals("lib", ignoreCase = true) && bundled.parentFile != null) {
                    bundled.parentFile
                } else {
                    bundled
                }
                System.setProperty("VLC_HOME", bundledHome.absolutePath)
                val pluginsDir = listOf(
                    File(bundled, "plugins"),
                    File(bundledHome, "plugins")
                ).firstOrNull { it.isDirectory }
                diag.appendLine("  bundled.home=${bundledHome.absolutePath}")
                diag.appendLine("  bundled.plugins=${pluginsDir?.absolutePath ?: "<missing>"} (entries=${pluginsDir?.listFiles()?.size ?: 0})")
                val dylibs = bundled.listFiles()?.map { it.name }?.sorted()?.take(20) ?: emptyList()
                diag.appendLine("  bundled.files=$dylibs")

                // On macOS/Linux, libvlccore reads POSIX getenv("VLC_PLUGIN_PATH")
                // (Java System.setProperty is invisible to native C code).
                if (!isWindows() && pluginsDir != null) {
                    val rc = try {
                        PosixLibC.INSTANCE?.setenv("VLC_PLUGIN_PATH", pluginsDir.absolutePath, 1) ?: -1
                    } catch (e: Throwable) {
                        diag.appendLine("  setenv(VLC_PLUGIN_PATH) threw: $e")
                        -1
                    }
                    diag.appendLine("  setenv(VLC_PLUGIN_PATH)=rc:$rc")
                }

                // Configure bundled libVLC + libvlccore before ANY JNA/VLCJ class loads
                // the native library. NativeDiscovery itself calls libvlc_new(), so it
                // must not run when a bundled runtime is present.
                val previous = System.getProperty("jna.library.path", "")
                val combined = if (previous.isNullOrBlank()) libraryDir else libraryDir + File.pathSeparator + previous
                System.setProperty("jna.library.path", combined)
                diag.appendLine("  jna.library.path=$combined")
                val vlcLibName = uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil.getLibVlcLibraryName()
                val coreLibName = uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil.getLibVlcCoreLibraryName()
                com.sun.jna.NativeLibrary.addSearchPath(vlcLibName, libraryDir)
                com.sun.jna.NativeLibrary.addSearchPath(coreLibName, libraryDir)

                // On macOS, preload libvlccore from the bundled directory BEFORE libvlc
                // so dyld resolves @loader_path/@rpath references cleanly inside the .app.
                if (isMac()) {
                    try {
                        val coreFile = File(bundled, "libvlccore.dylib")
                        if (coreFile.isFile) {
                            System.load(coreFile.absolutePath)
                            diag.appendLine("  preloaded=${coreFile.absolutePath}")
                        }
                        com.sun.jna.NativeLibrary.getInstance(coreLibName)
                        diag.appendLine("  jna.preloaded=$coreLibName")
                    } catch (preloadErr: Throwable) {
                        diag.appendLine("  preload warning: ${preloadErr.javaClass.name}: ${preloadErr.message}")
                    }
                }
            } else {
                val nativeDiscovery = NativeDiscovery()
                discovery = nativeDiscovery
                discovered = nativeDiscovery.discover()
                diag.appendLine("  system.discovery=$discovered path=${nativeDiscovery.discoveredPath()}")
                if (!discovered) {
                    initializationError = "Audio engine (VLC) was not found. Reinstall RadioDroid or install VLC 64-bit."
                    initializationDiagnostics = diag.toString()
                    available = false
                    return false
                }
            }
            val createdFactory = MediaPlayerFactory(discovery, *args.toTypedArray())
            val createdPlayer = createdFactory.mediaPlayers().newMediaPlayer()
            createdPlayer.events().addMediaPlayerEventListener(eventListener)
            factory = createdFactory
            player = createdPlayer
            available = true
            initializationError = null
            backendDescription = if (bundled != null) {
                "VLCJ / libVLC (bundled: ${bundled.absolutePath})"
            } else if (discovered) {
                "VLCJ / libVLC (${discovery?.discoveredPath() ?: "system"})"
            } else {
                "VLCJ / libVLC"
            }
            diag.appendLine("  status=OK backend=$backendDescription")
            initializationDiagnostics = diag.toString()
            true
        } catch (failure: Throwable) {
            val sw = java.io.StringWriter()
            failure.printStackTrace(java.io.PrintWriter(sw))
            diag.appendLine("  status=FAILED exception=${failure.javaClass.name}: ${failure.message}")
            diag.appendLine(sw.toString())
            initializationDiagnostics = diag.toString()
            val detail = failure.message?.lineSequence()?.firstOrNull()?.take(180)?.takeIf { it.isNotBlank() }
            initializationError = if (detail != null) {
                "Audio engine failed to initialize (${failure.javaClass.simpleName}: $detail). See Troubleshooting → Show log for full details."
            } else {
                "Audio engine failed to initialize (${failure.javaClass.simpleName}). See Troubleshooting → Show log for full details."
            }
            available = false
            false
        }
    }

    private fun findBundledVlc(searchedOut: MutableList<String>? = null): File? {
        val candidates = linkedSetOf<File>()
        System.getProperty("radiodroid.vlc.path")?.takeIf { it.isNotBlank() }?.let { candidates.add(File(it)) }
        System.getenv("VLC_HOME")?.takeIf { it.isNotBlank() }?.let { candidates.add(File(it)) }
        System.getenv("RADIODROID_VLC_DIR")?.takeIf { it.isNotBlank() }?.let { candidates.add(File(it)) }

        // Most reliable for jpackage macOS .app (Contents/MacOS/RadioDroid) and Windows .exe:
        try {
            ProcessHandle.current().info().command().ifPresent { cmd ->
                var dir: File? = File(cmd).parentFile
                repeat(4) {
                    if (dir != null) {
                        candidates.add(File(dir, "vlc"))
                        candidates.add(File(dir, "Resources/vlc"))
                        candidates.add(File(dir, "Contents/Resources/vlc"))
                        dir = dir.parentFile
                    }
                }
            }
        } catch (_: Throwable) {
        }

        val appDir = File(System.getProperty("user.dir", "."))
        candidates.add(File(appDir, "vlc"))
        candidates.add(File(appDir, "runtime/vlc"))
        candidates.add(File(appDir.parentFile ?: appDir, "vlc"))
        candidates.add(File(appDir.parentFile ?: appDir, "runtime/vlc"))

        System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let { resources ->
            var dir: File? = File(resources)
            repeat(5) {
                if (dir != null) {
                    candidates.add(File(dir, "vlc"))
                    candidates.add(File(dir, "Resources/vlc"))
                    candidates.add(File(dir, "Contents/Resources/vlc"))
                    dir = dir.parentFile
                }
            }
        }
        try {
            val location = VlcAudioPlayer::class.java.protectionDomain?.codeSource?.location
            if (location != null) {
                val jar = File(location.toURI())
                var dir: File? = jar.parentFile
                repeat(5) {
                    if (dir != null) {
                        candidates.add(File(dir, "vlc"))
                        candidates.add(File(dir, "Resources/vlc"))
                        candidates.add(File(dir, "Contents/Resources/vlc"))
                        dir = dir.parentFile
                    }
                }
            }
        } catch (_: Throwable) {
        }
        val libraryName = when {
            isWindows() -> "libvlc.dll"
            isMac() -> "libvlc.dylib"
            else -> "libvlc.so"
        }
        // Layouts: flat vlc/<library> + vlc/plugins (Windows/Linux) or
        // vlc/lib/<library> + ../plugins (VLC.app layout on macOS).
        for (candidate in candidates) {
            for (dir in listOf(candidate, File(candidate, "lib"), File(candidate, "lib/x86_64-linux-gnu"),
                File(candidate, "lib/aarch64-linux-gnu"))) {
                searchedOut?.add(File(dir, libraryName).absolutePath)
                if (File(dir, libraryName).isFile) return dir
            }
        }
        return null
    }

    private fun isWindows(): Boolean = System.getProperty("os.name", "").lowercase().contains("win")
    private fun isMac(): Boolean = System.getProperty("os.name", "").lowercase().contains("mac")

    fun play(url: String, generation: Long, volume: Int, muted: Boolean): Boolean {
        return play(url, generation, volume, muted, 0.0)
    }

    /**
     * Starts playback, optionally at [startSeconds] into the media. A rewind
     * snapshot of the time shift is played this way; live streams pass 0.
     */
    fun play(url: String, generation: Long, volume: Int, muted: Boolean, startSeconds: Double): Boolean {
        val p = player ?: return false
        if (!available) return false
        return try {
            currentGeneration.set(generation)
            currentUrlIsHls = url.lowercase().contains(".m3u8") || url.lowercase().contains("/hls/")
            lastReportedQuality = null
            lastQualitySampleMs = 0L
            requestedVolume = volume.coerceIn(0, 100)
            requestedMuted = muted
            applyVolumeAtFirstTime = true
            p.audio().setVolume(requestedVolume)
            p.audio().setMute(requestedMuted)
            applyEqualizer(
                equalizerEnabledSignal, equalizerPreampSignal, equalizerLevelsSignal
            )
            val options = mutableListOf(
                ":network-caching=1500",
                ":live-caching=1500",
                ":http-reconnect=true",
                ":no-video"
            )
            if (startSeconds > 0.0) {
                options.add(":start-time=" + java.math.BigDecimal.valueOf(startSeconds)
                    .toPlainString())
            }
            val started = p.media().play(url, *options.toTypedArray())
            if (!started) {
                currentGeneration.set(0)
                listener.onVlcError(generation, "The stream address could not be opened")
            }
            started
        } catch (failure: Throwable) {
            currentGeneration.set(0)
            listener.onVlcError(generation, "Playback could not be started")
            false
        }
    }

    fun setPaused(paused: Boolean) {
        try {
            player?.controls()?.setPause(paused)
        } catch (_: Throwable) {
        }
    }

    /** Reads the cumulative stream counters without interpreting them as track metadata. */
    fun audioProgressSample(): AudioProgressSample? {
        val mediaPlayer = player ?: return null
        return try {
            val info = mediaPlayer.media().info() ?: return null
            val stats = uk.co.caprica.vlcj.media.MediaStatistics()
            if (!info.statistics(stats)) {
                null
            } else {
                AudioProgressSample(
                    stats.inputBytesRead().toLong(),
                    stats.decodedAudio().toLong(),
                    stats.audioBuffersPlayed().toLong()
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** The place of the playback inside the media, in milliseconds (0 when unknown). */
    fun positionMs(): Long {
        return try {
            player?.status()?.time() ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    /** The length of the media, in milliseconds (0 when unknown). */
    fun durationMs(): Long {
        return try {
            player?.status()?.length() ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    /** Goes to a place inside the media, in milliseconds. */
    fun seekToMs(positionMs: Long) {
        try {
            player?.controls()?.setTime(positionMs.coerceAtLeast(0L))
        } catch (_: Throwable) {
        }
    }

    fun stop() {
        currentGeneration.set(0)
        try {
            player?.controls()?.stop()
        } catch (_: Throwable) {
        }
    }

    fun setVolume(volume: Int) {
        requestedVolume = volume.coerceIn(0, 100)
        try {
            player?.audio()?.setVolume(requestedVolume)
        } catch (_: Throwable) {
        }
    }

    fun setMuted(muted: Boolean) {
        requestedMuted = muted
        try {
            player?.audio()?.setMute(requestedMuted)
        } catch (_: Throwable) {
        }
    }

    /**
     * Queries libVLC's actual media state. VLC can emit a `buffering` event
     * after `playing` on live HTTP streams, so the backend reconciles against
     * this observed state instead of trusting the last event alone.
     */
    fun observedState(): VlcState? {
        val p = player ?: return null
        return try {
            when (p.media().info().state()) {
                uk.co.caprica.vlcj.player.base.State.PLAYING -> VlcState.PLAYING
                uk.co.caprica.vlcj.player.base.State.BUFFERING -> VlcState.BUFFERING
                uk.co.caprica.vlcj.player.base.State.PAUSED -> VlcState.PAUSED
                uk.co.caprica.vlcj.player.base.State.STOPPED -> VlcState.STOPPED
                uk.co.caprica.vlcj.player.base.State.ENDED -> VlcState.ENDED
                uk.co.caprica.vlcj.player.base.State.ERROR -> VlcState.ERROR
                uk.co.caprica.vlcj.player.base.State.OPENING -> VlcState.CONNECTING
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Audio pipeline statistics used by the live verification harness. */
    fun diagnostic(): String {
        val p = player ?: return "no-player"
        return try {
            val info = p.media().info()
            val tracks = info.audioTracks()
            val stats = uk.co.caprica.vlcj.media.MediaStatistics()
            val hasStats = info.statistics(stats)
            "audioTracks=${tracks?.size ?: 0} state=${info.state()} hasStats=$hasStats " +
                "inputBytesRead=${stats.inputBytesRead()} decodedAudio=${stats.decodedAudio()} " +
                "audioBuffersPlayed=${stats.audioBuffersPlayed()} inputBitrate=${stats.inputBitrate()}"
        } catch (failure: Throwable) {
            "diag-error=${failure.javaClass.simpleName}"
        }
    }

    /** Reads any title tag libVLC exposes for the current stream. */
    fun readVlcTitle(): String {
        return try {
            val media = player?.media() ?: return ""
            val meta = media.meta()
            val nowPlaying = meta.get(uk.co.caprica.vlcj.media.Meta.NOW_PLAYING)
            if (!nowPlaying.isNullOrBlank()) return nowPlaying.trim()
            val title = meta.get(uk.co.caprica.vlcj.media.Meta.TITLE)
            if (!title.isNullOrBlank()) return title.trim()
            ""
        } catch (_: Throwable) {
            ""
        }
    }

    fun release() {
        stop()
        stopSrmListener()
        try {
            player?.release()
        } catch (_: Throwable) {
        }
        try {
            factory?.release()
        } catch (_: Throwable) {
        }
        player = null
        factory = null
        available = false
    }

    // -------------------------------------------------------------- SRM tap

    /** libVLC's equalizer has these ten fixed bands (31.25 Hz .. 16 kHz). */
    val equalizerBandCount = 10

    /** The centre frequencies of libVLC's ten bands, in Hz. */
    val equalizerBandFrequencies: List<Double> = listOf(
        31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0
    )

    /** The level range the sliders offer, in millibel, as Android's default. */
    val equalizerRangeMillibel = 1500

    private var equalizer: uk.co.caprica.vlcj.player.base.Equalizer? = null

    /** The stored equalizer state the backend hands over before each play. */
    @Volatile private var equalizerEnabledSignal = false
    @Volatile private var equalizerPreampSignal = 0
    @Volatile private var equalizerLevelsSignal: List<Int> = emptyList()

    /** Gives the player the stored equalizer state to apply on each play. */
    fun setEqualizerSignal(enabled: Boolean, preampMillibel: Int, levelsMillibel: List<Int>) {
        equalizerEnabledSignal = enabled
        equalizerPreampSignal = preampMillibel
        equalizerLevelsSignal = levelsMillibel
        applyEqualizer(enabled, preampMillibel, levelsMillibel)
    }

    /**
     * Applies the stored equalizer to the player. Levels are millibel
     * relative to zero, converted to the decibel values libVLC wants; an
     * empty or missing list leaves every band at zero.
     */
    fun applyEqualizer(enabled: Boolean, preampMillibel: Int, levelsMillibel: List<Int>) {
        val p = player
        if (p == null || !available) return
        try {
            if (!enabled) {
                p.audio().setEqualizer(null)
                return
            }
            val eq = equalizer ?: uk.co.caprica.vlcj.player.base.Equalizer(equalizerBandCount)
                .also { equalizer = it }
            eq.setPreamp(preampMillibel / 100f)
            for (band in 0 until equalizerBandCount) {
                val level = levelsMillibel.getOrElse(band) { 0 }
                eq.setAmp(band, level / 100f)
            }
            p.audio().setEqualizer(eq)
        } catch (_: Throwable) {
        }
    }

    /** True when the bundled SongRec fingerprint engine can be loaded. */
    val srmEngineAvailable: Boolean
        get() = net.programmierecke.radiodroid2.station.live.metadata.srm.SongRecSignature.available()

    /** The armed PCM window collector for Suzuki Recognition. */
    val srmTap = net.programmierecke.radiodroid2.station.live.metadata.srm.SrmPcmTap()

    private var srmPlayer: MediaPlayer? = null

    /** True when the amem audio output was accepted for the listener. */
    @Volatile private var srmOutputOk = false

    /** How many PCM chunks the recognition callback received (diagnostics). */
    private val srmChunks = java.util.concurrent.atomic.AtomicLong(0)

    /** How many samples the recognition callback received in total (diagnostics). */
    private val srmSampleTotal = java.util.concurrent.atomic.AtomicLong(0)

    /** Its own libVLC instance with the amem audio output forced. */
    private var srmFactory: MediaPlayerFactory? = null

    /** True while the silent recognition listener is running. */
    fun srmListenerRunning(): Boolean = srmPlayer != null

    /** The recognition listener's media state (diagnostics). */
    fun srmListenerState(): String {
        val p = srmPlayer ?: return "none"
        return try {
            "amem=$srmOutputOk chunks=${srmChunks.get()} fed=${srmSampleTotal.get()} " +
                p.media().info().state().toString()
        } catch (_: Throwable) {
            "amem=$srmOutputOk chunks=${srmChunks.get()} fed=${srmSampleTotal.get()} unknown"
        }
    }

    /**
     * Starts the silent recognition listener for a stream: a second media
     * player whose audio output is an audio callback that converts the stream
     * to mono PCM16 at [sampleRate] and feeds [srmTap]. The listener's own
     * playback is never audible.
     */
    fun startSrmListener(url: String, sampleRate: Int): Boolean {
        if (!available || !srmEngineAvailable) return false
        stopSrmListener()
        return try {
            // The recognition listener gets its own libVLC instance with the
            // amem audio output forced at the factory level - libVLC 3 does
            // not reliably hand PCM to callbacks when amem is selected on an
            // existing instance (the main player keeps the normal output).
            val f = srmFactory ?: MediaPlayerFactory(
                "--aout=amem",
                "--no-video",
                "--no-video-title-show",
                "--no-osd",
                "--quiet",
                "--intf=dummy"
            ).also { srmFactory = it }
            val listenerPlayer = f.mediaPlayers().newMediaPlayer()
            srmOutputOk = try {
                listenerPlayer.audio().setOutput("amem")
            } catch (_: Throwable) {
                false
            }
            listenerPlayer.audio().callback("S16N", sampleRate, 1,
                // The block size of the adapter is the number of bytes of one
                // sample of the format above - S16N mono is two bytes a
                // sample. A larger number makes the adapter read past the end
                // of the native buffer on every chunk (JNA "Invalid memory
                // access"), so onPlay never runs and the tap stays empty.
                object : DefaultAudioCallbackAdapter(2) {
                    override fun onPlay(mediaPlayer: MediaPlayer?, data: ByteArray?, dataSize: Int, pts: Long) {
                        // `dataSize` of the vlcj callback is the sample
                        // count of the format above; the byte length of the
                        // buffer is data.size, and reading only half of it
                        // halves the sample rate the fingerprinter sees.
                        if (data == null || data.size < 2) return
                        srmChunks.incrementAndGet()
                        val samples = ShortArray(data.size / 2)
                        ByteBuffer.wrap(data, 0, data.size - data.size % 2)
                            .order(ByteOrder.nativeOrder()).asShortBuffer().get(samples)
                        srmSampleTotal.addAndGet(samples.size.toLong())
                        srmTap.feed(samples, 0, samples.size)
                    }
                })
            srmTap.arm(sampleRate)
            listenerPlayer.media().play(url, ":aout=amem", ":network-caching=1500", ":no-video")
            srmPlayer = listenerPlayer
            true
        } catch (_: Throwable) {
            try {
                srmPlayer?.release()
            } catch (_: Throwable) {
            }
            srmPlayer = null
            false
        }
    }

    /** Stops the recognition listener and drops any armed window. */
    fun stopSrmListener() {
        val current = srmPlayer
        srmPlayer = null
        try {
            current?.controls()?.stop()
        } catch (_: Throwable) {
        }
        try {
            current?.release()
        } catch (_: Throwable) {
        }
        try {
            srmFactory?.release()
        } catch (_: Throwable) {
        }
        srmFactory = null
        srmChunks.set(0)
        srmSampleTotal.set(0)
        srmOutputOk = false
        srmTap.cancel()
    }
}
