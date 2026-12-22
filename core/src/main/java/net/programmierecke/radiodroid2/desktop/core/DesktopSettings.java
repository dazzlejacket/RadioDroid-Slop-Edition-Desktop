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
        s.minimumListeningSeconds = Math.max(1, o.optInt("minimumListeningSeconds", 30));
        s.lastFmUsername = o.optString("lastFmUsername", "");
        s.listenBrainzUsername = o.optString("listenBrainzUsername", "");
        s.volume = Math.max(0, Math.min(100, o.optInt("volume", 80)));
        s.muted = o.optBoolean("muted", false);
        return s;
    }
}
