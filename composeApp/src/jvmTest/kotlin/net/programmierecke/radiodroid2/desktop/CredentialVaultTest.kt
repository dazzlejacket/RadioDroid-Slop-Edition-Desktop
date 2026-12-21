package net.programmierecke.radiodroid2.desktop

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class CredentialVaultTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun roundTripsCredentialsAndDoesNotStorePlaintextOnWindows() {
        val dir = tempDir.toFile()
        val vault = CredentialVault(dir)
        val credentials = StoredCredentials(
            lastFmSessionKey = "secret-lastfm-session-key",
            lastFmUsername = "listener",
            listenBrainzToken = "secret-listenbrainz-token",
            listenBrainzUsername = "lb-listener"
        )
        vault.save(credentials)
        val file = File(dir, "credentials.dat")
        assertTrue(file.isFile)
        val windows = System.getProperty("os.name", "").lowercase().contains("win")
        if (windows) {
            val raw = String(file.readBytes(), Charsets.ISO_8859_1)
            assertFalse(raw.contains("secret-lastfm-session-key"))
            assertFalse(raw.contains("secret-listenbrainz-token"))
            assertTrue(vault.description.contains("DPAPI"))
        }
        val loaded = vault.load()
        assertEquals(credentials, loaded)

        vault.save(StoredCredentials())
        assertFalse(file.exists(), "clearing all secrets removes the vault file")
        assertEquals(StoredCredentials(), vault.load())
    }
}
