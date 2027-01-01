/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/custom/StationMetadataConfig.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the Android SharedPreferences load/save methods moved to
 * the desktop AppStore; the config value object and its validation are kept.
 */
package net.programmierecke.radiodroid2.station.live.metadata.custom;

public final class StationMetadataConfig {
    public enum Mode { AUTOMATIC, CUSTOM, SRM_ONLY }
    public enum Format { JSON, XML, TEXT }

    public static final String PREFIX = "station_metadata_config_";
    public static final int DEFAULT_REFRESH_SECONDS = 60;
    public static final int MIN_REFRESH_SECONDS = 15;
    public static final int MAX_REFRESH_SECONDS = 360;
    public static final int DEFAULT_MAX_AGE_SECONDS = 90;
    public static final int SAME = 0;

    public static final StationMetadataConfig DEFAULT =
            new StationMetadataConfig(Mode.AUTOMATIC, Format.JSON, "", "artist", "title");

    public final Mode mode;
    public final Format format;
    public final String url;
    public final String artist;
    public final String title;
    public final String album, artwork, timestamp;
    public final int refreshSeconds, maxAgeSeconds;
    /** Whether this station may send now-playing/scrobble/listen submissions. */
    public final boolean scrobbleEnabled;
    public final TrackFormatRule.Format trackFormat;
    public final String trackSeparator;
    public final String stripText;

    public boolean hasSimpleTrackRule() {
        return trackFormat != TrackFormatRule.Format.AUTO
                || !trackSeparator.isEmpty()
                || !stripText.isEmpty();
    }

    /**
     * True only for the mode that reads the stream's own ICY/ID3 tags (and
     * optional external discovery). Never true for SRM_ONLY.
     */
    public boolean usesStreamMetadata() {
        return mode == Mode.AUTOMATIC;
    }

    /** True only for the explicit custom endpoint mode. */
    public boolean usesCustomEndpoint() {
        return mode == Mode.CUSTOM;
    }

    /** True when this mode asks for the audio recognition. */
    public boolean isRecognitionOnly() {
        return mode == Mode.SRM_ONLY;
    }

    /**
     * Whether a metadata mode can be used on the desktop. SRM_ONLY
     * (Recognition Mode) needs the bundled fingerprint engine; without it the
     * mode stays unavailable and never falls back to stream or channel
     * metadata.
     */
    public static boolean desktopAvailable(Mode mode, boolean recognitionEngineAvailable) {
        return mode != Mode.SRM_ONLY || recognitionEngineAvailable;
    }

    /** Kept for callers without an engine signal: SRM_ONLY is unavailable. */
    public static boolean desktopAvailable(Mode mode) {
        return desktopAvailable(mode, false);
    }

    /** The note shown for SRM_ONLY when the engine is missing. */
    public static String desktopUnavailableNote() {
        return "Song identification is not available on this device.";
    }

    /** The note shown for SRM_ONLY when the engine is present. */
    public static String desktopRecognitionNote() {
        return "Songs are identified only from the audio you hear.";
    }

    /** Whether the station may publish plays externally; missing settings use the default, which is on. */
    public static boolean scrobblingAllowed(StationMetadataConfig config) {
        return config == null || config.scrobbleEnabled;
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title) {
        this(mode, format, url, artist, title, "", "", "", DEFAULT_REFRESH_SECONDS,
                DEFAULT_MAX_AGE_SECONDS);
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp) {
        this(mode, format, url, artist, title, album, artwork, timestamp,
                DEFAULT_REFRESH_SECONDS, DEFAULT_MAX_AGE_SECONDS);
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp,
                                 int refreshSeconds, int maxAgeSeconds) {
        this(mode, format, url, artist, title, album, artwork, timestamp,
                refreshSeconds, maxAgeSeconds, true);
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp,
                                 int refreshSeconds, int maxAgeSeconds, boolean scrobbleEnabled) {
        this(mode, format, url, artist, title, album, artwork, timestamp,
                refreshSeconds, maxAgeSeconds, scrobbleEnabled,
                TrackFormatRule.Format.AUTO, "", "");
    }

    public StationMetadataConfig(Mode mode, Format format, String url, String artist, String title,
                                 String album, String artwork, String timestamp,
                                 int refreshSeconds, int maxAgeSeconds, boolean scrobbleEnabled,
                                 TrackFormatRule.Format trackFormat, String trackSeparator,
                                 String stripText) {
        this.mode = mode == null ? Mode.AUTOMATIC : mode;
        this.format = format == null ? Format.JSON : format;
        this.url = url == null ? "" : url.trim();
        this.artist = artist == null ? "" : artist;
        this.title = title == null ? "" : title;
        this.album = album == null ? "" : album;
        this.artwork = artwork == null ? "" : artwork;
        this.timestamp = timestamp == null ? "" : timestamp;
        this.refreshSeconds = Math.max(MIN_REFRESH_SECONDS,
                Math.min(MAX_REFRESH_SECONDS, refreshSeconds > 0 ? refreshSeconds
                        : DEFAULT_REFRESH_SECONDS));
        int fallbackAge = Math.max(DEFAULT_MAX_AGE_SECONDS, this.refreshSeconds * 3);
        int age = maxAgeSeconds > 0 ? maxAgeSeconds : fallbackAge;
        this.maxAgeSeconds = Math.max(this.refreshSeconds, Math.min(360, age));
        this.scrobbleEnabled = scrobbleEnabled;
        this.trackFormat = trackFormat == null ? TrackFormatRule.Format.AUTO : trackFormat;
        this.trackSeparator = trackSeparator == null ? "" : trackSeparator;
        this.stripText = stripText == null ? "" : stripText.trim();
    }
}
