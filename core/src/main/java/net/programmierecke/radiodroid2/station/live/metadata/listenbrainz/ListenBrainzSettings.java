package net.programmierecke.radiodroid2.station.live.metadata.listenbrainz;

/**
 * Desktop constants of the ListenBrainz integration. The actual settings are
 * persisted by the desktop AppStore; only the API base default is needed by
 * the ported API client.
 */
public final class ListenBrainzSettings {
    public static final String DEFAULT_API_BASE = "https://api.listenbrainz.org/1/";

    private ListenBrainzSettings() {
    }
}
