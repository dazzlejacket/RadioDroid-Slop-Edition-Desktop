package net.programmierecke.radiodroid2.desktop

import net.programmierecke.radiodroid2.desktop.core.DesktopBuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.time.Instant

/**
 * Always-on, immediately-flushed startup and crash logger.
 *
 * Writes to:
 * - macOS: ~/Library/Logs/RadioDroidDesktop/radiodroid.log (visible in Console.app)
 * - Windows: %APPDATA%\RadioDroidDesktop\logs\radiodroid.log
 * - Linux: $XDG_CONFIG_HOME/radiodroid-desktop/logs/radiodroid.log
 *
 * Safe to call from line 1 of main() before AWT, Compose, or VLC initializes.
 */
object StartupLog {
    private val lock = Any()
    private const val MAX_BYTES = 2L * 1024L * 1024L

    fun logDirectory(): File {
        val override = System.getProperty("radiodroid.dataDir", "").trim()
        if (override.isNotEmpty()) {
            return File(override, "logs")
        }
        val os = System.getProperty("os.name", "").lowercase()
        val home = System.getProperty("user.home", ".")
        return if (os.contains("mac")) {
            File(home, "Library/Logs/RadioDroidDesktop")
        } else {
            File(DesktopBuildConfig.dataDirectory(), "logs")
        }
    }

    fun logFile(): File = File(logDirectory(), "radiodroid.log")

    fun installUncaughtHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            error("UNCAUGHT on thread '${thread.name}'", throwable)
            writeCrashReport(thread.name, throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun info(message: String) = write("INFO", message, null)

    fun error(message: String, throwable: Throwable? = null) = write("ERROR", message, throwable)

    fun writeCrashReport(context: String, throwable: Throwable) {
        synchronized(lock) {
            try {
                val dir = logDirectory()
                dir.mkdirs()
                val stamp = Instant.now().toString().replace(':', '-')
                val crashFile = File(dir, "crash-$stamp.log")
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val content = buildString {
                    appendLine("RadioDroid Desktop Crash Report")
                    appendLine("Timestamp: ${Instant.now()}")
                    appendLine("Context: $context")
                    appendLine("OS: ${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})")
                    appendLine("Java: ${System.getProperty("java.version")} (${System.getProperty("java.vendor")})")
                    appendLine("Log file: ${logFile().absolutePath}")
                    appendLine()
                    append(sw.toString())
                }
                crashFile.writeText(content, StandardCharsets.UTF_8)
                pruneOldCrashReports(dir, 10)
            } catch (_: Throwable) {
            }
        }
    }

    private fun pruneOldCrashReports(dir: File, keepCount: Int) {
        val crashes = dir.listFiles { f ->
            f.isFile && f.name.startsWith("crash-") && f.name.endsWith(".log")
        } ?: return
        if (crashes.size <= keepCount) return
        crashes.sortByDescending { it.lastModified() }
        for (i in keepCount until crashes.size) {
            crashes[i].delete()
        }
    }

    private fun write(level: String, message: String, throwable: Throwable?) {
        synchronized(lock) {
            try {
                val dir = logDirectory()
                dir.mkdirs()
                val file = logFile()
                if (file.isFile && file.length() > MAX_BYTES) {
                    val rotated = File(dir, "radiodroid.log.1")
                    if (rotated.exists()) rotated.delete()
                    file.renameTo(rotated)
                }
                val entry = buildString {
                    append('[')
                    append(Instant.now().toString())
                    append("] [")
                    append(level)
                    append("] ")
                    appendLine(message)
                    if (throwable != null) {
                        val sw = StringWriter()
                        throwable.printStackTrace(PrintWriter(sw))
                        append(sw.toString())
                    }
                }
                FileOutputStream(file, true).use { fos ->
                    OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                        writer.write(entry)
                        writer.flush()
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }
}
