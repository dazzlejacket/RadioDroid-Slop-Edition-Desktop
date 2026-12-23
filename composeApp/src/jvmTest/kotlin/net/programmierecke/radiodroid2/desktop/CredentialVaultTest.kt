package net.programmierecke.radiodroid2.desktop

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

class CredentialVaultTest {

    @TempDir
    lateinit var tempDir: Path

    private val credentials = StoredCredentials(
        lastFmSessionKey = "secret-lastfm-session-key",
        lastFmUsername = "listener",
        listenBrainzToken = "secret-listenbrainz-token",
        listenBrainzUsername = "lb-listener"
    )

    private class FakeRunner : VaultCommandRunner {
        val calls = mutableListOf<Pair<List<String>, String?>>()
        var keychainBlob: String? = null
        var secretToolBlob: String? = null
        var failWrites = false

        override fun run(command: List<String>, stdin: String?): VaultCommandRunner.Result {
            calls.add(command to stdin)
            return when {
                command[0].endsWith("security") && command[1] == "add-generic-password" -> {
                    if (failWrites) VaultCommandRunner.Result(1, "", "write denied")
                    else {
                        keychainBlob = command[command.indexOf("-w") + 1]
                        VaultCommandRunner.Result(0, "", "")
                    }
                }
                command[0].endsWith("security") && command[1] == "find-generic-password" -> {
                    if (keychainBlob != null) VaultCommandRunner.Result(0, keychainBlob + "\n", "")
                    else VaultCommandRunner.Result(44, "", "security: SecKeychainSearchCopyNext: The specified item could not be found in the keychain.")
                }
                command[0].endsWith("security") && command[1] == "delete-generic-password" -> {
                    keychainBlob = null
                    VaultCommandRunner.Result(0, "", "")
                }
                command[0] == "secret-tool" && command[1] == "store" -> {
                    if (failWrites) VaultCommandRunner.Result(1, "", "keyring locked")
                    else {
                        secretToolBlob = stdin
                        VaultCommandRunner.Result(0, "", "")
                    }
                }
                command[0] == "secret-tool" && command[1] == "lookup" -> {
                    if (secretToolBlob != null) VaultCommandRunner.Result(0, secretToolBlob + "\n", "")
                    else VaultCommandRunner.Result(1, "", "")
                }
                command[0] == "secret-tool" && command[1] == "clear" -> {
                    secretToolBlob = null
                    VaultCommandRunner.Result(0, "", "")
                }
                else -> VaultCommandRunner.Result(1, "", "unsupported")
            }
        }
    }

    @Test
    fun roundTripsCredentialsAndDoesNotStorePlaintextOnWindows() {
        val dir = tempDir.toFile()
        val vault = CredentialVault(dir)
        vault.save(credentials)
        val file = File(dir, "credentials.dat")
        val windows = System.getProperty("os.name", "").lowercase().contains("win")
        if (windows) {
            assertTrue(file.isFile)
            val raw = String(file.readBytes(), Charsets.ISO_8859_1)
            assertFalse(raw.contains("secret-lastfm-session-key"))
            assertFalse(raw.contains("secret-listenbrainz-token"))
            assertTrue(vault.description.contains("DPAPI"))
        } else if (vault.description.contains("Keychain") || vault.description.contains("Secret Service")) {
            assertFalse(file.exists(), "native OS keychain must not write the fallback file")
        } else {
            assertTrue(file.isFile)
        }
        val loaded = vault.load()
        assertEquals(credentials, loaded)

        vault.save(StoredCredentials())
        assertFalse(file.exists(), "clearing all secrets removes the vault file")
        assertEquals(StoredCredentials(), vault.load())
    }

    @Test
    fun macOSUsesOneKeychainItemAndCachesItWithoutRepeatedReads() {
        val dir = tempDir.toFile()
        val runner = FakeRunner()
        val vault = CredentialVault(dir, "mac", securityAvailable = true, secretToolAvailable = false, runner = runner)
        assertTrue(vault.description.contains("Keychain"))
        vault.save(credentials)
        assertEquals(1, runner.calls.count { it.first[1] == "add-generic-password" })
        assertFalse(File(dir, "credentials.dat").exists(), "keychain store must not write the fallback file")

        // A fresh process loads from the single keychain item, and repeated
        // loads in the same process are served from memory (no new prompt).
        val restarted = CredentialVault(dir, "mac", securityAvailable = true, secretToolAvailable = false, runner = runner)
        assertEquals(credentials, restarted.load())
        assertEquals(credentials, restarted.load())
        assertEquals(1, runner.calls.count { it.first[1] == "find-generic-password" })
        assertTrue(restarted.description.contains("Keychain"))

        restarted.clear()
        assertEquals(1, runner.calls.count { it.first[1] == "delete-generic-password" })
        assertEquals(StoredCredentials(), restarted.load())
        assertFalse(File(dir, "credentials.dat").exists())
    }

    @Test
    fun macAndLinuxFallBackToOwnerOnlyFileWhenNativeStoreRejects() {
        val macDir = tempDir.toFile().resolve("mac")
        val macRunner = FakeRunner().apply { failWrites = true }
        val macVault = CredentialVault(macDir, "mac", securityAvailable = true, secretToolAvailable = false, runner = macRunner)
        macVault.save(credentials)
        assertTrue(File(macDir, "credentials.dat").isFile)
        assertTrue(macVault.description.contains("owner-only", ignoreCase = true))
        assertTrue(String(Files.readAllBytes(File(macDir, "credentials.dat").toPath()), Charsets.UTF_8)
            .contains("secret-lastfm-session-key"))

        val linuxDir = tempDir.toFile().resolve("linux")
        val linuxRunner = FakeRunner()
        val linuxVault = CredentialVault(linuxDir, "linux", securityAvailable = false, secretToolAvailable = true, runner = linuxRunner)
        linuxVault.save(credentials)
        assertFalse(File(linuxDir, "credentials.dat").exists())
        assertTrue(linuxVault.description.contains("Secret Service"))
        val linuxRestarted = CredentialVault(linuxDir, "linux", securityAvailable = false, secretToolAvailable = true, runner = linuxRunner)
        assertEquals(credentials, linuxRestarted.load())
        linuxRestarted.clear()
        assertEquals(StoredCredentials(), linuxRestarted.load())
    }
}
