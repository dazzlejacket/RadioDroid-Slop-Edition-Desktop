package net.programmierecke.radiodroid2.desktop.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;
import net.programmierecke.radiodroid2.station.live.metadata.custom.TrackFormatRule;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Local JSON persistence for the desktop app (favourites, history, settings
 * and per-station metadata sources). Files are written atomically. The
 * directory is platform-native and contains no bundled secrets.
 */
public final class AppStore {
    private static final int MAX_HISTORY = 500;
    private static final int MAX_SCROBBLES = 300;

    private final File dataDir;
    private final File artworkCacheDir;

    public AppStore(File dataDir) {
        this.dataDir = dataDir;
        this.artworkCacheDir = new File(dataDir, "artwork-cache");
        //noinspection ResultOfMethodCallIgnored
        dataDir.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        artworkCacheDir.mkdirs();
    }

    public static AppStore defaultStore() {
        return new AppStore(DesktopBuildConfig.dataDirectory());
    }

    public File getDataDir() {
        return dataDir;
    }

    public File getArtworkCacheDir() {
        return artworkCacheDir;
    }

    public File getCatalogCacheDir() {
        File dir = new File(dataDir, "catalog_cache");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    public File getRecordingsDir() {
        File dir = new File(dataDir, "recordings");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    public synchronized List<FavoriteFolder> loadFolders() {
        List<FavoriteFolder> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "folders.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("folders");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            FavoriteFolder folder = FavoriteFolder.fromJson(array.optJSONObject(i));
            if (folder != null) result.add(folder);
        }
        return result;
    }

    public synchronized void saveFolders(List<FavoriteFolder> folders) {
        JSONArray array = new JSONArray();
        for (FavoriteFolder folder : folders) array.put(folder.toJson());
        writeObject(new File(dataDir, "folders.json"), new JSONObject().put("folders", array));
    }

    public synchronized Map<String, String> loadFolderAssignments() {
        Map<String, String> result = new LinkedHashMap<>();
        JSONObject root = readObject(new File(dataDir, "folder_assignments.json"));
        if (root == null) return result;
        JSONObject map = root.optJSONObject("assignments");
        if (map == null) return result;
        java.util.Iterator<String> keys = map.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            String value = map.optString(key, "");
            if (!key.isEmpty() && !value.isEmpty()) result.put(key, value);
        }
        return result;
    }

    public synchronized void saveFolderAssignments(Map<String, String> assignments) {
        JSONObject map = new JSONObject();
        for (Map.Entry<String, String> e : assignments.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty()) {
                map.put(e.getKey(), e.getValue());
            }
        }
        writeObject(new File(dataDir, "folder_assignments.json"),
                new JSONObject().put("assignments", map));
    }

    public synchronized List<RecordingRecord> loadRecordings() {
        List<RecordingRecord> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "recordings.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("recordings");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(RecordingRecord.fromJson(o));
        }
        return result;
    }

    public synchronized void saveRecordings(List<RecordingRecord> recordings) {
        JSONArray array = new JSONArray();
        for (RecordingRecord record : recordings) array.put(record.toJson());
        writeObject(new File(dataDir, "recordings.json"), new JSONObject().put("recordings", array));
    }

    /** The remembered broadcasts of the archives. */
    public synchronized List<ArchiveShowRecord> loadArchiveShows() {
        List<ArchiveShowRecord> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "archive_shows.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("shows");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            org.json.JSONObject o = array.optJSONObject(i);
            if (o == null) continue;
            ArchiveShowRecord record = ArchiveShowRecord.fromJson(o);
            if (record != null) result.add(record);
        }
        return result;
    }

    public synchronized void saveArchiveShows(List<ArchiveShowRecord> shows) {
        JSONArray array = new JSONArray();
        for (ArchiveShowRecord record : shows) array.put(record.toJson());
        writeObject(new File(dataDir, "archive_shows.json"), new JSONObject().put("shows", array));
    }

    public synchronized List<ScheduledRecording> loadSchedules() {
        List<ScheduledRecording> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "recording_schedules.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("schedules");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(ScheduledRecording.fromJson(o));
        }
        return result;
    }

    public synchronized void saveSchedules(List<ScheduledRecording> schedules) {
        JSONArray array = new JSONArray();
        for (ScheduledRecording s : schedules) array.put(s.toJson());
        writeObject(new File(dataDir, "recording_schedules.json"),
                new JSONObject().put("schedules", array));
    }

    public synchronized List<DesktopAlarm> loadAlarms() {
        List<DesktopAlarm> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "alarms.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("alarms");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(DesktopAlarm.fromJson(o));
        }
        return result;
    }

    public synchronized void saveAlarms(List<DesktopAlarm> alarms) {
        JSONArray array = new JSONArray();
        for (DesktopAlarm alarm : alarms) array.put(alarm.toJson());
        writeObject(new File(dataDir, "alarms.json"), new JSONObject().put("alarms", array));
    }

    public synchronized List<DesktopStation> loadImportedStations() {
        List<DesktopStation> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "imported_stations.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("stations");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) {
                DesktopStation s = DesktopStation.fromJson(o);
                if (!s.key().isEmpty() && !s.getName().isEmpty()) result.add(s);
            }
        }
        return result;
    }

    public synchronized void saveImportedStations(List<DesktopStation> stations) {
        JSONArray array = new JSONArray();
        for (DesktopStation s : stations) array.put(s.toJson());
        writeObject(new File(dataDir, "imported_stations.json"),
                new JSONObject().put("stations", array));
    }

    public synchronized DesktopSettings loadSettings() {
        JSONObject root = readObject(new File(dataDir, "settings.json"));
        return DesktopSettings.fromJson(root);
    }

    public synchronized void saveSettings(DesktopSettings settings) {
        writeObject(new File(dataDir, "settings.json"), settings.toJson());
    }

    public synchronized List<DesktopStation> loadFavorites() {
        List<DesktopStation> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "favorites.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("stations");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                DesktopStation station = DesktopStation.fromJson(object);
                if (!station.key().isEmpty()) result.add(station);
            }
        }
        return result;
    }

    public synchronized void saveFavorites(List<DesktopStation> stations) {
        JSONArray array = new JSONArray();
        for (DesktopStation station : stations) {
            array.put(station.toJson());
        }
        writeObject(new File(dataDir, "favorites.json"), new JSONObject().put("stations", array));
    }

    public synchronized Map<String, StationMetadataConfig> loadCustomConfigs() {
        Map<String, StationMetadataConfig> result = new LinkedHashMap<>();
        JSONObject root = readObject(new File(dataDir, "custom_metadata.json"));
        if (root == null) return result;
        JSONArray names = root.names();
        if (names == null) return result;
        for (int i = 0; i < names.length(); i++) {
            String key = names.optString(i);
            JSONObject o = root.optJSONObject(key);
            if (o == null) continue;
            try {
                result.put(key, new StationMetadataConfig(
                        StationMetadataConfig.Mode.valueOf(o.optString("mode", "AUTOMATIC")),
                        StationMetadataConfig.Format.valueOf(o.optString("format", "JSON")),
                        o.optString("url", ""),
                        o.optString("artist", ""),
                        o.optString("title", ""),
                        o.optString("album", ""),
                        o.optString("artwork", ""),
                        o.optString("timestamp", ""),
                        o.optInt("refreshSeconds", StationMetadataConfig.DEFAULT_REFRESH_SECONDS),
                        o.optInt("maxAgeSeconds", StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS),
                        o.optBoolean("scrobbleEnabled", true),
                        parseTrackFormat(o.optString("trackFormat", "AUTO")),
                        o.optString("trackSeparator", ""),
                        o.optString("stripText", "")));
            } catch (IllegalArgumentException invalid) {
                // Ignore an invalid old entry rather than losing every config.
            }
        }
        return result;
    }

    public synchronized void saveCustomConfigs(Map<String, StationMetadataConfig> configs) {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, StationMetadataConfig> entry : configs.entrySet()) {
            StationMetadataConfig c = entry.getValue();
            root.put(entry.getKey(), new JSONObject()
                    .put("mode", c.mode.name())
                    .put("format", c.format.name())
                    .put("url", c.url)
                    .put("artist", c.artist)
                    .put("title", c.title)
                    .put("album", c.album)
                    .put("artwork", c.artwork)
                    .put("timestamp", c.timestamp)
                    .put("refreshSeconds", c.refreshSeconds)
                    .put("maxAgeSeconds", c.maxAgeSeconds)
                    .put("scrobbleEnabled", c.scrobbleEnabled)
                    .put("trackFormat", c.trackFormat.name())
                    .put("trackSeparator", c.trackSeparator)
                    .put("stripText", c.stripText));
        }
        writeObject(new File(dataDir, "custom_metadata.json"), root);
    }

    private static TrackFormatRule.Format parseTrackFormat(String raw) {
        if (raw == null || raw.trim().isEmpty()) return TrackFormatRule.Format.AUTO;
        try {
            return TrackFormatRule.Format.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return TrackFormatRule.Format.AUTO;
        }
    }

    public synchronized List<HistoryEntry> loadHistory() {
        List<HistoryEntry> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "history.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("entries");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(HistoryEntry.fromJson(o));
        }
        return result;
    }

    public synchronized void saveHistory(List<HistoryEntry> entries) {
        JSONArray array = new JSONArray();
        int start = Math.max(0, entries.size() - MAX_HISTORY);
        for (int i = start; i < entries.size(); i++) {
            array.put(entries.get(i).toJson());
        }
        writeObject(new File(dataDir, "history.json"), new JSONObject().put("entries", array));
    }

    public synchronized List<ScrobbleRecord> loadScrobbles() {
        List<ScrobbleRecord> result = new ArrayList<>();
        JSONObject root = readObject(new File(dataDir, "scrobbles.json"));
        if (root == null) return result;
        JSONArray array = root.optJSONArray("records");
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o != null) result.add(ScrobbleRecord.fromJson(o));
        }
        return result;
    }

    public synchronized void saveScrobbles(List<ScrobbleRecord> records) {
        JSONArray array = new JSONArray();
        int start = Math.max(0, records.size() - MAX_SCROBBLES);
        for (int i = start; i < records.size(); i++) {
            array.put(records.get(i).toJson());
        }
        writeObject(new File(dataDir, "scrobbles.json"), new JSONObject().put("records", array));
    }

    private static JSONObject readObject(File file) {
        if (!file.exists()) return null;
        try {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            // A file that Windows Notepad or PowerShell wrote can start with
            // a byte order mark, which the JSON parser refuses to read.
            if (!text.isEmpty() && text.charAt(0) == (char) 0xFEFF) {
                text = text.substring(1);
            }
            if (text.trim().isEmpty()) return null;
            return new JSONObject(text);
        } catch (Exception invalid) {
            return null;
        }
    }

    private static void writeObject(File target, JSONObject object) {
        try {
            File parent = target.getParentFile();
            if (parent != null) parent.mkdirs();
            File temp = new File(parent, target.getName() + ".tmp");
            Files.write(temp.toPath(), object.toString(2).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception noAtomicMove) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception ignored) {
            // Persistence failure must not crash playback; the UI can still use memory state.
        }
    }
}
