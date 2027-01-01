package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;

/**
 * What a service told the app about the track that plays right now.
 *
 * <p>Every service that can name a track answers in the same way: with the
 * name of the artist, the name of the song, the time the service saw it, and
 * the stable number of the channel it belongs to. Optional album, radio show,
 * and DJ/host fields are kept strictly separate from song metadata.</p>
 */
public final class ProviderTrack {

    /** Where the track came from. */
    @NotNull
    public final MetadataSource source;

    /** The name of the artist, may be empty. */
    @NotNull
    public final String artist;

    /** The name of the song, may be empty. */
    @NotNull
    public final String title;

    /** The time the service saw the track, in milliseconds. */
    public final long timestampMillis;

    /** The stable number of the channel, may be empty. */
    @NotNull
    public final String channelId;

    /** The number of the channel, may be empty. */
    @NotNull
    public final String channelNumber;

    /** The album name, when reported by the provider. */
    @NotNull
    public final String album;

    /** The radio show / program name, kept strictly separate from song title. */
    @NotNull
    public final String showName;

    /** The DJ / host name, kept strictly separate from artist name. */
    @NotNull
    public final String hostName;

    public ProviderTrack(@NotNull MetadataSource source, String artist, String title,
                         long timestampMillis, String channelId, String channelNumber) {
        this(source, artist, title, timestampMillis, channelId, channelNumber, "", "", "");
    }

    public ProviderTrack(@NotNull MetadataSource source, String artist, String title,
                         long timestampMillis, String channelId, String channelNumber,
                         String album, String showName, String hostName) {
        this.source = source;
        this.artist = (artist == null) ? "" : artist.trim();
        this.title = (title == null) ? "" : title.trim();
        this.timestampMillis = timestampMillis;
        this.channelId = (channelId == null) ? "" : channelId.trim();
        this.channelNumber = (channelNumber == null) ? "" : channelNumber.trim();
        this.album = (album == null) ? "" : album.trim();
        this.showName = (showName == null) ? "" : showName.trim();
        this.hostName = (hostName == null) ? "" : hostName.trim();
    }

    public boolean isUsable() {
        return !title.isEmpty() || !artist.isEmpty();
    }
}
