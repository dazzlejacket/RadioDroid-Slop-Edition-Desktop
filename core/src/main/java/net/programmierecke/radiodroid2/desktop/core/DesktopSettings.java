package net.programmierecke.radiodroid2.desktop.core;

import org.json.JSONObject;

/** Non-secret preferences of RadioDroid Desktop. */
public final class DesktopSettings {
    public boolean darkTheme = false;
    public boolean lastFmEnabled = false;
    public boolean listenBrainzEnabled = false;
    public boolean useLastFmArtwork = true;
    /** Save Data: disables external artwork lookups while keeping cached artwork, metadata, recognition and playback. */
    public boolean saveDataArtwork = false;
    /** Preferred stream quality profile: auto, highest, balanced, data_saver. */
    public String preferredQuality = "auto";
    public boolean scrobbleRadioEnabled = true;
    /** Suzuki Recognition (SRM_ONLY stations); off by default as on Android. */
    public boolean srmEnabled = false;
    /** The -15 s rewind / back-to-live button, as on Android. Default on. */
    public boolean rewindEnabled = true;
    /** Show the rewind button in the mini player too (Android default: off). */
    public boolean rewindInMiniPlayer = false;
    /** Minutes of the on-disk time shift buffer; 0 switches it off. */
    public int timeshiftMinutes = 5;
    /** Seconds of buffered audio written before the start of a recording. */
    public int prerecordSeconds = 0;
    /** The stored RadioDroid name-format template of the settings. */
    public String recordNameFormat =
            net.programmierecke.radiodroid2.recording.RecordingFileNaming.NAME_FORMAT_STATION_ARTIST_TRACK_DATE_TIME;
    /** The running number of recordings, as Android's record_num. */
    public int recordNum = 0;
    /** The equalizer switch of the playback settings (Android default: off). */
    public boolean equalizerEnabled = false;
    /** The stored band levels in millibel, comma separated, as on Android. */
    public String equalizerLevels = "";
    /** The stored pre-amplification in millibel. */
    public int equalizerPreamp = 0;
    /** Look up the lyrics of the current track in the background. */
    public boolean lyricsEnabled = false;
    /** How much of the log is kept: off, normal, verbose or all. */
    public String logLevel = "normal";
    public int minimumListeningSeconds = 30;
    public String lastFmUsername = "";
    public String listenBrainzUsername = "";
    public int volume = 80;
    public boolean muted = false;
    /** What the window close button does: ask, minimize or quit. */
    public String closeAction = "ask";

    public JSONObject toJson() {
        return new JSONObject()
                .put("darkTheme", darkTheme)
                .put("lastFmEnabled", lastFmEnabled)
                .put("listenBrainzEnabled", listenBrainzEnabled)
                .put("useLastFmArtwork", useLastFmArtwork)
                .put("saveDataArtwork", saveDataArtwork)
                .put("preferredQuality", preferredQuality == null ? "auto" : preferredQuality)
                .put("scrobbleRadioEnabled", scrobbleRadioEnabled)
                .put("srmEnabled", srmEnabled)
                .put("rewindEnabled", rewindEnabled)
                .put("rewindInMiniPlayer", rewindInMiniPlayer)
                .put("timeshiftMinutes", Math.max(0, Math.min(30, timeshiftMinutes)))
                .put("prerecordSeconds", Math.max(0, Math.min(600, prerecordSeconds)))
                .put("recordNameFormat", recordNameFormat == null ? "" : recordNameFormat)
                .put("recordNum", Math.max(0, recordNum))
                .put("equalizerEnabled", equalizerEnabled)
                .put("equalizerLevels", equalizerLevels == null ? "" : equalizerLevels)
                .put("equalizerPreamp", Math.max(-1500, Math.min(1500, equalizerPreamp)))
                .put("lyricsEnabled", lyricsEnabled)
                .put("logLevel", logLevel == null ? "normal" : logLevel)
                .put("minimumListeningSeconds", Math.max(1, minimumListeningSeconds))
                .put("lastFmUsername", lastFmUsername == null ? "" : lastFmUsername)
                .put("listenBrainzUsername", listenBrainzUsername == null ? "" : listenBrainzUsername)
                .put("volume", Math.max(0, Math.min(100, volume)))
                .put("muted", muted)
                .put("closeAction", normalizeCloseAction(closeAction));
    }

    public static DesktopSettings fromJson(JSONObject o) {
        DesktopSettings s = new DesktopSettings();
        if (o == null) return s;
        s.darkTheme = o.optBoolean("darkTheme", false);
        s.lastFmEnabled = o.optBoolean("lastFmEnabled", false);
        s.listenBrainzEnabled = o.optBoolean("listenBrainzEnabled", false);
        s.useLastFmArtwork = o.optBoolean("useLastFmArtwork", true);
        s.saveDataArtwork = o.optBoolean("saveDataArtwork", false);
        s.preferredQuality = o.optString("preferredQuality", "auto");
        s.scrobbleRadioEnabled = o.optBoolean("scrobbleRadioEnabled", true);
        s.srmEnabled = o.optBoolean("srmEnabled", false);
        s.rewindEnabled = o.optBoolean("rewindEnabled", true);
        s.rewindInMiniPlayer = o.optBoolean("rewindInMiniPlayer", false);
        s.timeshiftMinutes = Math.max(0, Math.min(30, o.optInt("timeshiftMinutes", 5)));
        s.prerecordSeconds = Math.max(0, Math.min(600, o.optInt("prerecordSeconds", 0)));
        s.recordNameFormat = o.optString("recordNameFormat",
                net.programmierecke.radiodroid2.recording.RecordingFileNaming.NAME_FORMAT_STATION_ARTIST_TRACK_DATE_TIME);
        s.recordNum = Math.max(0, o.optInt("recordNum", 0));
        s.equalizerEnabled = o.optBoolean("equalizerEnabled", false);
        s.equalizerLevels = o.optString("equalizerLevels", "");
        s.equalizerPreamp = Math.max(-1500, Math.min(1500, o.optInt("equalizerPreamp", 0)));
        s.lyricsEnabled = o.optBoolean("lyricsEnabled", false);
        s.logLevel = o.optString("logLevel", "normal");
        s.minimumListeningSeconds = Math.max(1, o.optInt("minimumListeningSeconds", 30));
        s.lastFmUsername = o.optString("lastFmUsername", "");
        s.listenBrainzUsername = o.optString("listenBrainzUsername", "");
        s.volume = Math.max(0, Math.min(100, o.optInt("volume", 80)));
        s.muted = o.optBoolean("muted", false);
        s.closeAction = normalizeCloseAction(o.optString("closeAction", "ask"));
        return s;
    }

    private static String normalizeCloseAction(String value) {
        if ("minimize".equals(value) || "quit".equals(value)) return value;
        return "ask";
    }
}
