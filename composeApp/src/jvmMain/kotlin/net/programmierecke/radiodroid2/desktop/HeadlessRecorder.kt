package net.programmierecke.radiodroid2.desktop

import net.programmierecke.radiodroid2.desktop.core.AppStore
import net.programmierecke.radiodroid2.desktop.core.DesktopStation
import net.programmierecke.radiodroid2.desktop.core.IcyMetadataReader
import net.programmierecke.radiodroid2.desktop.core.MetadataPipeline
import net.programmierecke.radiodroid2.desktop.core.RecordingRecord
import net.programmierecke.radiodroid2.desktop.core.ScrobbleRadioService
import net.programmierecke.radiodroid2.desktop.core.StreamRecorder
import net.programmierecke.radiodroid2.recording.AudioContainer
import net.programmierecke.radiodroid2.recording.RecordingFileNaming
import net.programmierecke.radiodroid2.recording.RecordingSideCar
import net.programmierecke.radiodroid2.recording.RecordingTimeline
import net.programmierecke.radiodroid2.recording.hls.HlsStreamRecorder
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence
import net.programmierecke.radiodroid2.recording.schedule.ScheduleResult
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording
import net.programmierecke.radiodroid2.station.live.metadata.MetadataSource
import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * The capture process of an OS-scheduled recording, the desktop equivalent
 * of Android's ScheduledRecordingService: it starts from the OS task, waits
 * the exact padding, records the stream for the named duration, writes the
 * .cue.txt timeline and the recording entry, and exits - without a window
 * and without touching the settings of the user.
 *
 * <p>When it starts more than ten minutes late (a sleeping machine, a
 * missed task), the recording is skipped with Android's exact result, as
 * ScheduleStartPolicy decides on the phone.</p>
 */
object HeadlessRecorder {

    /** Android's ScheduleStartPolicy grace: later than this, the show is skipped. */
    const val GRACE_MILLIS = 10 * 60_000L

    fun run(uid: Int): Int {
        val store = AppStore.defaultStore()
        val http = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
        val schedule = store.loadSchedules().firstOrNull { it.uid == uid } ?: run {
            println("HEADLESS_RECORD uid=$uid result=unknown-schedule")
            return 2
        }
        if (!schedule.isUsable() || !schedule.enabled) {
            println("HEADLESS_RECORD uid=$uid result=unusable-schedule")
            return 2
        }
        val zone = java.util.TimeZone.getDefault()
        val now = System.currentTimeMillis()
        // The occurrence this task was registered for: the next one at or
        // after the moment the process started.
        val occurrence = ScheduleOccurrence.nextFireAt(
            schedule.getKind(), schedule.startMinuteOfDay, schedule.daysOfWeek,
            schedule.oneTimeAt, now - 1, zone)
        if (occurrence == ScheduleOccurrence.NONE) {
            markResult(store, schedule, ScheduleResult.SKIPPED_TOO_LATE)
            println("HEADLESS_RECORD uid=$uid result=no-occurrence")
            return 3
        }
        if (now > occurrence + GRACE_MILLIS) {
            markResult(store, schedule, ScheduleResult.SKIPPED_TOO_LATE)
            println("HEADLESS_RECORD uid=$uid result=skipped-too-late occurrence=$occurrence")
            return 3
        }
        val startAt = occurrence - schedule.paddingBeforeSeconds * 1000L
        if (now < startAt) {
            // The OS task fired early (the padding minute); wait exactly.
            try {
                Thread.sleep(startAt - now)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return 4
            }
        }
        val station = DesktopStation.fromJson(JSONObject()
            .put("stationuuid", schedule.stationUuid)
            .put("name", schedule.stationName.ifBlank { schedule.stationUuid })
            .put("url", schedule.streamUrl)
            .put("url_resolved", schedule.streamUrl))
        val timeline = RecordingTimeline()
        val record = RecordingRecord().apply {
            id = UUID.randomUUID().toString()
            stationKey = station.key()
            stationName = station.name
            streamUrl = schedule.streamUrl
            startedAtMillis = System.currentTimeMillis()
            status = "RECORDING"
            detail = "Recording..."
        }
        store.getRecordingsDir()
        val recordings = store.loadRecordings().toMutableList()
        recordings.add(record)
        store.saveRecordings(recordings)
        markResult(store, schedule, ScheduleResult.NONE, inProgress = true, startedAt = occurrence)

        val title = schedule.title.ifBlank { schedule.stationName }
        val baseName = RecordingFileNaming.buildNameOfAProgram(title, "", "", System.currentTimeMillis())
        val stopAt = occurrence + schedule.durationMinutes * 60_000L + schedule.paddingAfterSeconds * 1000L
        val startedAtMillis = System.currentTimeMillis()

        var fileName = ""
        var sidecarName = ""
        var container = ""
        val listener = object : RecordingListener {
            override fun onTarget(name: String, ext: String, sidecar: String) {
                fileName = name
                sidecarName = sidecar
                container = ext
            }
        }

        val metadataThread = if (station.isHls) {
            // HLS carries no ICY: the station's bundled ScrobbleRadio connector
            // feeds the timeline, polled at most once a minute.
            startDiscoveryTimeline(store, http, station, timeline, record, schedule)
        } else {
            startIcyTimeline(http, station, timeline, record, schedule)
        }

        var complete = false
        var message = ""
        try {
            if (station.isHls) {
                val handle = HlsStreamRecorder.start(http, schedule.streamUrl, store.getRecordingsDir(),
                    baseName, object : HlsStreamRecorder.Listener {
                        override fun onTarget(audioFile: File, hlsContainer: AudioContainer, contentType: String) {
                            listener.onTarget(audioFile.name, hlsContainer.getExtension(),
                                RecordingSideCar.fileNameFor(audioFile.name))
                        }

                        override fun onProgress(bytesWritten: Long) {
                        }

                        override fun onFinished(hlsComplete: Boolean, bytes: Long, hlsMessage: String) {
                            complete = hlsComplete
                            message = hlsMessage
                            record.sizeBytes = bytes
                        }
                    })
                waitUntil(stopAt)
                handle.stop()
                waitUntil(10_000) { handle.isFinished }
            } else {
                val handle = StreamRecorder.start(http, schedule.streamUrl, store.getRecordingsDir(),
                    baseName, "", object : StreamRecorder.Listener {
                        override fun onTarget(audioFile: File, streamContainer: AudioContainer, contentType: String) {
                            listener.onTarget(audioFile.name, streamContainer.getExtension(),
                                RecordingSideCar.fileNameFor(audioFile.name))
                        }

                        override fun onProgress(bytesWritten: Long) {
                        }

                        override fun onFinished(streamComplete: Boolean, bytes: Long, streamMessage: String) {
                            complete = streamComplete
                            message = streamMessage
                            record.sizeBytes = bytes
                        }
                    })
                waitUntil(stopAt)
                handle.stop()
                waitUntil(10_000) { handle.isFinished }
            }
        } catch (failure: Throwable) {
            message = failure.javaClass.simpleName + (failure.message?.let { ": $it" } ?: "")
        } finally {
            try {
                metadataThread?.interrupt()
            } catch (_: Throwable) {
            }
        }

        val finalBytes = record.sizeBytes
        record.endedAtMillis = System.currentTimeMillis()
        record.status = when {
            finalBytes <= 0L -> "FAILED"
            complete -> "RECORDED"
            else -> "INCOMPLETE"
        }
        record.detail = message
        if (finalBytes > 0L && fileName.isNotBlank()) {
            record.fileName = fileName
            record.sidecarName = sidecarName
            record.container = container
            try {
                File(store.getRecordingsDir(), sidecarName).writeText(
                    synchronized(timeline) { timeline.toCueSheet(fileName) })
            } catch (_: Throwable) {
            }
        }
        val fresh = store.loadRecordings().toMutableList()
        val index = fresh.indexOfFirst { it.id == record.id }
        if (index >= 0) fresh[index] = record else fresh.add(record)
        store.saveRecordings(fresh)

        val result = when (record.status) {
            "RECORDED" -> ScheduleResult.RECORDED
            "INCOMPLETE" -> ScheduleResult.INCOMPLETE
            else -> ScheduleResult.FAILED
        }
        markResult(store, schedule, result, recordingName = fileName)
        println("HEADLESS_RECORD uid=$uid result=$result bytes=$finalBytes file='$fileName' " +
            "timeline=${synchronized(timeline) { timeline.size() }} " +
            "elapsed=${(System.currentTimeMillis() - startedAtMillis) / 1000}s")
        return if (result == ScheduleResult.RECORDED || result == ScheduleResult.INCOMPLETE) 0 else 1
    }

    private interface RecordingListener {
        fun onTarget(name: String, ext: String, sidecar: String)
    }

    /** The ICY reader of a progressive headless capture feeds the timeline. */
    private fun startIcyTimeline(http: OkHttpClient, station: DesktopStation,
                                 timeline: RecordingTimeline, record: RecordingRecord,
                                 schedule: ScheduledRecording): Thread? {
        val pipeline = MetadataPipeline()
        val reader = IcyMetadataReader()
        val thread = Thread({
            val listener = object : IcyMetadataReader.Listener {
                override fun onConnected() {}
                override fun onStreamInfo(icyName: String, icyBitrate: String) {}
                override fun onStreamTitle(streamTitle: String, streamUrl: String) {
                    if (streamTitle.isBlank()) return
                    val now = System.currentTimeMillis()
                    val result = pipeline.process(station.key(), station.name, streamTitle,
                        "", "", MetadataSource.STREAM, now, 0L, TrackFreshness.VERIFIED)
                    if (!result.newEvent || !result.metadata.hasSong()) return
                    synchronized(timeline) {
                        timeline.add(now - record.startedAtMillis,
                            result.metadata.getSongArtist(), result.metadata.getSongTitle())
                    }
                }

                override fun onEnded() {}
                override fun onError(message: String) {}
            }
            try {
                reader.start(station.playbackUrl, listener)
                while (!Thread.currentThread().isInterrupted) {
                    Thread.sleep(1000)
                }
            } catch (_: InterruptedException) {
            } catch (_: Throwable) {
            } finally {
                try {
                    reader.stop()
                } catch (_: Throwable) {
                }
            }
        }, "HeadlessIcy")
        thread.isDaemon = true
        thread.start()
        return thread
    }

    /** The discovery poller of an HLS headless capture feeds the timeline. */
    private fun startDiscoveryTimeline(store: AppStore, http: OkHttpClient, station: DesktopStation,
                                       timeline: RecordingTimeline, record: RecordingRecord,
                                       schedule: ScheduledRecording): Thread? {
        val service = ScrobbleRadioService(http)
        val entry = try {
            service.find(station)
        } catch (_: Throwable) {
            null
        } ?: return null
        val pipeline = MetadataPipeline()
        val thread = Thread({
            while (!Thread.currentThread().isInterrupted) {
                val now = System.currentTimeMillis()
                try {
                    val track = service.fetch(entry, station, now)
                    if (track != null && !track.requiresAudioIdentity && track.fresh(now)) {
                        val result = pipeline.process(station.key(), station.name, track.title,
                            track.artist, track.album, MetadataSource.DISCOVERY, now, track.stamp,
                            TrackFreshness.RECENT)
                        if (result.newEvent && result.metadata.hasSong()) {
                            synchronized(timeline) {
                                timeline.add(now - record.startedAtMillis,
                                    result.metadata.getSongArtist(), result.metadata.getSongTitle())
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
                try {
                    Thread.sleep(60_000)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "HeadlessDiscovery")
        thread.isDaemon = true
        thread.start()
        return thread
    }

    private fun markResult(store: AppStore, schedule: ScheduledRecording, result: ScheduleResult,
                           inProgress: Boolean = false, startedAt: Long = 0L,
                           recordingName: String? = null) {
        val fresh = store.loadSchedules().toMutableList()
        val current = fresh.firstOrNull { it.uid == schedule.uid } ?: return
        if (result != ScheduleResult.NONE) current.setLastResult(result)
        current.inProgress = inProgress
        if (startedAt > 0L) current.lastStartedAt = startedAt
        if (recordingName != null) current.lastRecordingName = recordingName
        store.saveSchedules(fresh)
    }

    private fun waitUntil(stopAtMillis: Long) {
        while (System.currentTimeMillis() < stopAtMillis) {
            val remaining = stopAtMillis - System.currentTimeMillis()
            try {
                Thread.sleep(minOf(remaining, 1_000L))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }

    private fun waitUntil(timeoutMillis: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }
}
