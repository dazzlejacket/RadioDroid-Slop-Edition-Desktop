/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/DiscoveryTrack.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: field set reduced to what the bundled connector parsers
 * produce; freshness uses the same timestamp/lease rule as the Android app.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import net.programmierecke.radiodroid2.station.live.metadata.TrackFreshness;

/** An exactly identified source record. Unknown audio delay is never promoted to VERIFIED. */
public final class DiscoveryTrack {
    /**
     * How long a song that a platform names as the current one may be shown.
     */
    public static final long CURRENT_SONG_LEASE_MS = 10 * 60 * 1000L;

    /** How long a track that was found may be shown as the song that plays now. */
    public static final long MAX_AGE_MILLIS = 60_000L;
    /** Maximum age of an external timestamp before it is stale. */
    public static final long MAX_AGE_MS = 6 * 60 * 1000L;

    public final String artist, title, album, artworkUrl;
    public final String showName, hostName;
    public final long stamp;
    public final boolean requiresAudioIdentity;
    public final boolean authoritativeNowPlaying;
    private final long currentIntervalDeadline;

    public DiscoveryTrack(String artist, String title, long stamp) {
        this(artist, title, stamp, false);
    }

    public DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity) {
        this(artist, title, stamp, requiresAudioIdentity, 0);
    }

    public DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity,
                          long currentIntervalDeadline) {
        this(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline, "", "", "", "", false);
    }

    private DiscoveryTrack(String artist, String title, long stamp, boolean requiresAudioIdentity,
                           long currentIntervalDeadline, String album, String artworkUrl,
                           String showName, String hostName, boolean authoritativeNowPlaying) {
        this.artist = artist == null ? "" : artist.trim();
        this.title = title == null ? "" : title.trim();
        this.album = album == null ? "" : album.trim();
        this.artworkUrl = artworkUrl == null ? "" : artworkUrl;
        this.showName = showName == null ? "" : showName.trim();
        this.hostName = hostName == null ? "" : hostName.trim();
        this.authoritativeNowPlaying = authoritativeNowPlaying;
        this.stamp = stamp;
        this.requiresAudioIdentity = requiresAudioIdentity;
        this.currentIntervalDeadline = currentIntervalDeadline;
    }

    public DiscoveryTrack withAlbum(String album, String artworkUrl) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                album, artworkUrl, showName, hostName, authoritativeNowPlaying);
    }

    public DiscoveryTrack withShowInfo(String showName, String hostName) {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                album, artworkUrl, showName, hostName, authoritativeNowPlaying);
    }

    public DiscoveryTrack withAuthoritativeNowPlaying() {
        return new DiscoveryTrack(artist, title, stamp, requiresAudioIdentity, currentIntervalDeadline,
                album, artworkUrl, showName, hostName, true);
    }

    public TrackFreshness freshnessAt(long now) {
        if (currentIntervalDeadline > 0) {
            return stamp > 0 && stamp <= now + 30_000L && now <= currentIntervalDeadline
                    ? TrackFreshness.RECENT : TrackFreshness.STALE;
        }
        if (stamp <= 0) return TrackFreshness.UNKNOWN;
        long age = now - stamp;
        if (age < -30_000L || age > MAX_AGE_MS) return TrackFreshness.STALE;
        return TrackFreshness.RECENT;
    }

    public boolean fresh(long now) {
        return !title.isEmpty() && !title.equalsIgnoreCase("null") && !title.equalsIgnoreCase("undefined")
                && title.indexOf('\n') < 0 && title.indexOf('\r') < 0
                && artist.indexOf('\n') < 0 && artist.indexOf('\r') < 0
                && title.length() <= 1024 && artist.length() <= 1024
                && (stamp == 0 || freshnessAt(now) == TrackFreshness.RECENT);
    }
}
