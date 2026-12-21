/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/MetadataSource.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

/**
 * Where the information about the track that is playing came from.
 *
 * <p>The order of the values is the order of the preference of the app: a
 * fresh value of an external service for a channel that is mapped to it is
 * better than what the stream reports, and what the stream reports is better
 * than the name of the station.</p>
 *
 * <p>The values are written into the saved state of the player by their place
 * in this list, so a new value belongs at the end of the list and must never be
 * put in the middle of it.</p>
 */
public enum MetadataSource {

    /**
     * Nothing is known about the track. The name of the station is shown.
     */
    NONE(false),

    /**
     * The track was read from the title of the stream (ICY).
     */
    STREAM(false),

    /**
     * The track was read from the tags of the stream (ID3). The stream sent
     * the artist in its own field.
     */
    STREAM_ID3(false),

    /**
     * The track was looked up at the xmplaylist service, because the stream of
     * the channel does not report it.
     */
    XMPLAYLIST(true),

    /**
     * No track is known. The name of the station is shown instead, so that the
     * user sees something that belongs to the station that is playing.
     */
    STATION_FALLBACK(false),

    /**
     * The track was looked up at the StellarTunerLog service, because the
     * stream of the channel does not report it. The service needs a key that
     * belongs to the user.
     */
    STELLARTUNER(true),

    /** Exactly matched public stream status or a registered station API. */
    DISCOVERY(true),
    CUSTOM_URL(false),
    SRM(false);

    public boolean requiresVerificationToPublish() {
        return this == DISCOVERY || this == SRM;
    }

    private final boolean externalService;

    MetadataSource(boolean externalService) {
        this.externalService = externalService;
    }

    /**
     * Whether the track was looked up at a service outside of the stream.
     *
     * <p>The track of such a service was looked up, so the station did not send
     * it. The answer does not name the service, so that the app does not have
     * to know which service it was when it asks the question.</p>
     *
     * @return true when the track came from a service outside of the stream.
     */
    public boolean isExternalService() {
        return externalService;
    }
}
