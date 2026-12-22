package net.programmierecke.radiodroid2.desktop.core;

import org.json.JSONObject;

/** Non-secret preferences of RadioDroid Desktop. */
public final class DesktopSettings {
    public boolean darkTheme = false;
    public boolean lastFmEnabled = false;
    public boolean listenBrainzEnabled = false;
    public boolean useLastFmArtwork = true;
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
    public int minimumListeningSeconds = 30;
    public String lastFmUsername = "";
    public String listenBrainzUsername = "";
    public int volume = 80;
    public boolean muted = false;

    public JSONObject toJson() {
        return new JSONObject()
                .put("darkTheme", darkTheme)
                .put("lastFmEnabled", lastFmEnabled)
                .put("listenBrainzEnabled", listenBrainzEnabled)
                .put("useLastFmArtwork", useLastFmArtwork)
                .put("scrobbleRadioEnabled", scrobbleRadioEnabled)
                .put("srmEnabled", srmEnabled)
                .put("rewindEnabled", rewindEnabled)
                .put("rewindInMiniPlayer", rewindInMiniPlayer)
                .put("timeshiftMinutes", Math.max(0, Math.min(30, timeshiftMinutes)))
                .put("prerecordSeconds", Math.max(0, Math.min(600, prerecordSeconds)))
                .put("recordNameFormat", recordNameFormat == null ? "" : recordNameFormat)
                .put("recordNum", Math.max(0, recordNum))
                .put("minimumListeningSeconds", Math.max(1, minimumListeningSeconds))
                .put("lastFmUsername", lastFmUsername == null ? "" : lastFmUsername)
                .put("listenBrainzUsername", listenBrainzUsername == null ? "" : listenBrainzUsername)
                .put("volume", Math.max(0, Math.min(100, volume)))
                .put("muted", muted);
    }

    public static DesktopSettings fromJson(JSONObject o) {
        DesktopSettings s = new DesktopSettings();
        if (o == null) return s;
        s.darkTheme = o.optBoolean("darkTheme", false);
        s.lastFmEnabled = o.optBoolean("lastFmEnabled", false);
        s.listenBrainzEnabled = o.optBoolean("listenBrainzEnabled", false);
        s.useLastFmArtwork = o.optBoolean("useLastFmArtwork", true);
        s.scrobbleRadioEnabled = o.optBoolean("scrobbleRadioEnabled", true);
        s.srmEnabled = o.optBoolean("srmEnabled", false);
        s.rewindEnabled = o.optBoolean("rewindEnabled", true);
        s.rewindInMiniPlayer = o.optBoolean("rewindInMiniPlayer", false);
        s.timeshiftMinutes = Math.max(0, Math.min(30, o.optInt("timeshiftMinutes", 5)));
        s.prerecordSeconds = Math.max(0, Math.min(600, o.optInt("prerecordSeconds", 0)));
        s.recordNameFormat = o.optString("recordNameFormat",
                net.programmierecke.radiodroid2.recording.RecordingFileNaming.NAME_FORMAT_STATION_ARTIST_TRACK_DATE_TIME);
        s.recordNum = Math.max(0, o.optInt("recordNum", 0));
        s.minimumListeningSeconds = Math.max(1, o.optInt("minimumListeningSeconds", 30));
        s.lastFmUsername = o.optString("lastFmUsername", "");
        s.listenBrainzUsername = o.optString("listenBrainzUsername", "");
        s.volume = Math.max(0, Math.min(100, o.optInt("volume", 80)));
        s.muted = o.optBoolean("muted", false);
        return s;
    }
}
