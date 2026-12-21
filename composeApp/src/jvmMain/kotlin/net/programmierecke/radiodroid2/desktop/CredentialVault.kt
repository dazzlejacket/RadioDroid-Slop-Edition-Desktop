package net.programmierecke.radiodroid2.desktop

import com.sun.jna.platform.win32.Crypt32Util
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission

/** User secrets; only session keys / tokens, never passwords. */
data class StoredCredentials(
    val lastFmSessionKey: String = "",
    val lastFmUsername: String = "",
    val listenBrainzToken: String = "",
    val listenBrainzUsername: String = ""
)

/**
 * Small local credential vault for Last.fm session keys and ListenBrainz
 * tokens.
 *
 * On Windows the payload is encrypted with the Data Protection API (DPAPI,
 * current user scope). On other platforms it is written to an owner-only file
 * (POSIX permissions 600) until a native keyring (macOS Keychain, libsecret)
 * is wired in; [description] says honestly which mechanism is in use.
 */
class CredentialVault(private val dataDir: File) {
    private val file = File(dataDir, "credentials.dat")
    private val windows = System.getProperty("os.name", "").lowercase().contains("win")

    val description: String
        get() = if (windows) "Windows DPAPI (current user)" else "owner-only local file (not encrypted)"

    fun load(): StoredCredentials {
        if (!file.isFile) return StoredCredentials()
        return try {
            val stored = file.readBytes()
            if (stored.isEmpty()) return StoredCredentials()
            val plain = decode(stored)
            val json = JSONObject(String(plain, StandardCharsets.UTF_8))
            StoredCredentials(
                lastFmSessionKey = json.optString("lastFmSessionKey", ""),
                lastFmUsername = json.optString("lastFmUsername", ""),
                listenBrainzToken = json.optString("listenBrainzToken", ""),
                listenBrainzUsername = json.optString("listenBrainzUsername", "")
            )
        } catch (_: Throwable) {
            StoredCredentials()
        }
    }

    fun save(credentials: StoredCredentials) {
        val json = JSONObject()
            .put("lastFmSessionKey", credentials.lastFmSessionKey)
            .put("lastFmUsername", credentials.lastFmUsername)
            .put("listenBrainzToken", credentials.listenBrainzToken)
            .put("listenBrainzUsername", credentials.listenBrainzUsername)
            .toString()
        if (credentials.lastFmSessionKey.isBlank() && credentials.listenBrainzToken.isBlank()) {
            clear()
            return
        }
        try {
            dataDir.mkdirs()
            val encoded = encode(json.toByteArray(StandardCharsets.UTF_8))
            val temp = File(dataDir, "credentials.dat.tmp")
            Files.write(temp.toPath(), encoded)
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Throwable) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            restrictPermissions()
        } catch (_: Throwable) {
            // A failing credential write must not crash the app; the UI reports
            // the connection state from memory and can retry.
        }
    }

    fun clear() {
        try {
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }

    private fun encode(bytes: ByteArray): ByteArray {
        if (!windows) return bytes
        return Crypt32Util.cryptProtectData(bytes)
    }

    private fun decode(bytes: ByteArray): ByteArray {
        if (!windows) {
            // A vault copied from Windows cannot be decrypted here; report empty
            // rather than crashing on a binary DPAPI blob.
            return bytes
        }
        return try {
            Crypt32Util.cryptUnprotectData(bytes)
        } catch (failure: Throwable) {
            // Fall back to a plain payload (for example a vault moved from Linux).
            if (bytes.isNotEmpty() && bytes[0].toInt() == '{'.code) bytes else throw failure
        }
    }

    private fun restrictPermissions() {
        if (windows) return
        try {
            Files.setPosixFilePermissions(file.toPath(), setOf(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE
            ))
        } catch (_: Throwable) {
        }
    }
}
