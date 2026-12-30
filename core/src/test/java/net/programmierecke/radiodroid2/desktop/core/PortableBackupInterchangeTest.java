package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import net.programmierecke.radiodroid2.recording.schedule.ScheduleKind;
import net.programmierecke.radiodroid2.recording.schedule.ScheduleOccurrence;
import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class PortableBackupInterchangeTest {

    private static DesktopStation station(String uuid, String name, String stream) {
        try {
            JSONObject object = new JSONObject()
                    .put("stationuuid", uuid)
                    .put("name", name)
                    .put("url_resolved", stream)
                    .put("homepage", "https://example.invalid/site")
                    .put("favicon", "https://example.invalid/icon.png")
                    .put("tags", "Jazz,Soul")
                    .put("country", "Germany")
                    .put("countrycode", "de")
                    .put("state", "Berlin")
                    .put("language", "german")
                    .put("codec", "MP3")
                    .put("bitrate", 128)
                    .put("votes", 12)
                    .put("clickcount", 34)
                    .put("lastcheckok", 1)
                    .put("hls", 0);
            return DesktopStation.fromJson(object);
        } catch (Exception impossible) {
            throw new AssertionError(impossible);
        }
    }

    @Test
    void exportsAndroidPortableBackupAndRoundTrips() throws Exception {
        DesktopStation withUuid = station("uuid-1", "Jazz Radio", "https://example.invalid/jazz.mp3");
        DesktopStation withoutUuid = station("", "Manual Stream", "https://example.invalid/manual.aac");
        DesktopSettings settings = new DesktopSettings();
        settings.darkTheme = false;
        settings.lastFmEnabled = true;
        settings.listenBrainzEnabled = true;
        settings.useLastFmArtwork = false;
        settings.scrobbleRadioEnabled = false;
        settings.minimumListeningSeconds = 45;
        settings.volume = 37;
        settings.muted = true;

        Map<String, StationMetadataConfig> configs = new LinkedHashMap<>();
        configs.put("uuid-1", new StationMetadataConfig(
                StationMetadataConfig.Mode.CUSTOM, StationMetadataConfig.Format.JSON,
                "https://example.invalid/now.json", "data.artist", "data.title",
                "data.album", "data.artwork", "data.time", 30, 120, false));
        configs.put("uuid-srm", new StationMetadataConfig(
                StationMetadataConfig.Mode.SRM_ONLY, StationMetadataConfig.Format.JSON,
                "", "artist", "title"));

        HistoryEntry history = new HistoryEntry("uuid-1", "Jazz Radio", "Miles Davis",
                "So What", "Kind of Blue", "STREAM", "artist_track_separator", 1700000000000L);
        byte[] zip = PortableBackupInterchange.exportBackupZip(
                new PortableBackupInterchange.ExportContent(
                        Arrays.asList(withUuid, withoutUuid), Collections.singletonList(history),
                        configs, settings));

        // Validate the file is an Android-compatible portable backup zip.
        String jsonText = readOnlyBackupEntry(zip);
        JSONObject root = new JSONObject(jsonText);
        assertEquals(PortableBackupInterchange.FORMAT, root.getString("format"));
        assertEquals(1, root.getInt("version"));
        assertEquals(2, root.getJSONArray("favourites").length());
        JSONObject firstFavourite = root.getJSONArray("favourites").getJSONObject(0);
        assertEquals("uuid-1", firstFavourite.getString("stationuuid"));
        assertEquals("https://example.invalid/jazz.mp3", firstFavourite.getString("url"));
        assertEquals("1", firstFavourite.getString("lastcheckok"));
        assertFalse(firstFavourite.has("favicon") && firstFavourite.isNull("favicon"));
        JSONArray stations = root.getJSONArray("stations");
        assertEquals(2, stations.length());
        assertTrue(stations.getJSONObject(0).getBoolean("favourite"));
        assertEquals("https://example.invalid/jazz.mp3", stations.getJSONObject(0).getString("streamUrl"));
        assertTrue(stations.getJSONObject(1).getBoolean("imported"));
        assertEquals(1, root.getJSONArray("songHistory").length());

        JSONObject exportedSettings = root.getJSONObject("settings");
        assertEquals("light", exportedSettings.getJSONObject("theme_name").getString("value"));
        assertEquals("boolean", exportedSettings.getJSONObject("lastfm_enabled").getString("type"));
        assertEquals("int", exportedSettings.getJSONObject("lastfm_minimum_listening_seconds").getString("type"));
        assertEquals(45, exportedSettings.getJSONObject("lastfm_minimum_listening_seconds").getInt("value"));
        assertEquals("disabled", exportedSettings.getJSONObject("metadata_discovery_mode").getString("value"));
        assertTrue(exportedSettings.has("station_metadata_config_uuid-1"));
        assertEquals("string",
                exportedSettings.getJSONObject("station_metadata_config_uuid-1").getString("type"));
        String encodedConfig = exportedSettings.getJSONObject("station_metadata_config_uuid-1")
                .getString("value");
        JSONArray configFields = new JSONArray(encodedConfig);
        assertEquals("CUSTOM", configFields.getString(0));
        assertEquals("https://example.invalid/now.json", configFields.getString(2));
        assertFalse(configFields.getBoolean(10));
        // No credentials or username keys may leave the desktop vault/settings.
        String lower = jsonText.toLowerCase();
        assertFalse(lower.contains("lastfm_username"));
        assertFalse(lower.contains("listenbrainz_username"));
        assertFalse(lower.contains("session_key"));
        assertFalse(lower.contains("session_key"));
        assertFalse(lower.contains("encryptedcredentials"));

        PortableBackupInterchange.ImportResult parsed = PortableBackupInterchange.parse(zip);
        assertEquals("portable", parsed.source);
        assertEquals(2, parsed.favorites.size());
        assertEquals("uuid-1", parsed.favorites.get(0).getId());
        assertEquals("Manual Stream", parsed.favorites.get(1).getName());
        assertEquals(1, parsed.history.size());
        assertEquals("So What", parsed.history.get(0).title);
        assertEquals("Miles Davis", parsed.history.get(0).artist);
        assertEquals(1700000000000L, parsed.history.get(0).startedAtMillis);
        assertEquals(Boolean.FALSE, parsed.settings.darkTheme);
        assertEquals(Boolean.TRUE, parsed.settings.lastFmEnabled);
        assertEquals(Boolean.FALSE, parsed.settings.useLastFmArtwork);
        assertEquals(Boolean.FALSE, parsed.settings.scrobbleRadioEnabled);
        assertEquals(Integer.valueOf(45), parsed.settings.minimumListeningSeconds);
        assertEquals(Integer.valueOf(37), parsed.settings.volume);
        assertEquals(Boolean.TRUE, parsed.settings.muted);
        assertFalse(parsed.credentialsSkipped);

        StationMetadataConfig custom = parsed.customConfigs.get("uuid-1");
        assertNotNull(custom);
        assertEquals(StationMetadataConfig.Mode.CUSTOM, custom.mode);
        assertEquals(StationMetadataConfig.Format.JSON, custom.format);
        assertEquals("https://example.invalid/now.json", custom.url);
        assertEquals(30, custom.refreshSeconds);
        assertEquals(120, custom.maxAgeSeconds);
        assertFalse(custom.scrobbleEnabled);
        assertFalse(StationMetadataConfig.scrobblingAllowed(custom));
        StationMetadataConfig srm = parsed.customConfigs.get("uuid-srm");
        assertNotNull(srm);
        assertEquals(StationMetadataConfig.Mode.SRM_ONLY, srm.mode);
        assertFalse(StationMetadataConfig.desktopAvailable(srm.mode));
        assertTrue(srm.scrobbleEnabled);
    }

    @Test
    void exportsAndImportsFoldersImportedStationsSchedulesAndAlarms() throws Exception {
        DesktopStation favourite = station("fav-1", "Favorite FM", "https://example.invalid/fav.mp3");
        DesktopStation imported = station("imp-1", "Imported FM", "https://example.invalid/imp.aac");
        FavoriteFolder folder = new FavoriteFolder("folder-1", "Jazz", null, 0, 1L);
        Map<String, String> assignments = new LinkedHashMap<>();
        assignments.put("fav-1", "folder-1");
        ScheduledRecording schedule = new ScheduledRecording();
        schedule.stationUuid = "fav-1";
        schedule.stationName = "Favorite FM";
        schedule.streamUrl = "https://example.invalid/fav.mp3";
        schedule.title = "Morning Jazz";
        schedule.setKind(ScheduleKind.WEEKLY);
        schedule.daysOfWeek = ScheduleOccurrence.MONDAY | ScheduleOccurrence.FRIDAY;
        schedule.startMinuteOfDay = 7 * 60 + 30;
        schedule.durationMinutes = 45;
        DesktopAlarm alarm = new DesktopAlarm();
        alarm.stationKey = "fav-1";
        alarm.stationName = "Favorite FM";
        alarm.streamUrl = "https://example.invalid/fav.mp3";
        alarm.hour = 6;
        alarm.minute = 15;
        alarm.repeating = true;

        PortableBackupInterchange.ExportContent content = new PortableBackupInterchange.ExportContent(
                Collections.singletonList(favourite), Collections.emptyList(), Collections.emptyMap(),
                new DesktopSettings(), Collections.singletonList(folder), assignments,
                Collections.singletonList(imported), Collections.singletonList(schedule),
                Collections.singletonList(alarm));
        PortableBackupInterchange.ImportResult parsed = PortableBackupInterchange.parse(
                PortableBackupInterchange.exportBackupZip(content));
        assertEquals(1, parsed.favorites.size());
        assertEquals("Favorite FM", parsed.favorites.get(0).getName());
        assertEquals(1, parsed.importedStations.size());
        assertEquals("Imported FM", parsed.importedStations.get(0).getName());
        assertEquals(1, parsed.folders.size());
        assertEquals("Jazz", parsed.folders.get(0).name);
        assertEquals("folder-1", parsed.folderAssignments.get("fav-1"));
        assertEquals(1, parsed.schedules.size());
        assertEquals(ScheduleKind.WEEKLY, parsed.schedules.get(0).getKind());
        assertEquals(ScheduleOccurrence.MONDAY | ScheduleOccurrence.FRIDAY, parsed.schedules.get(0).daysOfWeek);
        assertEquals("Morning Jazz", parsed.schedules.get(0).title);
        assertEquals(1, parsed.alarms.size());
        assertEquals(6, parsed.alarms.get(0).hour);
        assertEquals(15, parsed.alarms.get(0).minute);
    }

    @Test
    void importsSettingsOnlyJsonAndReportsSkippedAndroidCredentials() throws Exception {
        String settingsJson = "{\"version\":1,\"settings\":{" +
                "\"theme_name\":{\"type\":\"string\",\"value\":\"dark\"}," +
                "\"lastfm_minimum_listening_seconds\":{\"type\":\"int\",\"value\":60}," +
                "\"listenbrainz_enabled\":{\"type\":\"boolean\",\"value\":true}," +
                "\"lastfm_token\":{\"type\":\"string\",\"value\":\"must-not-be-read\"}," +
                "\"station_metadata_config_u\":{\"type\":\"string\",\"value\":" +
                "\"[\\\"CUSTOM\\\",\\\"JSON\\\",\\\"https://example.invalid/now\\\",\\\"a\\\",\\\"t\\\",\\\"\\\",\\\"\\\",\\\"\\\",60,90]\"}" +
                "}}";
        PortableBackupInterchange.ImportResult settingsOnly = PortableBackupInterchange.parse(
                settingsJson.getBytes(StandardCharsets.UTF_8));
        assertEquals("settings", settingsOnly.source);
        assertEquals(Boolean.TRUE, settingsOnly.settings.darkTheme);
        assertEquals(Boolean.TRUE, settingsOnly.settings.listenBrainzEnabled);
        assertEquals(Integer.valueOf(60), settingsOnly.settings.minimumListeningSeconds);
        assertEquals(StationMetadataConfig.Mode.CUSTOM, settingsOnly.customConfigs.get("u").mode);
        assertEquals("https://example.invalid/now", settingsOnly.customConfigs.get("u").url);
        assertTrue(settingsOnly.customConfigs.get("u").scrobbleEnabled,
                "an array-form config written before the scrobble choice keeps the default");

        String androidBackup = "{\"format\":\"radiodroid-portable-backup\",\"version\":1," +
                "\"favourites\":[{\"stationuuid\":\"from-android\",\"name\":\"Android FM\"," +
                "\"url\":\"https://example.invalid/android.mp3\"}]," +
                "\"stations\":[],\"folders\":[],\"songHistory\":[],\"recordingSchedules\":[]," +
                "\"settings\":{\"theme_name\":{\"type\":\"string\",\"value\":\"light\"}}," +
                "\"encryptedCredentials\":{\"kind\":\"aes\",\"body\":\"ciphertext\"}}";
        PortableBackupInterchange.ImportResult imported = PortableBackupInterchange.parse(
                androidBackup.getBytes(StandardCharsets.UTF_8));
        assertTrue(imported.credentialsSkipped);
        assertFalse(imported.notes.isEmpty());
        assertEquals(1, imported.favorites.size());
        assertEquals("Android FM", imported.favorites.get(0).getName());
        assertEquals("from-android", imported.favorites.get(0).getId());
        assertEquals(Boolean.FALSE, imported.settings.darkTheme);
    }

    @Test
    void rejectsBrokenOrMissingBackupDocuments() {
        assertThrows(IOException.class,
                () -> PortableBackupInterchange.parse(new byte[0]));
        assertThrows(IOException.class,
                () -> PortableBackupInterchange.parse("not json".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IOException.class,
                () -> PortableBackupInterchange.parse("{\"format\":\"other\"}".getBytes(StandardCharsets.UTF_8)));
        // A zip without backup.json is rejected.
        assertThrows(IOException.class,
                () -> PortableBackupInterchange.parse(zipWithEntry("other.json", "{}")));
        // A newer format version is rejected.
        assertThrows(IOException.class,
                () -> PortableBackupInterchange.parse(
                        "{\"format\":\"radiodroid-portable-backup\",\"version\":99}"
                                .getBytes(StandardCharsets.UTF_8)));
    }

    private static String readOnlyBackupEntry(byte[] zipBytes) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry = zip.getNextEntry();
            assertNotNull(entry);
            assertEquals("backup.json", entry.getName());
            return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static byte[] zipWithEntry(String name, String content) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    @Test
    void objectFormConfigsRoundTripScrobblingAndLegacyObjectsDefaultOn() throws Exception {
        JSONObject disabledConfig = new JSONObject()
                .put("mode", "CUSTOM")
                .put("format", "JSON")
                .put("url", "https://example.invalid/now.json")
                .put("artist", "artist")
                .put("title", "title")
                .put("album", "")
                .put("artwork", "")
                .put("timestamp", "")
                .put("refreshSeconds", 60)
                .put("maxAgeSeconds", 90)
                .put("scrobbleEnabled", false);
        JSONObject legacyConfig = new JSONObject()
                .put("mode", "CUSTOM")
                .put("format", "JSON")
                .put("url", "https://example.invalid/legacy")
                .put("artist", "artist")
                .put("title", "title");
        JSONObject root = new JSONObject()
                .put("version", 1)
                .put("settings", new JSONObject()
                        .put("station_metadata_config_disabled", new JSONObject()
                                .put("type", "string")
                                .put("value", disabledConfig.toString()))
                        .put("station_metadata_config_legacy", new JSONObject()
                                .put("type", "string")
                                .put("value", legacyConfig.toString())));

        PortableBackupInterchange.ImportResult parsed = PortableBackupInterchange.parse(
                root.toString().getBytes(StandardCharsets.UTF_8));

        assertFalse(parsed.customConfigs.get("disabled").scrobbleEnabled);
        assertTrue(parsed.customConfigs.get("legacy").scrobbleEnabled,
                "an object-form config written before the scrobble choice keeps the default");
    }

}
