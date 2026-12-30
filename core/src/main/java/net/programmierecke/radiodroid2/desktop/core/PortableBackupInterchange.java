package net.programmierecke.radiodroid2.desktop.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import net.programmierecke.radiodroid2.recording.schedule.ScheduledRecording;
import net.programmierecke.radiodroid2.station.live.metadata.custom.StationMetadataConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Android &lt;-&gt; desktop backup interchange.
 *
 * <p>The export is a RadioDroid portable backup: a zip with one
 * {@code backup.json} carrying the format/version header of Android's
 * PortableBackupFormat, favourites in the DataRadioStation JSON schema,
 * user station rows in the StationEntity schema, track history in the
 * TrackHistoryEntry schema and preferences in the SettingsBackupHelper
 * typed-entry schema. The desktop importer also accepts a settings-only
 * SettingsBackupHelper JSON file and raw {@code backup.json}.</p>
 *
 * <p>Passwords, session keys and tokens are never exported. Android's
 * optional {@code encryptedCredentials} section is never decrypted; it is
 * reported as skipped.</p>
 */
public final class PortableBackupInterchange {
    public static final String FORMAT = "radiodroid-portable-backup";
    public static final int VERSION = 1;
    public static final String BACKUP_ENTRY = "backup.json";
    public static final String CONFIG_PREFIX = StationMetadataConfig.PREFIX;
    public static final String APP_VERSION = "RadioDroidDesktop-1.0.0";

    private static final int MAX_JSON_BYTES = 8 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 64;
    private static final int MAX_FAVOURITES = 20000;
    private static final int MAX_HISTORY = 2000;
    private static final int MAX_STATIONS = 50000;
    private static final int MAX_SETTINGS = 2000;

    private PortableBackupInterchange() {
    }

    /** What the desktop app writes into a portable backup. */
    public static final class ExportContent {
        public final List<DesktopStation> favorites;
        public final List<HistoryEntry> history;
        public final Map<String, StationMetadataConfig> customConfigs;
        public final DesktopSettings settings;
        public final List<FavoriteFolder> folders;
        public final Map<String, String> folderAssignments;
        public final List<DesktopStation> importedStations;
        public final List<ScheduledRecording> schedules;
        public final List<DesktopAlarm> alarms;

        public ExportContent(List<DesktopStation> favorites, List<HistoryEntry> history,
                             Map<String, StationMetadataConfig> customConfigs,
                             DesktopSettings settings) {
            this(favorites, history, customConfigs, settings, null, null, null, null, null);
        }

        public ExportContent(List<DesktopStation> favorites, List<HistoryEntry> history,
                             Map<String, StationMetadataConfig> customConfigs,
                             DesktopSettings settings, List<FavoriteFolder> folders,
                             Map<String, String> folderAssignments,
                             List<DesktopStation> importedStations,
                             List<ScheduledRecording> schedules, List<DesktopAlarm> alarms) {
            this.favorites = favorites == null ? Collections.<DesktopStation>emptyList() : favorites;
            this.history = history == null ? Collections.<HistoryEntry>emptyList() : history;
            this.customConfigs = customConfigs == null
                    ? Collections.<String, StationMetadataConfig>emptyMap() : customConfigs;
            this.settings = settings == null ? new DesktopSettings() : settings;
            this.folders = folders == null ? Collections.<FavoriteFolder>emptyList() : folders;
            this.folderAssignments = folderAssignments == null
                    ? Collections.<String, String>emptyMap() : folderAssignments;
            this.importedStations = importedStations == null
                    ? Collections.<DesktopStation>emptyList() : importedStations;
            this.schedules = schedules == null ? Collections.<ScheduledRecording>emptyList() : schedules;
            this.alarms = alarms == null ? Collections.<DesktopAlarm>emptyList() : alarms;
        }
    }

    /** Settings present in a backup; null fields were not in the file. */
    public static final class SettingsPatch {
        public Boolean darkTheme;
        public Boolean lastFmEnabled;
        public Boolean listenBrainzEnabled;
        public Boolean useLastFmArtwork;
        public Boolean scrobbleRadioEnabled;
        public Integer minimumListeningSeconds;
        public Integer volume;
        public Boolean muted;
    }

    /** Decoded content of an imported backup. */
    public static final class ImportResult {
        public final List<DesktopStation> favorites = new ArrayList<>();
        public final List<DesktopStation> importedStations = new ArrayList<>();
        public final List<HistoryEntry> history = new ArrayList<>();
        public final List<FavoriteFolder> folders = new ArrayList<>();
        public final Map<String, String> folderAssignments = new LinkedHashMap<>();
        public final List<ScheduledRecording> schedules = new ArrayList<>();
        public final List<DesktopAlarm> alarms = new ArrayList<>();
        public final Map<String, StationMetadataConfig> customConfigs = new LinkedHashMap<>();
        public final SettingsPatch settings = new SettingsPatch();
        public final List<String> notes = new ArrayList<>();
        public int settingsImported;
        public boolean credentialsSkipped;
        public String source = "";
    }

    /** Builds a portable backup zip compatible with RadioDroid Android. */
    public static byte[] exportBackupZip(ExportContent content) throws IOException {
        ExportContent source = content == null ? new ExportContent(null, null, null, null) : content;
        try {
            JSONObject root = new JSONObject();
            root.put("format", FORMAT);
            root.put("version", VERSION);
            root.put("createdAt", System.currentTimeMillis());
            root.put("appVersion", APP_VERSION);

            JSONArray favourites = new JSONArray();
            JSONArray stations = new JSONArray();
            Set<String> exportedKeys = new LinkedHashSet<>();
            for (DesktopStation station : source.favorites) {
                if (station == null || station.getName().isEmpty()) continue;
                favourites.put(stationToAndroidJson(station));
                String folderId = source.folderAssignments.get(station.key());
                stations.put(stationToEntityJson(station, true, true, folderId));
                exportedKeys.add(station.key().toLowerCase(Locale.ROOT));
            }
            for (DesktopStation station : source.importedStations) {
                if (station == null || station.getName().isEmpty()) continue;
                String key = station.key().toLowerCase(Locale.ROOT);
                if (!exportedKeys.add(key)) continue;
                String folderId = source.folderAssignments.get(station.key());
                stations.put(stationToEntityJson(station, false, true, folderId));
            }
            root.put("favourites", favourites);
            root.put("listeningHistory", new JSONArray());
            root.put("stations", stations);

            JSONArray folderArray = new JSONArray();
            for (FavoriteFolder folder : source.folders) {
                if (folder == null || folder.id.isEmpty()) continue;
                folderArray.put(new JSONObject()
                        .put("id", folder.id)
                        .put("name", folder.name)
                        .put("parentId", folder.parentId == null ? JSONObject.NULL : folder.parentId)
                        .put("sortOrder", folder.sortOrder)
                        .put("createdAt", folder.createdAt));
            }
            root.put("folders", folderArray);

            JSONArray songHistory = new JSONArray();
            for (HistoryEntry entry : source.history) {
                if (entry == null || entry.startedAtMillis <= 0L) continue;
                String track = entry.title == null ? "" : entry.title.trim();
                if (track.isEmpty()) continue;
                JSONObject item = new JSONObject();
                item.put("stationUuid", entry.stationId == null ? "" : entry.stationId);
                item.put("stationIconUrl", "");
                item.put("track", track);
                item.put("artist", entry.artist == null ? "" : entry.artist);
                item.put("title", track);
                item.put("artUrl", JSONObject.NULL);
                item.put("startTime", entry.startedAtMillis);
                item.put("endTime", entry.startedAtMillis);
                songHistory.put(item);
            }
            root.put("songHistory", songHistory);
            JSONArray scheduleArray = new JSONArray();
            for (ScheduledRecording schedule : source.schedules) {
                if (schedule != null && schedule.isUsable()) scheduleArray.put(schedule.toJson());
            }
            root.put("recordingSchedules", scheduleArray);
            JSONArray alarmArray = new JSONArray();
            for (DesktopAlarm alarm : source.alarms) {
                if (alarm != null && (!alarm.stationKey.isEmpty() || !alarm.streamUrl.isEmpty())) {
                    alarmArray.put(alarm.toJson());
                }
            }
            // Desktop extension; Android's PortableBackupFormat ignores unknown root fields.
            root.put("desktopAlarms", alarmArray);
            root.put("settings", settingsToJson(source.settings, source.customConfigs));

            ByteArrayOutputStream zipBytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(zipBytes)) {
                ZipEntry entry = new ZipEntry(BACKUP_ENTRY);
                entry.setTime(0L);
                zip.putNextEntry(entry);
                zip.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            return zipBytes.toByteArray();
        } catch (JSONException failure) {
            throw new IOException("Could not build the portable backup JSON", failure);
        }
    }

    /** Parses a portable backup zip, raw backup.json or settings-only JSON. */
    public static ImportResult parse(byte[] data) throws IOException {
        if (data == null || data.length == 0) {
            throw new IOException("The backup file is empty.");
        }
        String jsonText;
        if (data.length >= 2 && data[0] == 'P' && data[1] == 'K') {
            jsonText = readBackupJsonFromZip(data);
        } else {
            if (data.length > MAX_JSON_BYTES) {
                throw new IOException("The backup JSON is too large.");
            }
            jsonText = new String(data, StandardCharsets.UTF_8);
        }
        JSONObject root;
        try {
            root = new JSONObject(jsonText);
        } catch (JSONException broken) {
            throw new IOException("The backup is not valid JSON.", broken);
        }
        try {
            return parseRoot(root);
        } catch (JSONException broken) {
            throw new IOException("The backup content is broken.", broken);
        }
    }

    private static String readBackupJsonFromZip(byte[] data) throws IOException {
        int entryCount = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("The backup zip has too many entries.");
                }
                String name = entry.getName();
                if (name == null || !name.equals(BACKUP_ENTRY)) {
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = zip.read(buffer)) >= 0) {
                    if (out.size() + read > MAX_JSON_BYTES) {
                        throw new IOException("The backup JSON is too large.");
                    }
                    out.write(buffer, 0, read);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        }
        throw new IOException("The backup zip has no " + BACKUP_ENTRY + " document.");
    }

    private static ImportResult parseRoot(JSONObject root) throws JSONException, IOException {
        ImportResult result = new ImportResult();
        String format = root.optString("format", "");
        boolean portable = FORMAT.equals(format);
        if (!portable) {
            if (!root.has("settings")) {
                throw new IOException("The file is not a RadioDroid portable backup or settings file.");
            }
            result.source = "settings";
        } else {
            int version = root.optInt("version", -1);
            if (version < 1) throw new IOException("The backup has no readable version.");
            if (version > VERSION) {
                throw new IOException("The backup was written by a newer version of RadioDroid.");
            }
            result.source = "portable";
        }

        if (portable) {
            parseStations(root, result);
            parseSongHistory(root, result);
            parseFolders(root, result);
            parseSchedulesAndAlarms(root, result);
            if (root.has("encryptedCredentials") && !root.isNull("encryptedCredentials")) {
                result.credentialsSkipped = true;
                result.notes.add("Android credentials were not imported. Sign in again on this device.");
            }
        }
        JSONObject settings = root.optJSONObject("settings");
        if (settings != null) {
            parseSettings(settings, result);
        }
        return result;
    }

    private static void parseStations(JSONObject root, ImportResult result) throws JSONException {
        Set<String> keys = new LinkedHashSet<>();
        Set<String> streams = new LinkedHashSet<>();
        JSONArray favourites = root.optJSONArray("favourites");
        if (favourites != null) {
            if (favourites.length() > MAX_FAVOURITES) {
                throw new JSONException("Too many favourites");
            }
            for (int i = 0; i < favourites.length(); i++) {
                JSONObject object = favourites.optJSONObject(i);
                if (object == null) continue;
                DesktopStation station = stationFromAndroidJson(object);
                if (station == null) continue;
                addUnique(result.favorites, station, keys, streams);
            }
        }
        JSONArray stations = root.optJSONArray("stations");
        if (stations != null) {
            if (stations.length() > MAX_STATIONS) {
                throw new JSONException("Too many stations");
            }
            for (int i = 0; i < stations.length(); i++) {
                JSONObject object = stations.optJSONObject(i);
                if (object == null) continue;
                boolean isFavorite = object.optBoolean("favourite", false);
                boolean isImported = object.optBoolean("imported", false);
                if (!isFavorite && !isImported) continue;
                DesktopStation station = stationFromEntityJson(object);
                if (station == null) continue;
                String folderId = object.isNull("folderId") ? "" : object.optString("folderId", "").trim();
                if (!folderId.isEmpty()) result.folderAssignments.put(station.key(), folderId);
                if (isFavorite) {
                    addUnique(result.favorites, station, keys, streams);
                }
                if (isImported && !isFavorite) {
                    addUnique(result.importedStations, station, new LinkedHashSet<>(), new LinkedHashSet<>());
                }
            }
        }
    }

    private static void parseFolders(JSONObject root, ImportResult result) throws JSONException {
        JSONArray folders = root.optJSONArray("folders");
        if (folders == null) return;
        if (folders.length() > 5000) throw new JSONException("Too many folders");
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < folders.length(); i++) {
            FavoriteFolder folder = FavoriteFolder.fromJson(folders.optJSONObject(i));
            if (folder != null && ids.add(folder.id)) result.folders.add(folder);
        }
        // Drop references to parents that are not present in the backup.
        for (FavoriteFolder folder : result.folders) {
            if (folder.parentId != null && !ids.contains(folder.parentId)) folder.parentId = null;
        }
        for (Map.Entry<String, String> e : new ArrayList<>(result.folderAssignments.entrySet())) {
            if (!ids.contains(e.getValue())) result.folderAssignments.remove(e.getKey());
        }
    }

    private static void parseSchedulesAndAlarms(JSONObject root, ImportResult result) throws JSONException {
        JSONArray schedules = root.optJSONArray("recordingSchedules");
        if (schedules != null && schedules.length() <= 1000) {
            for (int i = 0; i < schedules.length(); i++) {
                JSONObject o = schedules.optJSONObject(i);
                if (o == null) continue;
                ScheduledRecording schedule = ScheduledRecording.fromJson(o);
                if (schedule.isUsable()) {
                    schedule.uid = 0;
                    result.schedules.add(schedule);
                }
            }
        }
        JSONArray alarms = root.optJSONArray("desktopAlarms");
        if (alarms != null && alarms.length() <= 1000) {
            for (int i = 0; i < alarms.length(); i++) {
                JSONObject o = alarms.optJSONObject(i);
                if (o == null) continue;
                DesktopAlarm alarm = DesktopAlarm.fromJson(o);
                if (!alarm.stationKey.isEmpty() || !alarm.streamUrl.isEmpty()) {
                    alarm.id = 0;
                    result.alarms.add(alarm);
                }
            }
        }
    }

    private static void addUnique(List<DesktopStation> target, DesktopStation station,
                                  Set<String> keys, Set<String> streams) {
        String key = station.key().toLowerCase(Locale.ROOT);
        String stream = normalizeStream(station.getPlaybackUrl());
        if (key.isEmpty() || keys.contains(key) || (!stream.isEmpty() && streams.contains(stream))) {
            return;
        }
        target.add(station);
        keys.add(key);
        if (!stream.isEmpty()) streams.add(stream);
    }

    private static void parseSongHistory(JSONObject root, ImportResult result) throws JSONException {
        JSONArray songs = root.optJSONArray("songHistory");
        if (songs == null) return;
        if (songs.length() > MAX_HISTORY) throw new JSONException("Too many history entries");
        Map<String, String> stationNames = new LinkedHashMap<>();
        for (DesktopStation station : result.favorites) {
            stationNames.put(station.key().toLowerCase(Locale.ROOT), station.getName());
        }
        for (int i = 0; i < songs.length(); i++) {
            JSONObject object = songs.optJSONObject(i);
            if (object == null) continue;
            long stamp = object.optLong("startTime", 0L);
            String title = object.optString("title", "").trim();
            String artist = object.optString("artist", "").trim();
            if (title.isEmpty() && object.optString("track", "").trim().isEmpty()) continue;
            if (title.isEmpty()) title = object.optString("track", "").trim();
            String stationId = object.optString("stationUuid", "").trim();
            String stationName = stationNames.getOrDefault(stationId.toLowerCase(Locale.ROOT),
                    stationId);
            result.history.add(new HistoryEntry(stationId, stationName, artist, title, "",
                    "BACKUP", "portable_backup", Math.max(0L, stamp)));
        }
    }

    private static void parseSettings(JSONObject settings, ImportResult result) throws JSONException {
        if (settings.length() > MAX_SETTINGS) throw new JSONException("Too many settings");
        JSONObject normalized = normalizeSettingsObject(settings);
        SettingsPatch patch = result.settings;
        int count = 0;

        String theme = optTypedString(normalized, "theme_name");
        if ("dark".equalsIgnoreCase(theme)) {
            patch.darkTheme = Boolean.TRUE;
            count++;
        } else if ("light".equalsIgnoreCase(theme)) {
            patch.darkTheme = Boolean.FALSE;
            count++;
        }
        Boolean lastFm = optTypedBoolean(normalized, "lastfm_enabled");
        if (lastFm != null) {
            patch.lastFmEnabled = lastFm;
            count++;
        }
        Boolean listenBrainz = optTypedBoolean(normalized, "listenbrainz_enabled");
        if (listenBrainz != null) {
            patch.listenBrainzEnabled = listenBrainz;
            count++;
        }
        Integer minSeconds = optTypedInt(normalized, "lastfm_minimum_listening_seconds");
        if (minSeconds == null) minSeconds = optTypedInt(normalized, "listenbrainz_minimum_listening_seconds");
        if (minSeconds == null) minSeconds = optTypedInt(normalized, "desktop_minimum_listening_seconds");
        if (minSeconds != null && minSeconds >= 1 && minSeconds <= 3600) {
            patch.minimumListeningSeconds = minSeconds;
            count++;
        }
        Boolean useLfmArt = optTypedBoolean(normalized, "desktop_use_lastfm_artwork");
        if (useLfmArt != null) {
            patch.useLastFmArtwork = useLfmArt;
            count++;
        }
        Boolean discovery = optTypedBoolean(normalized, "desktop_scrobbleradio_enabled");
        if (discovery == null) {
            String mode = optTypedString(normalized, "metadata_discovery_mode");
            if ("disabled".equalsIgnoreCase(mode)) discovery = Boolean.FALSE;
            else if ("automatic".equalsIgnoreCase(mode)) discovery = Boolean.TRUE;
        }
        if (discovery != null) {
            patch.scrobbleRadioEnabled = discovery;
            count++;
        }
        Integer volume = optTypedInt(normalized, "desktop_volume");
        if (volume != null) {
            patch.volume = Math.max(0, Math.min(100, volume));
            count++;
        }
        Boolean muted = optTypedBoolean(normalized, "desktop_muted");
        if (muted != null) {
            patch.muted = muted;
            count++;
        }

        JSONObject rawSettings = settings;
        java.util.Iterator<String> keys = rawSettings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (key == null || !key.startsWith(CONFIG_PREFIX)) continue;
            Object rawValue = rawSettings.opt(key);
            String encoded = null;
            if (rawValue instanceof JSONObject) {
                JSONObject item = (JSONObject) rawValue;
                if ("string".equals(item.optString("type", ""))) {
                    encoded = item.optString("value", "");
                }
            } else if (rawValue instanceof String) {
                encoded = (String) rawValue;
            }
            if (encoded == null || encoded.trim().isEmpty()) continue;
            StationMetadataConfig config = configFromBackup(encoded);
            if (config == null) continue;
            String stationKey = key.substring(CONFIG_PREFIX.length());
            if (stationKey.trim().isEmpty()) continue;
            result.customConfigs.put(stationKey, config);
            count++;
        }
        result.settingsImported = count;
    }

    /** Accepts the typed-entry settings schema (and writes it in export). */
    private static JSONObject normalizeSettingsObject(JSONObject settings) throws JSONException {
        JSONObject normalized = new JSONObject();
        java.util.Iterator<String> keys = settings.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = settings.opt(key);
            if (value instanceof JSONObject) {
                JSONObject item = (JSONObject) value;
                if (item.has("type") && item.has("value")) {
                    normalized.put(key, item);
                }
            }
        }
        return normalized;
    }

    private static String optTypedString(JSONObject settings, String key) {
        JSONObject item = settings.optJSONObject(key);
        if (item == null || !"string".equals(item.optString("type", ""))) return null;
        if (item.isNull("value")) return null;
        return item.optString("value", null);
    }

    private static Boolean optTypedBoolean(JSONObject settings, String key) {
        JSONObject item = settings.optJSONObject(key);
        if (item == null || !"boolean".equals(item.optString("type", ""))) return null;
        Object value = item.opt("value");
        return value instanceof Boolean ? (Boolean) value : null;
    }

    private static Integer optTypedInt(JSONObject settings, String key) {
        JSONObject item = settings.optJSONObject(key);
        if (item == null) return null;
        String type = item.optString("type", "");
        if (!"int".equals(type) && !"long".equals(type)) return null;
        Object value = item.opt("value");
        if (value instanceof Number) return ((Number) value).intValue();
        return null;
    }

    private static StationMetadataConfig configFromBackup(String encoded) {
        try {
            String text = encoded.trim();
            if (text.startsWith("{")) {
                JSONObject object = new JSONObject(text);
                return new StationMetadataConfig(
                        StationMetadataConfig.Mode.valueOf(object.optString("mode", "AUTOMATIC")),
                        StationMetadataConfig.Format.valueOf(object.optString("format", "JSON")),
                        object.optString("url", ""),
                        object.optString("artist", "artist"),
                        object.optString("title", "title"),
                        object.optString("album", ""),
                        object.optString("artwork", ""),
                        object.optString("timestamp", ""),
                        object.optInt("refreshSeconds", StationMetadataConfig.DEFAULT_REFRESH_SECONDS),
                        object.optInt("maxAgeSeconds", StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS),
                        object.optBoolean("scrobbleEnabled", true));
            }
            JSONArray fields = new JSONArray(text);
            if (fields.length() < 5) return null;
            StationMetadataConfig config = new StationMetadataConfig(
                    StationMetadataConfig.Mode.valueOf(fields.getString(0)),
                    StationMetadataConfig.Format.valueOf(fields.getString(1)),
                    fields.optString(2, ""),
                    fields.optString(3, "artist"),
                    fields.optString(4, "title"),
                    fields.optString(5, ""),
                    fields.optString(6, ""),
                    fields.optString(7, ""),
                    fields.optInt(8, StationMetadataConfig.DEFAULT_REFRESH_SECONDS),
                    fields.optInt(9, StationMetadataConfig.DEFAULT_MAX_AGE_SECONDS),
                    fields.optBoolean(10, true));
            if (config.mode == StationMetadataConfig.Mode.CUSTOM && config.url.trim().isEmpty()) {
                return null;
            }
            return config;
        } catch (Exception invalid) {
            return null;
        }
    }

    // ---------------------------------------------------------------- export JSON

    private static JSONObject stationToAndroidJson(DesktopStation station) throws JSONException {
        JSONObject object = new JSONObject();
        String uuid = station.getId().trim();
        if (uuid.isEmpty()) {
            object.put("id", station.getPlaybackUrl());
        } else {
            object.put("stationuuid", uuid);
        }
        object.put("changeuuid", "");
        object.put("name", station.getName());
        object.put("homepage", station.getHomepage());
        object.put("url", station.getPlaybackUrl());
        object.put("favicon", station.getFavicon());
        object.put("country", station.getCountry());
        object.put("countrycode", station.getCountryCode());
        object.put("state", station.getState());
        object.put("tags", station.getTags());
        object.put("language", station.getLanguage());
        object.put("clickcount", station.getClickCount());
        object.put("clicktrend", 0);
        object.put("votes", station.getVotes());
        object.put("bitrate", String.valueOf(station.getBitrate()));
        object.put("codec", station.getCodec());
        object.put("lastcheckok", station.isLastCheckOk() ? "1" : "0");
        object.put("DeletedOnServer", "0");
        object.put("hls", station.isHls() ? "1" : "0");
        object.put("group", "");
        object.put("xmplaylistchannelid", "");
        object.put("xmplaylistchannelnumber", "");
        object.put("xtreamstreamid", "");
        return object;
    }

    private static JSONObject stationToEntityJson(DesktopStation station, boolean favourite,
                                                  boolean imported, String folderId)
            throws JSONException {
        JSONObject object = new JSONObject();
        String uuid = station.getId().trim();
        object.put("stationUuid", uuid.isEmpty() ? "" : uuid);
        object.put("name", station.getName());
        object.put("streamUrl", station.getPlaybackUrl());
        object.put("homePageUrl", station.getHomepage());
        object.put("iconUrl", station.getFavicon());
        object.put("country", station.getCountry());
        object.put("countryCode", station.getCountryCode());
        object.put("state", station.getState());
        object.put("tags", station.getTags());
        object.put("language", station.getLanguage());
        object.put("codec", station.getCodec());
        object.put("bitrate", station.getBitrate());
        object.put("clickCount", station.getClickCount());
        object.put("votes", station.getVotes());
        object.put("working", station.isLastCheckOk());
        object.put("hls", station.isHls());
        object.put("latitude", 0.0);
        object.put("longitude", 0.0);
        object.put("hasGeoInfo", false);
        object.put("lastPlayedAt", 0L);
        object.put("addedAt", 0L);
        object.put("favourite", favourite);
        object.put("folderId", folderId == null || folderId.isEmpty() ? JSONObject.NULL : folderId);
        object.put("sortOrder", 0);
        object.put("group", "");
        object.put("xmPlaylistChannelId", "");
        object.put("xmPlaylistChannelNumber", "");
        object.put("xtreamStreamId", "");
        object.put("imported", imported);
        return object;
    }

    private static DesktopStation stationFromAndroidJson(JSONObject object) {
        try {
            String name = object.optString("name", "").trim();
            String stream = object.optString("url_resolved", "").trim();
            if (stream.isEmpty()) stream = object.optString("url", "").trim();
            if (name.isEmpty() || stream.isEmpty()) return null;
            String uuid = object.optString("stationuuid", "").trim();
            if (uuid.isEmpty()) uuid = object.optString("id", "").trim();
            if (uuid.startsWith("http://") || uuid.startsWith("https://")) uuid = "";
            JSONObject normalized = new JSONObject();
            normalized.put("stationuuid", uuid);
            normalized.put("name", name);
            normalized.put("url", stream);
            normalized.put("url_resolved", stream);
            normalized.put("homepage", object.optString("homepage", ""));
            normalized.put("favicon", object.optString("favicon", ""));
            normalized.put("tags", object.optString("tags", ""));
            normalized.put("country", object.optString("country", ""));
            normalized.put("countrycode", object.optString("countrycode", ""));
            normalized.put("state", object.optString("state", ""));
            normalized.put("language", object.optString("language", ""));
            normalized.put("codec", object.optString("codec", ""));
            normalized.put("bitrate", parseInt(object.opt("bitrate"), 0));
            normalized.put("votes", parseInt(object.opt("votes"), 0));
            normalized.put("clickcount", parseInt(object.opt("clickcount"), 0));
            normalized.put("lastcheckok", parseBoolInt(object.opt("lastcheckok"), 1));
            normalized.put("hls", parseBoolInt(object.opt("hls"), 0));
            return DesktopStation.fromJson(normalized);
        } catch (Exception invalid) {
            return null;
        }
    }

    private static DesktopStation stationFromEntityJson(JSONObject object) {
        try {
            String name = object.optString("name", "").trim();
            String stream = object.optString("streamUrl", "").trim();
            if (stream.isEmpty()) stream = object.optString("url", "").trim();
            if (name.isEmpty() || stream.isEmpty()) return null;
            JSONObject normalized = new JSONObject();
            normalized.put("stationuuid", object.optString("stationUuid", ""));
            normalized.put("name", name);
            normalized.put("url", stream);
            normalized.put("url_resolved", stream);
            normalized.put("homepage", object.optString("homePageUrl", object.optString("homepage", "")));
            normalized.put("favicon", object.optString("iconUrl", object.optString("favicon", "")));
            normalized.put("tags", object.optString("tags", ""));
            normalized.put("country", object.optString("country", ""));
            normalized.put("countrycode", object.optString("countryCode", ""));
            normalized.put("state", object.optString("state", ""));
            normalized.put("language", object.optString("language", ""));
            normalized.put("codec", object.optString("codec", ""));
            normalized.put("bitrate", parseInt(object.opt("bitrate"), 0));
            normalized.put("votes", parseInt(object.opt("votes"), 0));
            normalized.put("clickcount", parseInt(object.opt("clickCount"), 0));
            normalized.put("lastcheckok", object.optBoolean("working", true) ? 1 : 0);
            normalized.put("hls", object.optBoolean("hls", false) ? 1 : 0);
            return DesktopStation.fromJson(normalized);
        } catch (Exception invalid) {
            return null;
        }
    }

    private static int parseInt(Object value, int fallback) {
        if (value instanceof Number) return ((Number) value).intValue();
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static int parseBoolInt(Object value, int fallback) {
        if (value instanceof Boolean) return ((Boolean) value) ? 1 : 0;
        if (value instanceof Number) return ((Number) value).intValue() != 0 ? 1 : 0;
        if (value instanceof String) {
            String text = ((String) value).trim();
            if ("1".equals(text) || "true".equalsIgnoreCase(text)) return 1;
            if ("0".equals(text) || "false".equalsIgnoreCase(text)) return 0;
        }
        return fallback;
    }

    private static JSONObject settingsToJson(DesktopSettings settings,
                                             Map<String, StationMetadataConfig> configs)
            throws JSONException {
        JSONObject out = new JSONObject();
        out.put("theme_name", typedString(settings.darkTheme ? "dark" : "light"));
        out.put("lastfm_enabled", typedBoolean(settings.lastFmEnabled));
        out.put("listenbrainz_enabled", typedBoolean(settings.listenBrainzEnabled));
        out.put("lastfm_minimum_listening_seconds", typedInt(settings.minimumListeningSeconds));
        out.put("listenbrainz_minimum_listening_seconds", typedInt(settings.minimumListeningSeconds));
        out.put("metadata_discovery_mode",
                typedString(settings.scrobbleRadioEnabled ? "automatic" : "disabled"));
        out.put("desktop_scrobbleradio_enabled", typedBoolean(settings.scrobbleRadioEnabled));
        out.put("desktop_use_lastfm_artwork", typedBoolean(settings.useLastFmArtwork));
        out.put("desktop_volume", typedInt(settings.volume));
        out.put("desktop_muted", typedBoolean(settings.muted));
        out.put("desktop_minimum_listening_seconds", typedInt(settings.minimumListeningSeconds));
        if (configs != null) {
            for (Map.Entry<String, StationMetadataConfig> entry : configs.entrySet()) {
                String key = entry.getKey();
                StationMetadataConfig config = entry.getValue();
                if (key == null || key.trim().isEmpty() || config == null) continue;
                JSONArray fields = new JSONArray()
                        .put(config.mode.name())
                        .put(config.format.name())
                        .put(config.url)
                        .put(config.artist)
                        .put(config.title)
                        .put(config.album)
                        .put(config.artwork)
                        .put(config.timestamp)
                        .put(config.refreshSeconds)
                        .put(config.maxAgeSeconds)
                        .put(config.scrobbleEnabled);
                out.put(CONFIG_PREFIX + key, typedString(fields.toString()));
            }
        }
        return out;
    }

    private static JSONObject typedString(String value) throws JSONException {
        return new JSONObject().put("type", "string").put("value", value == null ? "" : value);
    }

    private static JSONObject typedBoolean(boolean value) throws JSONException {
        return new JSONObject().put("type", "boolean").put("value", value);
    }

    private static JSONObject typedInt(int value) throws JSONException {
        return new JSONObject().put("type", "int").put("value", value);
    }

    private static String normalizeStream(String url) {
        if (url == null) return "";
        return url.trim().toLowerCase(Locale.ROOT);
    }
}
