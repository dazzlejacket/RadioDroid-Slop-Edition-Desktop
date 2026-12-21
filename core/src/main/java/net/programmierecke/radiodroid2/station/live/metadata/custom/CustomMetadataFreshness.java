/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/custom/CustomMetadataFreshness.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.custom;

import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

/** One freshness rule for custom metadata, independent of the playback service. */
public final class CustomMetadataFreshness {
    public static final long FUTURE_SKEW_MS = 30_000L;

    private CustomMetadataFreshness() {
    }

    /**
     * A record without a source timestamp is fresh for the fetch lease. A
     * record with a timestamp is fresh only while its age lies inside the
     * configured maximum age and it is not far in the future.
     */
    public static TrackFreshness classify(long timestamp, int maxAgeSeconds, long now) {
        if (timestamp <= 0) return TrackFreshness.UNKNOWN;
        long age = now - timestamp;
        if (age < -FUTURE_SKEW_MS || age > Math.max(1, maxAgeSeconds) * 1000L) {
            return TrackFreshness.STALE;
        }
        return TrackFreshness.RECENT;
    }

    /** How long the fetched record may be published, in milliseconds. */
    public static long publishLeaseMillis(long timestamp, int maxAgeSeconds, long now) {
        long maxAgeMs = Math.max(1, maxAgeSeconds) * 1000L;
        if (timestamp <= 0) return maxAgeMs;
        long remaining = timestamp + maxAgeMs - now;
        if (remaining <= 0) return 0;
        return Math.min(maxAgeMs, remaining);
    }
}
