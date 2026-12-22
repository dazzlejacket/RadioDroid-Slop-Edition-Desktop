package net.programmierecke.radiodroid2.desktop

import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * Registers the firing times of the recording schedules with the operating
 * system, so a scheduled recording happens even when the desktop app is not
 * running - the equivalent of Android's AlarmManager alarms.
 *
 * <p>On Windows the OS task is a Task Scheduler entry that launches the
 * packaged RadioDroid executable with {@code --headless-record <uid>}. The
 * registered minute sits at (occurrence - padding), and the headless
 * process waits the exact remaining seconds itself. Only the packaged
 * executable can be registered: a development run has no single file to
 * launch. macOS and Linux builds prepare the same contract but register
 * nothing yet, and the Settings screen says so.</p>
 */
class OsRecordingScheduler {

    /** The packaged executable of this running process, or null in a development run. */
    fun packagedExecutable(): File? {
        return try {
            val command = ProcessHandle.current().info().command().orElse(null) ?: return null
            val file = File(command)
            val name = file.nameWithoutExtension.lowercase()
            if (name == "radiodroid") file else null
        } catch (_: Throwable) {
            null
        }
    }

    /** True when this process runs from the packaged executable on Windows. */
    fun canRegister(): Boolean = packagedExecutable() != null && isWindows()

    private fun isWindows(): Boolean =
        System.getProperty("os.name", "").lowercase().contains("win")

    fun taskName(uid: Int): String = "RadioDroidDesktop-Recording-$uid"

    /**
     * Registers (or replaces) the OS task of one schedule. The task fires at
     * the minute of (occurrence - padding), the headless process does the
     * exact waiting. Returns null on success or an honest error message.
     */
    fun register(schedule: ScheduledRecording, zone: ZoneId): String? {
        val exe = packagedExecutable() ?: return "The packaged RadioDroid executable was not found"
        if (!isWindows()) return "OS scheduling is not wired on this platform yet"
        val fire = fireAt(schedule)
        val action = "\"${exe.absolutePath}\" --headless-record ${schedule.uid}"
        val days = dayArgument(schedule)
        val time = fire.format(DateTimeFormatter.ofPattern("HH:mm"))
        // schtasks reads the date in the format of the system's locale; both
        // common shapes are tried.
        val dateFormats = listOf("yyyy/MM/dd", "MM/dd/yyyy")
        var lastError: String? = "The OS task could not be created"
        for (dateFormat in dateFormats) {
            val date = fire.format(DateTimeFormatter.ofPattern(dateFormat))
            val arguments = ArrayList<String>()
            arguments.add("/Create")
            arguments.add("/F")
            arguments.add("/TN")
            arguments.add(taskName(schedule.uid))
            arguments.add("/TR")
            arguments.add(action)
            when (schedule.getKind()) {
                ScheduleKind.DAILY -> {
                    arguments.add("/SC"); arguments.add("DAILY")
                    arguments.add("/ST"); arguments.add(time)
                }
                ScheduleKind.WEEKLY -> {
                    arguments.add("/SC"); arguments.add("WEEKLY")
                    arguments.add("/ST"); arguments.add(time)
                    arguments.add("/D"); arguments.add(days)
                }
                ScheduleKind.ONE_TIME -> {
                    arguments.add("/SC"); arguments.add("ONCE")
                    arguments.add("/SD"); arguments.add(date)
                    arguments.add("/ST"); arguments.add(time)
                }
            }
            val result = runSchtasks(arguments)
            if (result == null) return null
            lastError = result
        }
        return lastError
    }

    /** Removes the OS task of one schedule. Returns null on success. */
    fun unregister(uid: Int): String? {
        if (!isWindows()) return "OS scheduling is not wired on this platform yet"
        return runSchtasks(listOf("/Delete", "/F", "/TN", taskName(uid)))
    }

    /** True when the OS task of the schedule exists. */
    fun registered(uid: Int): Boolean {
        if (!isWindows()) return false
        return try {
            val process = ProcessBuilder("schtasks", "/Query", "/TN", taskName(uid))
                .redirectErrorStream(true)
                .start()
            process.waitFor(10, TimeUnit.SECONDS)
            process.exitValue() == 0
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * The local time the OS task fires at: the occurrence's minute, moved
     * earlier by the padding (the headless process waits the rest).
     */
    private fun fireAt(schedule: ScheduledRecording): LocalDateTime {
        val now = System.currentTimeMillis()
        val next = ScheduleOccurrence.nextFireAt(
            schedule.getKind(), schedule.startMinuteOfDay, schedule.daysOfWeek,
            schedule.oneTimeAt, now, java.util.TimeZone.getDefault()
        )
        val occurrence = if (next == ScheduleOccurrence.NONE) now else next
        val fireMillis = occurrence - schedule.paddingBeforeSeconds * 1000L
        return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(fireMillis), ZoneId.systemDefault())
    }

    private fun dayArgument(schedule: ScheduledRecording): String {
        val names = mutableListOf<String>()
        for ((bit, name) in listOf(
            ScheduleOccurrence.MONDAY to "MON", ScheduleOccurrence.TUESDAY to "TUE",
            ScheduleOccurrence.WEDNESDAY to "WED", ScheduleOccurrence.THURSDAY to "THU",
            ScheduleOccurrence.FRIDAY to "FRI", ScheduleOccurrence.SATURDAY to "SAT",
            ScheduleOccurrence.SUNDAY to "SUN"
        )) {
            if (schedule.daysOfWeek and bit != 0) names.add(name)
        }
        return if (names.isEmpty()) "*" else names.joinToString(",")
    }

    private fun runSchtasks(arguments: List<String>): String? {
        return try {
            val command = ArrayList<String>()
            command.add("schtasks")
            command.addAll(arguments)
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.readBytes().toString(Charsets.UTF_8).trim()
            process.waitFor(15, TimeUnit.SECONDS)
            if (process.exitValue() == 0) null
            else output.ifBlank { "The OS task could not be registered (exit ${process.exitValue()})" }
        } catch (failure: Throwable) {
            failure.message ?: failure.javaClass.simpleName
        }
    }

    companion object {
        /** Human description of the OS scheduling state for the settings. */
        fun describe(scheduler: OsRecordingScheduler, registeredCount: Int): String {
            return when {
                scheduler.canRegister() ->
                    "Scheduled recordings fire through Windows Task Scheduler ($registeredCount registered), " +
                        "so they happen even when the desktop app is closed."
                System.getProperty("os.name", "").lowercase().contains("win") ->
                    "OS scheduling needs the packaged RadioDroid executable; a development run " +
                        "keeps the in-app timers only."
                else ->
                    "OS scheduling through Windows Task Scheduler is implemented and verified on " +
                        "Windows; the macOS launchd and Linux systemd timers follow the same " +
                        "contract but are not wired on this build."
            }
        }
    }
}
