package net.programmierecke.radiodroid2.desktop

import com.sun.jna.platform.win32.Crypt32Util
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** User secrets; only session keys / tokens, never passwords. */
data class StoredCredentials(
    val lastFmSessionKey: String = "",
    val lastFmUsername: String = "",
    val listenBrainzToken: String = "",
    val listenBrainzUsername: String = ""
)

internal interface VaultCommandRunner {
    data class Result(val exitCode: Int, val stdout: String, val stderr: String)

    fun run(command: List<String>, stdin: String? = null): Result
}

private object RealVaultCommandRunner : VaultCommandRunner {
    override fun run(command: List<String>, stdin: String?): VaultCommandRunner.Result {
        return try {
            val process = ProcessBuilder(command).redirectErrorStream(false).start()
            if (stdin != null) {
                process.outputStream.use { it.write(stdin.toByteArray(StandardCharsets.UTF_8)) }
            } else {
                process.outputStream.close()
            }
            var out = ""
            var err = ""
            val outReader = thread(isDaemon = true, name = "vault-stdout") {
                out = process.inputStream.readBytes().toString(StandardCharsets.UTF_8)
            }
            val errReader = thread(isDaemon = true, name = "vault-stderr") {
                err = process.errorStream.readBytes().toString(StandardCharsets.UTF_8)
            }
            if (!process.waitFor(25, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return VaultCommandRunner.Result(-1, "", "vault command timed out")
            }
            outReader.join(2_000)
            errReader.join(2_000)
            VaultCommandRunner.Result(process.exitValue(), out, err)
        } catch (failure: Throwable) {
            VaultCommandRunner.Result(-1, "", failure.javaClass.simpleName)
        }
    }
}

private interface CredentialStore {
    val description: String
    fun readBlob(): String?
    fun writeBlob(blob: String): Boolean
    fun clear()
}

/** Owner-only file (POSIX 600 on Unix). Never used when an encrypted/native store works. */
private class OwnerOnlyFileStore(private val file: File) : CredentialStore {
    override val description: String = "owner-only local file (not encrypted)"

    override fun readBlob(): String? {
        if (!file.isFile) return null
        return try {
            val text = String(file.readBytes(), StandardCharsets.UTF_8)
            if (text.isBlank()) null else text
        } catch (_: Throwable) {
            null
        }
    }

    override fun writeBlob(blob: String): Boolean {
        return try {
            val dir = file.parentFile
            dir?.mkdirs()
            val temp = File(dir, file.name + ".tmp")
            Files.write(temp.toPath(), blob.toByteArray(StandardCharsets.UTF_8))
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Throwable) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            restrictPermissions()
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun clear() {
        try {
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }

    private fun restrictPermissions() {
        if (System.getProperty("os.name", "").lowercase().contains("win")) return
        try {
            Files.setPosixFilePermissions(file.toPath(), setOf(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE
            ))
        } catch (_: Throwable) {
        }
    }
}

/** Windows DPAPI current-user encrypted file (the existing Windows vault format). */
private class DpapiFileStore(private val file: File) : CredentialStore {
    override val description: String = "Windows DPAPI (current user)"

    override fun readBlob(): String? {
        if (!file.isFile) return null
        return try {
            val stored = file.readBytes()
            if (stored.isEmpty()) return null
            val plain = try {
                Crypt32Util.cryptUnprotectData(stored)
            } catch (failure: Throwable) {
                // Keep the ability to read a plain payload from another platform.
                if (stored.isNotEmpty() && stored[0].toInt() == '{'.code) stored else throw failure
            }
            String(plain, StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    override fun writeBlob(blob: String): Boolean {
        return try {
            val dir = file.parentFile
            dir?.mkdirs()
            val encoded = Crypt32Util.cryptProtectData(blob.toByteArray(StandardCharsets.UTF_8))
            val temp = File(dir, file.name + ".tmp")
            Files.write(temp.toPath(), encoded)
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Throwable) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun clear() {
        try {
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }
}

/**
 * macOS Keychain store (single generic-password item, so a session only ever
 * asks for one keychain item). Falls back to the owner-only file only when
 * the security tool refuses or is absent.
 */
private class MacKeychainStore(
    private val runner: VaultCommandRunner,
    private val securityAvailable: Boolean,
    private val fallback: OwnerOnlyFileStore
) : CredentialStore {
    @Volatile
    private var usingFallback = !securityAvailable

    override val description: String
        get() = if (usingFallback) "owner-only local file (macOS Keychain unavailable)"
        else "macOS Keychain (login keychain, generic password)"

    override fun readBlob(): String? {
        if (securityAvailable) {
            try {
                val result = runner.run(listOf(
                    "/usr/bin/security", "find-generic-password",
                    "-a", ACCOUNT, "-s", SERVICE, "-w"
                ))
                if (result.exitCode == 0) {
                    val blob = result.stdout.trimEnd('\n', '\r')
                    if (blob.startsWith("{")) return blob
                }
                if (result.exitCode != 0 && result.stderr.contains("could not be found", ignoreCase = true)) {
                    // No keychain item: try a legacy fallback file from an earlier run.
                    return fallback.readBlob()?.also { legacy ->
                        if (writeKeychain(legacy)) {
                            usingFallback = false
                            fallback.clear()
                        }
                    }
                }
                if (result.exitCode != 0) usingFallback = true
            } catch (_: Throwable) {
                usingFallback = true
            }
        }
        return fallback.readBlob()
    }

    override fun writeBlob(blob: String): Boolean {
        if (securityAvailable && writeKeychain(blob)) {
            usingFallback = false
            fallback.clear()
            return true
        }
        usingFallback = true
        return fallback.writeBlob(blob)
    }

    private fun writeKeychain(blob: String): Boolean {
        return try {
            runner.run(listOf(
                "/usr/bin/security", "add-generic-password", "-U",
                "-a", ACCOUNT, "-s", SERVICE, "-w", blob
            )).exitCode == 0
        } catch (_: Throwable) {
            false
        }
    }

    override fun clear() {
        if (securityAvailable) {
            try {
                runner.run(listOf(
                    "/usr/bin/security", "delete-generic-password",
                    "-a", ACCOUNT, "-s", SERVICE
                ))
            } catch (_: Throwable) {
            }
        }
        fallback.clear()
    }

    companion object {
        private const val SERVICE = "net.programmierecke.radiodroid2.desktop.vault"
        private const val ACCOUNT = "credentials"
    }
}

/**
 * Linux Secret Service store using secret-tool (libsecret). Falls back to the
 * owner-only file when secret-tool is absent or the keyring is locked.
 */
private class SecretToolStore(
    private val runner: VaultCommandRunner,
    private val secretToolAvailable: Boolean,
    private val fallback: OwnerOnlyFileStore
) : CredentialStore {
    @Volatile
    private var usingFallback = !secretToolAvailable

    override val description: String
        get() = if (usingFallback) "owner-only local file (Secret Service unavailable)"
        else "Linux Secret Service (libsecret / secret-tool)"

    override fun readBlob(): String? {
        if (secretToolAvailable) {
            try {
                val result = runner.run(listOf(
                    "secret-tool", "lookup", "service", "radiodroid-desktop",
                    "account", "credentials"
                ))
                if (result.exitCode == 0 && result.stdout.isNotEmpty()) {
                    val blob = result.stdout.trimEnd('\n', '\r')
                    if (blob.startsWith("{")) return blob
                }
                if (result.exitCode != 0) usingFallback = true
            } catch (_: Throwable) {
                usingFallback = true
            }
        }
        return fallback.readBlob()
    }

    override fun writeBlob(blob: String): Boolean {
        if (secretToolAvailable) {
            try {
                val result = runner.run(listOf(
                    "secret-tool", "store", "--label=RadioDroid Desktop",
                    "service", "radiodroid-desktop", "account", "credentials"
                ), stdin = blob)
                if (result.exitCode == 0) {
                    usingFallback = false
                    fallback.clear()
                    return true
                }
            } catch (_: Throwable) {
            }
        }
        usingFallback = true
        return fallback.writeBlob(blob)
    }

    override fun clear() {
        if (secretToolAvailable) {
            try {
                runner.run(listOf(
                    "secret-tool", "clear", "service", "radiodroid-desktop",
                    "account", "credentials"
                ))
            } catch (_: Throwable) {
            }
        }
        fallback.clear()
    }
}

/**
 * Local credential vault for Last.fm session keys and ListenBrainz tokens.
 *
 * Windows uses DPAPI (current-user). macOS uses one Keychain generic-password
 * item through /usr/bin/security. Linux uses the Secret Service through
 * secret-tool. A single JSON blob holds all secrets, and the vault caches it
 * in memory, so playback / UI refreshes never trigger repeated keychain
 * prompts. If the native store is unavailable, an owner-only POSIX 600 file
 * is used and [description] says so honestly. User passwords are never stored.
 */
class CredentialVault internal constructor(
    dataDir: File,
    platform: String,
    securityAvailable: Boolean,
    secretToolAvailable: Boolean,
    runner: VaultCommandRunner
) {
    private val store: CredentialStore
    @Volatile
    private var cached: StoredCredentials? = null

    constructor(dataDir: File) : this(
        dataDir,
        detectPlatform(),
        File("/usr/bin/security").canExecute(),
        commandExists("secret-tool"),
        RealVaultCommandRunner
    )

    init {
        val file = File(dataDir, "credentials.dat")
        val fallback = OwnerOnlyFileStore(file)
        store = when (platform) {
            "windows" -> DpapiFileStore(file)
            "mac" -> MacKeychainStore(runner, securityAvailable, fallback)
            "linux" -> SecretToolStore(runner, secretToolAvailable, fallback)
            else -> fallback
        }
    }

    val description: String
        get() = store.description

    @Synchronized
    fun load(): StoredCredentials {
        cached?.let { return it }
        val loaded = try {
            val blob = store.readBlob()
            if (blob.isNullOrBlank()) {
                StoredCredentials()
            } else {
                val json = JSONObject(blob)
                StoredCredentials(
                    lastFmSessionKey = json.optString("lastFmSessionKey", ""),
                    lastFmUsername = json.optString("lastFmUsername", ""),
                    listenBrainzToken = json.optString("listenBrainzToken", ""),
                    listenBrainzUsername = json.optString("listenBrainzUsername", "")
                )
            }
        } catch (_: Throwable) {
            StoredCredentials()
        }
        cached = loaded
        return loaded
    }

    @Synchronized
    fun save(credentials: StoredCredentials) {
        cached = credentials
        if (credentials.lastFmSessionKey.isBlank() && credentials.listenBrainzToken.isBlank()) {
            store.clear()
            return
        }
        val json = JSONObject()
            .put("lastFmSessionKey", credentials.lastFmSessionKey)
            .put("lastFmUsername", credentials.lastFmUsername)
            .put("listenBrainzToken", credentials.listenBrainzToken)
            .put("listenBrainzUsername", credentials.listenBrainzUsername)
            .toString()
        store.writeBlob(json)
    }

    @Synchronized
    fun clear() {
        cached = StoredCredentials()
        store.clear()
    }

    private companion object {
        fun detectPlatform(): String {
            val os = System.getProperty("os.name", "").lowercase()
            return when {
                os.contains("win") -> "windows"
                os.contains("mac") || os.contains("darwin") -> "mac"
                os.contains("nux") || os.contains("nix") || os.contains("aix") -> "linux"
                else -> "other"
            }
        }

        fun commandExists(command: String): Boolean {
            val path = System.getenv("PATH") ?: return false
            for (dir in path.split(File.pathSeparatorChar)) {
                if (File(dir, command).canExecute()) return true
            }
            return false
        }
    }
}
