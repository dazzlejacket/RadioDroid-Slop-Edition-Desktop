package net.programmierecke.radiodroid2.desktop.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;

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
                        o.optInt("maxAgeSeconds", StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS)));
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
                    .put("maxAgeSeconds", c.maxAgeSeconds));
        }
        writeObject(new File(dataDir, "custom_metadata.json"), root);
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
