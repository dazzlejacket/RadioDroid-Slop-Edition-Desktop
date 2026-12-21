package net.programmierecke.radiodroid2;

/**
 * Desktop build constants replacing the generated Android BuildConfig.
 * The version is kept in step with composeApp/build.gradle.
 */
public final class BuildConfig {
    public static final String VERSION_NAME = "1.0.0";
    // The desktop prototype allows the local HTTP capture endpoint used by the
    // live verification harness (ListenBrainzApiClient's localTest guard).
    // Production endpoints are always https.
    public static final boolean DEBUG = true;

    private BuildConfig() {
    }
}
