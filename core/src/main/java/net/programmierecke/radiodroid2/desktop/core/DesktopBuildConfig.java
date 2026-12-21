package net.programmierecke.radiodroid2.desktop.core;

import java.io.File;
import java.io.InputStream;
import java.util.Properties;

/**
 * Runtime build information of RadioDroid Desktop.
 *
 * <p>Last.fm application credentials are read from the generated, untracked
 * build resource (sourced from local.properties) or from environment/system
 * properties. User credentials (session keys and tokens) are never stored
 * here; they live in the platform credential vault.</p>
 */
public final class DesktopBuildConfig {
    private static final Properties BUILD = load();

    private DesktopBuildConfig() {
    }

    private static Properties load() {
        Properties props = new Properties();
        try (InputStream in = DesktopBuildConfig.class.getResourceAsStream("/radiodroid-build.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (Exception ignored) {
            // A build without local.properties simply has no bundled API key.
        }
        return props;
    }

    public static String lastFmApiKey() {
        return firstNonEmpty(System.getProperty("radiodroid.lastfm.api.key"),
                System.getenv("LASTFM_API_KEY"), BUILD.getProperty("lastfm.api.key", ""));
    }

    public static String lastFmApiSecret() {
        return firstNonEmpty(System.getProperty("radiodroid.lastfm.api.secret"),
                System.getenv("LASTFM_API_SECRET"), BUILD.getProperty("lastfm.api.secret", ""));
    }

    /**
     * Optional endpoint overrides. Empty means the production API endpoint;
     * the live verification harness points these at a local capture server.
     */
    public static String lastFmApiBaseOverride() {
        return firstNonEmpty(System.getProperty("radiodroid.lastfm.apiBase"),
                System.getenv("RADIODROID_LASTFM_API_BASE"));
    }

    public static String listenBrainzApiBaseOverride() {
        return firstNonEmpty(System.getProperty("radiodroid.listenbrainz.apiBase"),
                System.getenv("RADIODROID_LISTENBRAINZ_API_BASE"));
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    /**
     * The user data directory: %APPDATA% on Windows, Application Support on
     * macOS, XDG_CONFIG_HOME on Linux. A system property can override it for
     * tests and portable runs.
     */
    public static File dataDirectory() {
        String override = System.getProperty("radiodroid.dataDir", "");
        if (!override.trim().isEmpty()) {
            return new File(override);
        }
        String os = System.getProperty("os.name", "").toLowerCase();
        String home = System.getProperty("user.home", ".");
        File base;
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            base = appData != null && !appData.isEmpty()
                    ? new File(appData, "RadioDroidDesktop")
                    : new File(home, ".radiodroid-desktop");
        } else if (os.contains("mac")) {
            base = new File(home, "Library/Application Support/RadioDroidDesktop");
        } else {
            String xdg = System.getenv("XDG_CONFIG_HOME");
            base = xdg != null && !xdg.isEmpty()
                    ? new File(xdg, "radiodroid-desktop")
                    : new File(home, ".config/radiodroid-desktop");
        }
        return base;
    }
}
