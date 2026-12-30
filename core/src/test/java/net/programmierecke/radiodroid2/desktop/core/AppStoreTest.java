package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripsSettingsFavoritesHistoryScrobblesAndCustomConfigs() {
        AppStore store = new AppStore(tempDir.toFile());

        DesktopSettings settings = new DesktopSettings();
        settings.darkTheme = false;
        settings.lastFmEnabled = true;
        settings.minimumListeningSeconds = 45;
        settings.volume = 63;
        settings.closeAction = "minimize";
        store.saveSettings(settings);
        DesktopSettings loaded = store.loadSettings();
        assertFalse(loaded.darkTheme);
        assertTrue(loaded.lastFmEnabled);
        assertEquals(45, loaded.minimumListeningSeconds);
        assertEquals(63, loaded.volume);
        assertEquals("minimize", loaded.closeAction);

        DesktopStation station = DesktopStation.fromJson(new JSONObject()
                .put("stationuuid", "uuid-1")
                .put("name", "Test Radio")
                .put("url_resolved", "https://example.invalid/stream")
                .put("tags", "Jazz,Soul")
                .put("countrycode", "de")
                .put("bitrate", 128));
        assertEquals("uuid-1", station.key());
        assertEquals("https://example.invalid/stream", station.getPlaybackUrl());
        assertEquals("DE", station.getCountryCode());
        store.saveFavorites(Arrays.asList(station));
        List<DesktopStation> favorites = store.loadFavorites();
        assertEquals(1, favorites.size());
        assertEquals("Test Radio", favorites.get(0).getName());
        assertEquals(128, favorites.get(0).getBitrate());

        Map<String, StationMetadataConfig> configs = new LinkedHashMap<>();
        configs.put("uuid-1", new StationMetadataConfig(
                StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                "https://example.invalid/nowplaying.json", "data.artist", "data.title",
                "data.album", "data.artwork", "data.timestamp", 30, 120, false));
        store.saveCustomConfigs(configs);
        Map<String, StationMetadataConfig> loadedConfigs = store.loadCustomConfigs();
        assertEquals(1, loadedConfigs.size());
        StationMetadataConfig config = loadedConfigs.get("uuid-1");
        assertEquals(StationMetadataConfig.Mode.CUSTOM, config.mode);
        assertEquals(StationMetadataConfig.Format.JSON, config.format);
        assertEquals(30, config.refreshSeconds);
        assertEquals(120, config.maxAgeSeconds);
        assertFalse(config.scrobbleEnabled);

        store.saveHistory(Arrays.asList(
                new HistoryEntry("uuid-1", "Test Radio", "Artist", "Title", "Album",
                        "STREAM", "artist_track_separator", 123456L)));
        assertEquals("Title", store.loadHistory().get(0).title);

        store.saveScrobbles(Arrays.asList(
                new ScrobbleRecord(999L, "Last.fm", "Scrobble", "Artist", "Title",
                        "accepted", "Scrobble accepted")));
        assertEquals("accepted", store.loadScrobbles().get(0).status);
    }

    @Test
    void settingsFromJsonClampInvalidValues() {
        DesktopSettings s = DesktopSettings.fromJson(new JSONObject()
                .put("volume", 500)
                .put("minimumListeningSeconds", 0)
                .put("closeAction", "explode"));
        assertEquals(100, s.volume);
        assertEquals(1, s.minimumListeningSeconds);
        assertEquals("ask", s.closeAction, "an unknown close action falls back to asking");
        assertEquals("quit", DesktopSettings.fromJson(new JSONObject().put("closeAction", "quit")).closeAction);
    }

    @Test
    void loadSettingsSurvivesAByteOrderMark() throws Exception {
        AppStore store = new AppStore(tempDir.toFile());
        DesktopSettings settings = new DesktopSettings();
        settings.volume = 55;
        store.saveSettings(settings);
        // Simulate the byte order mark that Windows tools (Notepad,
        // PowerShell 5) write in front of a UTF-8 file.
        java.nio.file.Files.write(new File(tempDir.toFile(), "settings.json").toPath(),
                new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                java.nio.file.StandardOpenOption.APPEND);
        DesktopSettings loaded = store.loadSettings();
        assertEquals(55, loaded.volume);
    }

    @Test
    void customConfigsSavedBeforeTheScrobbleChoiceStillAllowScrobbling() throws Exception {
        JSONObject legacy = new JSONObject()
                .put("mode", "CUSTOM")
                .put("format", "JSON")
                .put("url", "https://example.invalid/legacy.json")
                .put("artist", "artist")
                .put("title", "title")
                .put("album", "")
                .put("artwork", "")
                .put("timestamp", "")
                .put("refreshSeconds", 60)
                .put("maxAgeSeconds", 90);
        Files.write(tempDir.resolve("custom_metadata.json"),
                new JSONObject().put("uuid-legacy", legacy).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));

        StationMetadataConfig loaded = new AppStore(tempDir.toFile()).loadCustomConfigs().get("uuid-legacy");
        assertTrue(loaded.scrobbleEnabled);
        assertTrue(StationMetadataConfig.scrobblingAllowed(loaded));
    }

}
