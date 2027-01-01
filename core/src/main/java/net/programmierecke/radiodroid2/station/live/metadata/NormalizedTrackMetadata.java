package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The information about the track that is playing, in the shape that every
 * part of the app uses it.
 *
 * <p>The values are made once, when the metadata of the stream arrives, and
 * are then given to the media session, to the notification, to the screens and
 * to the scrobbler. That way all of them show the same song.</p>
 *
 * <p>The original text of the station is kept next to the values that were
 * found in it, so that nothing is lost and a problem can be looked at
 * afterwards.</p>
 */
public final class NormalizedTrackMetadata {

    private final String stationId;
    private final String stationName;
    private final String rawTitle;
    private final String rawArtist;
    private final String songTitle;
    private final String songArtist;
    private final String album;
    private final String showName;
    private final String hostName;
    private final MetadataSource source;
    private final long timestamp;
    private final String ruleId;
    private final String stationRuleId;
    private final NormalizationConfidence confidence;
    private final ConcertInfo concertInfo;
    private final long eventStamp;
    private final TrackFreshness freshness;
    private final String channelId;
    private final String channelNumber;

    private NormalizedTrackMetadata(@NotNull Builder builder) {
        this.stationId = orEmpty(builder.stationId);
        this.stationName = orEmpty(builder.stationName);
        this.rawTitle = orEmpty(builder.rawTitle);
        this.rawArtist = orEmpty(builder.rawArtist);
        this.songTitle = orEmpty(builder.songTitle);
        this.songArtist = orEmpty(builder.songArtist);
        // The album that the normalisation found is better than the album
        // that the caller brought in, because the caller only knows the name
        // of the station.
        this.album = orEmpty(builder.resolvedAlbum.isEmpty()
                ? builder.album
                : builder.resolvedAlbum);
        this.showName = orEmpty(builder.showName);
        this.hostName = orEmpty(builder.hostName);
        this.source = builder.source == null ? MetadataSource.NONE : builder.source;
        this.timestamp = builder.timestamp;
        this.ruleId = orEmpty(builder.ruleId);
        this.stationRuleId = orEmpty(builder.stationRuleId);
        this.confidence = builder.confidence == null
                ? NormalizationConfidence.NONE
                : builder.confidence;
        this.concertInfo = builder.concertInfo;
        this.eventStamp = builder.eventStamp;
        this.freshness = builder.freshness == null ? TrackFreshness.UNKNOWN : builder.freshness;
        this.channelId = orEmpty(builder.xmPlaylistChannelId);
        this.channelNumber = orEmpty(builder.channelNumber);
    }

    private NormalizedTrackMetadata(NormalizedTrackMetadata original, TrackFreshness freshness) {
        this.stationId = original.stationId;
        this.stationName = original.stationName;
        this.rawTitle = original.rawTitle;
        this.rawArtist = original.rawArtist;
        this.songTitle = original.songTitle;
        this.songArtist = original.songArtist;
        this.album = original.album;
        this.showName = original.showName;
        this.hostName = original.hostName;
        this.source = original.source;
        this.timestamp = original.timestamp;
        this.ruleId = original.ruleId;
        this.stationRuleId = original.stationRuleId;
        this.confidence = original.confidence;
        this.concertInfo = original.concertInfo;
        this.eventStamp = original.eventStamp;
        this.freshness = freshness;
        this.channelId = original.channelId;
        this.channelNumber = original.channelNumber;
    }

    public NormalizedTrackMetadata withFreshness(TrackFreshness freshness) {
        return new NormalizedTrackMetadata(this, freshness);
    }

    /**
     * The identifier of the station that is playing.
     */
    @NotNull
    public String getStationId() {
        return stationId;
    }

    /**
     * The name of the station that is playing. It is never mixed into the
     * title or into the artist of the song.
     */
    @NotNull
    public String getStationName() {
        return stationName;
    }

    /**
     * The title as the station sent it.
     */
    @NotNull
    public String getRawTitle() {
        return rawTitle;
    }

    /**
     * The artist as the station sent it. Empty when the station did not send
     * an artist of its own.
     */
    @NotNull
    public String getRawArtist() {
        return rawArtist;
    }

    /**
     * The name of the song.
     */
    @NotNull
    public String getSongTitle() {
        return songTitle;
    }

    /**
     * The artist of the song. Empty when the station did not name one.
     */
    @NotNull
    public String getSongArtist() {
        return songArtist;
    }

    /**
     * The album, when it is known.
     */
    @NotNull
    public String getAlbum() {
        return album;
    }

    /**
     * The radio show / program name, kept strictly separate from song title.
     */
    @NotNull
    public String getShowName() {
        return showName;
    }

    /**
     * The DJ / host name, kept strictly separate from song artist.
     */
    @NotNull
    public String getHostName() {
        return hostName;
    }

    /**
     * Where the information came from.
     */
    @NotNull
    public MetadataSource getSource() {
        return source;
    }

    /**
     * The time in milliseconds when the information was received.
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * The rule that found the title and the artist in the text of the
     * station.
     */
    @NotNull
    public String getRuleId() {
        return ruleId;
    }

    /**
     * The rule that removed the name of the station, empty when the name of
     * the station was not in the text.
     */
    @NotNull
    public String getStationRuleId() {
        return stationRuleId;
    }

    /**
     * How sure the normalisation is that the title and the artist were found.
     */
    @NotNull
    public NormalizationConfidence getConfidence() {
        return confidence;
    }

    /**
     * The concert of the artist, when the station announced one.
     */
    @Nullable
    public ConcertInfo getConcertInfo() {
        return concertInfo;
    }

    /**
     * The time the song was started, in milliseconds since the epoch.
     *
     * <p>The value is 0 when the source does not say when the song was
     * started. It is the part of the identity of a track that tells a song
     * that is played a second time from the first time.</p>
     */
    public long getEventStamp() {
        return eventStamp;
    }

    /**
     * How sure the app is that the track is the track that plays now.
     */
    @NotNull
    public TrackFreshness getFreshness() {
        return freshness;
    }

    /**
     * The identifier of the channel of the SiriusXM service that the station
     * was found to be, empty when the station was not found.
     */
    @NotNull
    public String getChannelId() {
        return channelId;
    }

    /**
     * The number of the channel of the SiriusXM service that the station was
     * found to be, empty when the station was not found.
     */
    @NotNull
    public String getChannelNumber() {
        return channelNumber;
    }

    /**
     * Whether the station was found at the SiriusXM service.
     *
     * <p>The name of the station is not part of it, so that the name of the
     * station does not leave the device in the diagnostics.</p>
     */
    public boolean isMappedToChannel() {
        return !channelId.isEmpty() || !channelNumber.isEmpty();
    }

    /**
     * A short text that says how the station was found, for the diagnostics.
     */
    @NotNull
    public String getMappingStatus() {
        if (channelId.isEmpty() && channelNumber.isEmpty()) {
            return "unmapped";
        }
        if (channelId.isEmpty()) {
            return "number:" + channelNumber;
        }
        if (channelNumber.isEmpty()) {
            return "id:" + channelId;
        }
        return "id:" + channelId + ",number:" + channelNumber;
    }

    /**
     * Whether a song is known. When it is not, the name of the station is
     * shown instead.
     */
    public boolean hasSong() {
        return !songTitle.isEmpty() || !songArtist.isEmpty();
    }

    /**
     * Whether this track's song tags may be published to the notification, MediaSession
     * (e.g. Pano Scrobbler), car head unit, history, and built-in scrobblers.
     *
     * <p>Fresh ({@link TrackFreshness#RECENT} or {@link TrackFreshness#VERIFIED}) records from
     * custom URLs and matched discovery providers (such as Spinitron, NPR Composer/Cadence, KEXP,
     * Live365) are published; stale or undated records are withheld.</p>
     */
    public boolean mayPublishSongTags() {
        if (source == MetadataSource.CUSTOM_URL || source == MetadataSource.DISCOVERY) {
            return freshness == TrackFreshness.RECENT || freshness == TrackFreshness.VERIFIED;
        }
        return !source.requiresVerificationToPublish()
                || freshness == TrackFreshness.VERIFIED;
    }

    public boolean shouldRecordEvent(boolean playing) {
        return playing && mayPublishSongTags() && !songTitle.isEmpty();
    }

    /**
     * The text that is shown as the title: the name of the song, and the name
     * of the station when no song is known.
     */
    @NotNull
    public String getDisplayTitle() {
        if (!songTitle.isEmpty()) {
            return songTitle;
        }
        if (!songArtist.isEmpty()) {
            return songArtist;
        }
        return stationName;
    }

    /**
     * The text that is shown under the title: the artist of the song.
     */
    @NotNull
    public String getDisplaySubtitle() {
        return songArtist;
    }

    /**
     * The text of the notification: the name of the song and the artist of
     * the song. They are only joined when there is no other way to show both.
     */
    @NotNull
    public String getTrackAndArtist() {
        if (songTitle.isEmpty()) {
            return songArtist.isEmpty() ? stationName : songArtist;
        }
        if (songArtist.isEmpty()) {
            return songTitle;
        }
        return songTitle + " - " + songArtist;
    }

    /**
     * The rules that were used, for the log.
     */
    @NotNull
    public String getRuleDescription() {
        if (stationRuleId.isEmpty()) {
            return ruleId;
        }
        return stationRuleId + "+" + ruleId;
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    /**
     * Collects the values of the metadata.
     */
    public static final class Builder {

        private String stationId = "";
        private String stationName = "";
        private String rawTitle = "";
        private String rawArtist = "";
        private String songTitle = "";
        private String songArtist = "";
        private String album = "";
        private String showName = "";
        private String hostName = "";
        private MetadataSource source = MetadataSource.NONE;
        private long timestamp;
        private String ruleId = "";
        private String stationRuleId = "";
        private NormalizationConfidence confidence = NormalizationConfidence.NONE;
        private ConcertInfo concertInfo;
        private List<String> separators;
        private String knownArtist = "";
        private String channelNumber = "";
        private String xmPlaylistChannelId = "";
        private String resolvedAlbum = "";
        private long eventStamp;
        private TrackFreshness freshness = TrackFreshness.UNKNOWN;

        /**
         * The album that the normalisation found in the text of the source.
         *
         * <p>It is better than the album that the caller brought in, because
         * the caller only knows the name of the station.</p>
         */
        Builder resolvedAlbum(@Nullable String value) {
            this.resolvedAlbum = orEmpty(value);
            return this;
        }

        /**
         * The time the song was started, in milliseconds since the epoch.
         *
         * <p>A value of 0 means that the source does not say when the song
         * was started. The value tells a song that is played a second time
         * from the first time.</p>
         */
        public Builder eventStamp(long value) {
            this.eventStamp = value;
            return this;
        }

        /**
         * How sure the app is that the track is the track that plays now.
         */
        public Builder freshness(@Nullable TrackFreshness value) {
            this.freshness = value == null ? TrackFreshness.UNKNOWN : value;
            return this;
        }

        /**
         * The separators that the user has chosen to split a title into an
         * artist and a song.
         */
        public Builder separators(@Nullable List<String> value) {
            this.separators = value;
            return this;
        }

        List<String> getSeparators() {
            return separators;
        }

        /**
         * The artist that is known from another source, for example from the
         * tags of the stream or from the xmplaylist service. It is used to
         * tell the artist from the song when the text of the station does not
         * say it.
         */
        public Builder knownArtist(@Nullable String value) {
            this.knownArtist = orEmpty(value);
            return this;
        }

        String getKnownArtist() {
            return knownArtist;
        }

        /**
         * The number of the SiriusXM channel of the station.
         */
        public Builder channelNumber(@Nullable String value) {
            this.channelNumber = orEmpty(value);
            return this;
        }

        String getChannelNumber() {
            return channelNumber;
        }

        /**
         * The identifier of the channel at the xmplaylist service. It is the
         * strongest sign of which channel a station is.
         */
        public Builder xmPlaylistChannelId(@Nullable String value) {
            this.xmPlaylistChannelId = orEmpty(value);
            return this;
        }

        String getXmPlaylistChannelId() {
            return xmPlaylistChannelId;
        }

        public Builder stationId(@Nullable String value) {
            this.stationId = orEmpty(value);
            return this;
        }

        public Builder stationName(@Nullable String value) {
            this.stationName = orEmpty(value);
            return this;
        }

        public Builder rawTitle(@Nullable String value) {
            this.rawTitle = orEmpty(value);
            return this;
        }

        public Builder rawArtist(@Nullable String value) {
            this.rawArtist = orEmpty(value);
            return this;
        }

        public Builder songTitle(@Nullable String value) {
            this.songTitle = orEmpty(value);
            return this;
        }

        public Builder songArtist(@Nullable String value) {
            this.songArtist = orEmpty(value);
            return this;
        }

        public Builder album(@Nullable String value) {
            this.album = orEmpty(value);
            return this;
        }

        public Builder showName(@Nullable String value) {
            this.showName = orEmpty(value);
            return this;
        }

        public Builder hostName(@Nullable String value) {
            this.hostName = orEmpty(value);
            return this;
        }

        public Builder source(@Nullable MetadataSource value) {
            this.source = value == null ? MetadataSource.NONE : value;
            return this;
        }

        public Builder timestamp(long value) {
            this.timestamp = value;
            return this;
        }

        public Builder ruleId(@Nullable String value) {
            this.ruleId = orEmpty(value);
            return this;
        }

        public Builder stationRuleId(@Nullable String value) {
            this.stationRuleId = orEmpty(value);
            return this;
        }

        public Builder confidence(@Nullable NormalizationConfidence value) {
            this.confidence = value;
            return this;
        }

        public Builder concertInfo(@Nullable ConcertInfo value) {
            this.concertInfo = value;
            return this;
        }

        public NormalizedTrackMetadata build() {
            return new NormalizedTrackMetadata(this);
        }

        String getStationId() {
            return stationId;
        }

        String getStationName() {
            return stationName;
        }

        String getRawTitle() {
            return rawTitle;
        }

        String getRawArtist() {
            return rawArtist;
        }

        String getAlbum() {
            return album;
        }

        String getShowName() {
            return showName;
        }

        String getHostName() {
            return hostName;
        }

        MetadataSource getSource() {
            return source;
        }

        long getTimestamp() {
            return timestamp;
        }

        long getEventStamp() {
            return eventStamp;
        }

        TrackFreshness getFreshness() {
            return freshness;
        }
    }
}
