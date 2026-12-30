package net.programmierecke.radiodroid2.discovery;

import java.util.Locale;

/**
 * Plain value object representing a radio station for on-device taste profiling
 * and recommendation scoring.
 */
public final class DiscoveryStation {

    public final String id;
    public final String name;
    public final String tags;
    public final String language;
    public final String countryCode;
    public final String codec;
    public final int bitrate;
    public final int votes;
    public final int clickCount;
    public final int clickTrend;
    public final boolean working;
    public final String homepage;

    public DiscoveryStation(
            String id,
            String name,
            String tags,
            String language,
            String countryCode,
            String codec,
            int bitrate,
            int votes,
            int clickCount,
            int clickTrend,
            boolean working,
            String homepage) {
        this.id = safe(id);
        this.name = safe(name);
        this.tags = safe(tags);
        this.language = safe(language);
        this.countryCode = safe(countryCode).toUpperCase(Locale.ROOT);
        this.codec = safe(codec);
        this.bitrate = Math.max(0, bitrate);
        this.votes = Math.max(0, votes);
        this.clickCount = Math.max(0, clickCount);
        this.clickTrend = clickTrend;
        this.working = working;
        this.homepage = safe(homepage);
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
