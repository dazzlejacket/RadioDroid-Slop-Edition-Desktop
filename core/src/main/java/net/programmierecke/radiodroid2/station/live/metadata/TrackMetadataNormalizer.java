package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.station.live.TrackTitleSplitter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Turns the text that a station sends into the name of the song, the name of
 * the artist and the information about the concert.
 *
 * <p>This is the one place where that happens. The rules are tried in the
 * order that they are written down and the rule that was used is kept, so
 * that the log shows why a title looks the way it does.</p>
 *
 * <p>The rules never guess. When the text of the station is too ambiguous,
 * the original text is kept as the title and no artist is made up.</p>
 */
public final class TrackMetadataNormalizer {

    /**
     * The station sent nothing.
     */
    public static final String RULE_EMPTY = "empty";

    /**
     * The source sent the artist in its own field.
     */
    public static final String RULE_NON_MUSIC = "non_music";
    public static final String RULE_SHOW_NOT_SONG = "show_not_song";
    public static final String RULE_REVERSED_ICY_HYPHEN = "reversed_icy_hyphen";
    public static final String RULE_EXPLICIT_ARTIST = "explicit_artist";

    /**
     * The artist of the station is the artist of the song.
     */
    public static final String RULE_EXPLICIT_ARTIST_STATION = "explicit_artist_station";

    /**
     * The station announced a concert of its artist.
     */
    public static final String RULE_CONCERT_INFO = "concert_info";

    /**
     * The text in the field of the artist named the album of the song, for
     * example {@code From "Born To Run"}. The artist of the station is the
     * artist of the song.
     */
    public static final String RULE_EXPLICIT_ALBUM = "explicit_album";

    /**
     * The text in the field of the artist was a handle of a network, for
     * example {@code @GratefulDead}. The artist of the station is the artist
     * of the song.
     */
    public static final String RULE_EXPLICIT_HANDLE = "explicit_handle";

    /**
     * The text of the title was the concert of the artist of the station.
     */
    public static final String RULE_CONCERT_TITLE = "concert_title";

    /**
     * The station belongs to an artist and the text did not name one, so the
     * artist of the station is the artist of the song.
     */
    public static final String RULE_STATION_ARTIST = "station_artist";

    /**
     * The text of the title began with the concert of the artist of the
     * station, for example {@code 1992-12-16 Not Fade Away}.
     */
    public static final String RULE_CONCERT_DATE_PREFIX = "concert_date_prefix";

    /**
     * The text is "Song by Artist".
     */
    public static final String RULE_BY_ARTIST = "by_artist";

    /**
     * The text is "Artist - Song by Artist".
     */
    public static final String RULE_TRACK_BY_ARTIST = "track_by_artist";

    /**
     * The text is "Artist - Song".
     */
    public static final String RULE_ARTIST_TRACK_SEPARATOR = "artist_track_separator";

    /**
     * The text is "Song - album or concert - Artist" on the station of that
     * artist.
     */
    public static final String RULE_TRACK_CONTEXT_ARTIST = "track_context_artist";

    /**
     * The text is "Song - Artist" and the artist was known from another
     * source.
     */
    public static final String RULE_TRACK_ARTIST_SEPARATOR = "track_artist_separator";

    /**
     * The text could not be split. The whole text is the title.
     */
    public static final String RULE_UNSPLIT = "unsplit";

    /**
     * The name of the station was removed from the front of the text.
     */
    public static final String RULE_STATION_PREFIX = "station_prefix";

    /**
     * The name of the station was removed from the end of the text.
     */
    public static final String RULE_STATION_SUFFIX = "station_suffix";

    /**
     * The word that separates the song from the artist in the text
     * "Song by Artist". Only the small letter is used, because a big "By" in
     * the middle of a title belongs to the title.
     */
    private static final String BY = " by ";

    /**
     * The words that are not the name of an artist. They are the words that
     * follow the "by" in a text like "Stand by Me".
     */
    private static final List<String> NOT_ARTISTS = Collections.unmodifiableList(Arrays.asList(
            "me", "my", "mine", "you", "your", "yours", "it", "its", "him", "his", "her",
            "hers", "them", "they", "we", "us", "our", "ours", "this", "that", "these",
            "those", "the", "a", "an", "and", "or", "but", "so", "if", "then", "now",
            "here", "there", "way", "time", "times", "night", "day", "days", "love",
            "all", "no", "not", "never", "always", "still", "again", "back", "out",
            "over", "under", "alone", "together", "forever", "who", "what", "when",
            "where", "why", "how"));

    /**
     * The words at the end of the name of a station that say something about
     * the quality of the stream and not about the station itself.
     */
    private static final List<String> QUALITY_WORDS = Collections.unmodifiableList(Arrays.asList(
            "hd", "fm", "am", "tv", "aac", "mp3", "stereo", "mono", "live", "radio"));

    private TrackMetadataNormalizer() {
    }

    /**
     * Makes the metadata of the track that is playing.
     *
     * @param input the values that are known about the track
     * @return the metadata in the shape that the whole app uses
     */
    @NotNull
    public static NormalizedTrackMetadata normalize(@NotNull NormalizedTrackMetadata.Builder input) {
        return new Normalizer(input).run();
    }

    /**
     * The work of the normalisation.
     */
    public static String scrobbleTitle(NormalizedTrackMetadata track) {
        return track.getSource() == MetadataSource.SRM || track.getConcertInfo() != null
                ? track.getSongTitle()
                : ScrobbleTextCleaner.cleanTitle(AlbumMatch.cleanTitle(track.getSongTitle()));
    }

    private static final class Normalizer {
        private static final java.util.regex.Pattern NON_MUSIC = java.util.regex.Pattern.compile(
                "(?i)^(?:\\[|\\()?\\s*(?:ad break|commercial break|commercials|station id|"
                        + "station identification|sponsor message|advertisement|airbreak)"
                        + "(?:\\s*(?:[-:–—]\\s*.*|[\\])]))?$");

        private final NormalizedTrackMetadata.Builder input;
        private final String stationId;
        private final String stationName;
        private final String rawTitle;
        private final String rawArtist;
        private final String album;
        private final String showName;
        private final String hostName;
        private final MetadataSource source;
        private final long timestamp;
        private final List<String> separators;
        private final String knownArtist;
        private final StationArtistIdentity identity;

        Normalizer(@NotNull NormalizedTrackMetadata.Builder input) {
            this.input = input;
            this.stationId = orEmpty(input.getStationId());
            this.stationName = orEmpty(input.getStationName());
            // A service may write the name in quotes, in entities or in the
            // wrong encoding. The name is read back here, so that the text of
            // the stream and the text of a service can be compared and so
            // that the user reads a name and not the way it was written.
            this.rawTitle = SongIdentity.clean(orEmpty(input.getRawTitle()));
            this.rawArtist = SongIdentity.clean(orEmpty(input.getRawArtist()));
            this.album = orEmpty(input.getAlbum());
            this.showName = orEmpty(input.getShowName());
            this.hostName = orEmpty(input.getHostName());
            this.source = input.getSource();
            this.timestamp = input.getTimestamp();
            this.separators = separatorsOf(input);
            this.knownArtist = orEmpty(input.getKnownArtist());
            this.identity = StationArtistIdentity.Registry.find(
                    input.getXmPlaylistChannelId(),
                    input.getChannelNumber(),
                    stationName);
        }

        @NotNull
        NormalizedTrackMetadata run() {
            if (source != MetadataSource.SRM && (NON_MUSIC.matcher(rawTitle).matches()
                    || ScrobbleTextCleaner.isNonMusic(rawTitle))) {
                return build("", "", RULE_NON_MUSIC, "", NormalizationConfidence.NONE, null);
            }
            if (source != MetadataSource.SRM && !showName.isEmpty()
                    && ShowTitleGuard.isSameAsShowTitle(rawTitle, showName)) {
                return buildWithShow("", "", RULE_SHOW_NOT_SONG, "", NormalizationConfidence.NONE,
                        null, "", showName, hostName);
            }
            if (source != MetadataSource.SRM && source != MetadataSource.CUSTOM_URL) {
                ShowTitleGuard.ShowInfo detectedShow =
                        ShowTitleGuard.detectShowAnnouncement(rawTitle, rawArtist, stationName);
                if (detectedShow != null && !detectedShow.isEmpty()) {
                    return buildWithShow("", "", RULE_SHOW_NOT_SONG, "", NormalizationConfidence.NONE,
                            null, "",
                            detectedShow.showName.isEmpty() ? showName : detectedShow.showName,
                            detectedShow.hostName.isEmpty() ? hostName : detectedShow.hostName);
                }
            }
            if (source != MetadataSource.SRM && !stationName.isEmpty() && rawTitle.equalsIgnoreCase(stationName)
                    && (rawArtist.isEmpty() || rawArtist.equalsIgnoreCase(stationName))) {
                return build("", "", RULE_EMPTY, "", NormalizationConfidence.NONE, null);
            }
            if (source == MetadataSource.CUSTOM_URL || source == MetadataSource.SRM) {
                return build(rawTitle, rawArtist, RULE_EXPLICIT_ARTIST, "",
                        NormalizationConfidence.HIGH, null);
            }
            // The source sent the artist in its own field. That is the most
            // reliable text there is, so it is used as it is.
            if (!rawArtist.trim().isEmpty()) {
                return withExplicitArtist();
            }

            String work = TrackTitleSplitter.normalize(rawTitle);
            if (work.isEmpty()) {
                return build(work, "", RULE_EMPTY, "", NormalizationConfidence.NONE, null);
            }

            String stationRuleId = "";
            String stripped = removeStationPrefix(work);
            if (stripped != null) {
                work = stripped;
                stationRuleId = RULE_STATION_PREFIX;
            } else {
                stripped = removeStationSuffix(work);
                if (stripped != null) {
                    work = stripped;
                    stationRuleId = RULE_STATION_SUFFIX;
                }
            }

            Split split = findSeparator(work);

            // A channel of an artist writes the concert of the artist in front
            // of the name of the song, for example "1992-12-16 Not Fade Away".
            if (identity != null) {
                DatedTitle dated = concertBeforeTitle(work);
                if (dated != null) {
                    return build(dated.rest, identity.getArtist(), RULE_CONCERT_DATE_PREFIX,
                            stationRuleId, NormalizationConfidence.MEDIUM, dated.concert);
                }
            }

            // Artist-owned internet radio (such as Pearl Jam Ten Club Radio)
            // often writes "Song - album or venue/date - Artist" for both the
            // station's primary artist AND related/guest artists (e.g. Temple
            // of the Dog, Eddie Vedder, Mad Season).
            TrackContextArtist contextTrack = trailingStationArtist(work);
            if (contextTrack != null) {
                if (contextTrack.context.isEmpty()) {
                    return build(contextTrack.title, contextTrack.artist, RULE_TRACK_CONTEXT_ARTIST,
                            stationRuleId, NormalizationConfidence.HIGH, null);
                }
                ConcertInfo contextConcert = ConcertInfo.parseVenueThenDate(contextTrack.context);
                if (contextConcert != null) {
                    String title = appendConcert(contextTrack.title, contextConcert.getFullText());
                    return build(title, contextTrack.artist, RULE_TRACK_CONTEXT_ARTIST,
                            stationRuleId, NormalizationConfidence.HIGH, contextConcert);
                }
                return build(contextTrack.title, contextTrack.artist, RULE_TRACK_CONTEXT_ARTIST,
                        stationRuleId, NormalizationConfidence.HIGH, null, contextTrack.context);
            }

            // A station of an artist can announce the concert in the title.
            if (split != null) {
                ConcertInfo concert = ConcertInfo.parse(split.right);
                if (concert != null && identity != null && isConcertOfStationArtist(split.right)) {
                    String title = split.left + " (" + concert.getFullText() + ")";
                    return build(title, identity.getArtist(), RULE_CONCERT_INFO, stationRuleId,
                            NormalizationConfidence.HIGH, concert);
                }
            }

            // "Song by Artist" (including WFMU's '"Song" by Artist on Show on WFMU').
            ByArtist whole = byArtist(work);
            if (whole != null) {
                String extractedShow = showName.isEmpty()
                        ? ShowTitleGuard.extractWfmuShowFromIcy(work, stationName)
                        : showName;
                return buildWithShow(whole.title, whole.artist, RULE_BY_ARTIST, stationRuleId,
                        NormalizationConfidence.HIGH, null, "", extractedShow, hostName);
            }

            if (split == null) {
                // The Current (89.3 KCMP) sends reversed ICY metadata "Song-Artist"
                // with no spaces around the hyphen when used as an ICY fallback.
                if (net.programmierecke.radiodroid2.station.live.metadata.discovery
                        .TheCurrentPlaylistParser.isTheCurrentStation(stationName)) {
                    String[] reversed = net.programmierecke.radiodroid2.station.live.metadata.discovery
                            .TheCurrentPlaylistParser.parseReversedIcyTitle(work);
                    if (reversed != null) {
                        return build(reversed[0], reversed[1], RULE_REVERSED_ICY_HYPHEN,
                                stationRuleId, NormalizationConfidence.HIGH, null);
                    }
                }
                // Nothing separates the artist from the song. The text is the
                // title and no artist is made up. A station that belongs to
                // an artist knows the artist of the song, so that name is
                // used instead of an empty one.
                if (identity != null) {
                    return build(work, identity.getArtist(), RULE_STATION_ARTIST, stationRuleId,
                            NormalizationConfidence.MEDIUM, null);
                }
                return build(work, "", RULE_UNSPLIT, stationRuleId,
                        NormalizationConfidence.LOW, null);
            }

            ByArtist byRight = byArtist(split.right);
            ByArtist byLeft = byArtist(split.left);

            if (byRight != null && byLeft == null) {
                // "Artist - Song by Artist".
                return build(byRight.title, byRight.artist, RULE_TRACK_BY_ARTIST, stationRuleId,
                        NormalizationConfidence.HIGH, null);
            }

            if (byLeft != null && byRight == null) {
                // "Song by Artist - something". The something is dropped,
                // because the name of the artist is the stronger sign.
                return build(byLeft.title, byLeft.artist, RULE_BY_ARTIST, stationRuleId,
                        NormalizationConfidence.MEDIUM, null);
            }

            // "Song - Artist", when the artist is known from another source.
            if (!knownArtist.trim().isEmpty()
                    && sameText(split.right, knownArtist)
                    && !sameText(split.left, knownArtist)) {
                return build(split.left, split.right, RULE_TRACK_ARTIST_SEPARATOR, stationRuleId,
                        NormalizationConfidence.HIGH, null);
            }

            // "Artist - Song".
            if (TrackTitleSplitter.looksLikeArtist(split.left)) {
                // Reject station banner strings like "RADIO BOB - Livestream Hessen"
                // or "RADIO BOB - AC/DC Collection" where the left side is the station itself.
                if (isStationBannerArtist(split.left, stationName)) {
                    return build("", "", RULE_NON_MUSIC, stationRuleId,
                            NormalizationConfidence.NONE, null);
                }
                return build(split.right, dedupeRepeatedArtist(split.left), RULE_ARTIST_TRACK_SEPARATOR,
                        stationRuleId, NormalizationConfidence.MEDIUM, null);
            }

            // The text is ambiguous, so it is kept as it is.
            if (identity != null) {
                return build(work, identity.getArtist(), RULE_STATION_ARTIST, stationRuleId,
                        NormalizationConfidence.MEDIUM, null);
            }
            return build(work, "", RULE_UNSPLIT, stationRuleId,
                    NormalizationConfidence.NONE, null);
        }

        /**
         * The song and the album or concert context in front of a trailing
         * artist on a station of that artist.
         */
        private static final class TrackContextArtist {
            private final String title;
            private final String context;
            private final String artist;

            TrackContextArtist(@NotNull String title, @NotNull String context, @NotNull String artist) {
                this.title = title;
                this.context = context;
                this.artist = artist;
            }
        }

        /**
         * Reads {@code Song - context - Artist} and {@code Song - Artist} on
         * artist-owned internet radio stations (such as Pearl Jam Ten Club
         * Radio). Handles both the station's primary artist AND related/guest
         * artists (e.g. {@code Hunger Strike - Temple of the Dog - Temple of the Dog}
         * or {@code Say Hello 2 Heaven - Seattle, WA 11/13/90 - Temple of the Dog}).
         */
        @Nullable
        private TrackContextArtist trailingStationArtist(@NotNull String work) {
            if (identity == null) {
                return null;
            }
            for (String separator : separators) {
                if (separator.isEmpty()) {
                    continue;
                }
                int artistIndex = work.lastIndexOf(separator);
                if (artistIndex <= 0) {
                    continue;
                }
                String artist = TrackTitleSplitter.normalize(work.substring(artistIndex + separator.length()));
                String head = TrackTitleSplitter.normalize(work.substring(0, artistIndex));
                if (head.isEmpty() || artist.isEmpty()) {
                    continue;
                }
                boolean matchesStationArtist = sameText(artist, identity.getArtist());
                int contextIndex = head.indexOf(separator);
                if (contextIndex < 0) {
                    // 2-part "Song - Artist": only reverse when trailing name is the station's artist.
                    if (matchesStationArtist) {
                        return new TrackContextArtist(head, "", identity.getArtist());
                    }
                    continue;
                }
                if (contextIndex != head.lastIndexOf(separator)) {
                    // With two separators in front of the artist there is no
                    // delimiter that says whether a dash belongs to the title
                    // or to the venue. Leaving the text alone is safer than
                    // corrupting a legitimate title.
                    continue;
                }
                String title = TrackTitleSplitter.normalize(head.substring(0, contextIndex));
                String context = TrackTitleSplitter.normalize(head.substring(contextIndex + separator.length()));
                if (title.isEmpty() || context.isEmpty()) {
                    continue;
                }
                if (matchesStationArtist) {
                    return new TrackContextArtist(title, context, identity.getArtist());
                }
                // Related/guest artist on an artist-owned station (e.g. Temple of the Dog on Pearl Jam Ten Radio):
                // accept 3-part "Song - Context - GuestArtist" when trailing part looks like an artist.
                if (TrackTitleSplitter.looksLikeArtist(artist)) {
                    return new TrackContextArtist(title, context, artist);
                }
            }
            return null;
        }

        /**
         * Collapses duplicated comma-separated artist names sent by networks
         * such as Miled Music (e.g. {@code "Barbra Streisand, Barbra Streisand"}
         * -> {@code "Barbra Streisand"}).
         */
        @NotNull
        private static String dedupeRepeatedArtist(@NotNull String artist) {
            int comma = artist.indexOf(',');
            if (comma <= 0) {
                return artist;
            }
            String first = artist.substring(0, comma).trim();
            String rest = artist.substring(comma + 1).trim();
            if (!first.isEmpty() && first.equalsIgnoreCase(rest)) {
                return first;
            }
            return artist;
        }

        /**
         * Returns true when the left side of {@code "Artist - Title"} is just
         * the radio network/station brand itself (e.g. {@code "RADIO BOB"} on
         * {@code "RADIO BOB! AC/DC"}), preventing station banners from being
         * scrobbled as songs.
         */
        private static boolean isStationBannerArtist(@NotNull String candidateArtist,
                                                     @NotNull String stationName) {
            if (stationName.isEmpty()) {
                return false;
            }
            String normArtist = candidateArtist.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
            String normStation = stationName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
            if (normArtist.length() < 4 || normStation.isEmpty()) {
                return false;
            }
            return normArtist.equals(normStation)
                    || (normStation.startsWith(normArtist + " ") && normArtist.contains("radio"));
        }

        /**
         * The concert at the beginning of the text and the text behind it.
         */
        private static final class DatedTitle {
            private final ConcertInfo concert;
            private final String rest;

            DatedTitle(@NotNull ConcertInfo concert, @NotNull String rest) {
                this.concert = concert;
                this.rest = rest;
            }
        }

        /**
         * Reads a concert that stands in front of the name of the song.
         *
         * <p>The text behind the date is only read as the name of the song
         * when it cannot be the venue of the concert. A text with a comma in
         * it is a place, like "Miami, FL", and it stays in the title.</p>
         *
         * @param work the text of the station
         * @return the concert and the name of the song, or {@code null} when
         *         the text does not begin with a concert
         */
        @Nullable
        private DatedTitle concertBeforeTitle(@NotNull String work) {
            int length = ConcertInfo.datePrefixLength(work);
            if (length <= 0 || length >= work.length()) {
                return null;
            }
            String date = work.substring(0, length).trim();
            String rest = work.substring(length).trim();
            if (rest.isEmpty() || rest.contains(",")) {
                return null;
            }
            ConcertInfo concert = ConcertInfo.parse(date);
            if (concert == null || !concert.getVenueText().isEmpty()) {
                return null;
            }
            return new DatedTitle(concert, rest);
        }

        /**
         * The source sent the artist in its own field.
         *
         * <p>The field does not always hold the name of an artist. The
         * channels of SiriusXM put a concert, the name of an album or a
         * handle of a network into it, and the xmplaylist service copies
         * those texts over. Every one of them would become the name of the
         * artist of the song, so the shapes are told apart first.</p>
         */
        @NotNull
        private NormalizedTrackMetadata withExplicitArtist() {
            String artist = TrackTitleSplitter.normalize(rawArtist);
            String title = TrackTitleSplitter.normalize(rawTitle);

            ExplicitArtist explicit = ExplicitArtist.parse(artist, identity != null);
            String stationArtist = (identity == null) ? "" : identity.getArtist();

            // The title of a track can be the concert of the artist too, for
            // example "10.25.89 Miami, FL" on the channel of the Grateful
            // Dead.
            ConcertInfo titleConcert = null;
            if (identity != null && !title.isEmpty() && !sameText(title, stationArtist)) {
                titleConcert = ConcertInfo.parse(title);
            }

            if (explicit.getKind() == ExplicitArtist.Kind.CONCERT) {
                ConcertInfo concert = explicit.getConcertInfo();
                if (concert != null && identity != null && !sameText(artist, stationArtist)) {
                    // The concert is put into the title, so that the details of
                    // the concert are not lost, and the artist of the station
                    // takes the place of the concert in the field of the
                    // artist.
                    String withConcert = appendConcert(title, concert.getFullText());
                    return build(withConcert, stationArtist, RULE_CONCERT_INFO, "",
                            NormalizationConfidence.HIGH, concert);
                }
                // A station that does not belong to an artist is left alone.
                // The text of the field of the artist is then what the station
                // sent, and the app does not guess what it means.
            }

            if (explicit.getKind() == ExplicitArtist.Kind.ALBUM) {
                // The field names the album of the song and not the artist.
                // The artist of the station is the artist of the song.
                if (!stationArtist.isEmpty()) {
                    return build(title, stationArtist, RULE_EXPLICIT_ALBUM, "",
                            NormalizationConfidence.HIGH, titleConcert, explicit.getValue());
                }
                // The album is still better than a wrong artist, so the album
                // is kept and no artist is made up.
                return build(title, "", RULE_EXPLICIT_ALBUM, "",
                        NormalizationConfidence.MEDIUM, titleConcert, explicit.getValue());
            }

            if (explicit.getKind() == ExplicitArtist.Kind.HANDLE) {
                // The handle names the artist of the station.
                if (!stationArtist.isEmpty()) {
                    return build(title, stationArtist, RULE_EXPLICIT_HANDLE, "",
                            NormalizationConfidence.HIGH, titleConcert);
                }
                // The station is not known to be the station of an artist, but
                // the handle still names one, only without the sign.
                return build(title, explicit.getHandleName(), RULE_EXPLICIT_HANDLE, "",
                        NormalizationConfidence.MEDIUM, titleConcert);
            }

            if (identity != null && sameText(artist, stationArtist)) {
                // The station already sent the artist of the station.
                return build(title, artist, RULE_EXPLICIT_ARTIST_STATION, "",
                        NormalizationConfidence.HIGH, titleConcert);
            }

            return build(title, artist, RULE_EXPLICIT_ARTIST, "",
                    NormalizationConfidence.HIGH, titleConcert);
        }

        /**
         * Whether the text in the field of the artist is the concert of the
         * artist of the station. The text is not the artist of the station
         * itself, that would be a normal artist and not a concert.
         */
        private boolean isConcertOfStationArtist(@NotNull String text) {
            return identity != null && !sameText(text, identity.getArtist());
        }

        /**
         * Puts the concert into the title, but only once. The title of a
         * station that is refreshed must not grow a second pair of brackets.
         */
        @NotNull
        private static String appendConcert(@NotNull String title, @NotNull String concertText) {
            String bracket = "(" + concertText + ")";
            if (title.endsWith(bracket) || title.contains(bracket)) {
                return title;
            }
            if (title.isEmpty()) {
                return bracket;
            }
            return title + " " + bracket;
        }

        /**
         * Removes the name of the station from the front of the text.
         */
        @Nullable
        private String removeStationPrefix(@NotNull String work) {
            String name = TrackTitleSplitter.normalize(stationName);
            if (name.isEmpty() || name.length() >= work.length()) {
                return null;
            }
            if (!work.regionMatches(true, 0, name, 0, name.length())) {
                return null;
            }
            String rest = work.substring(name.length());
            for (String separator : separators) {
                if (!separator.isEmpty() && rest.startsWith(separator)) {
                    String out = TrackTitleSplitter.normalize(rest.substring(separator.length()));
                    return out.isEmpty() ? null : out;
                }
            }
            return null;
        }

        /**
         * Removes the name of the station from the end of the text.
         *
         * <p>Some stations put their name and the name of the provider behind
         * the title, for example {@code Classic Vinyl on walmradio.com}. The
         * name of the station is only removed when it is really there, so that
         * no part of the title is lost.</p>
         */
        @Nullable
        private String removeStationSuffix(@NotNull String work) {
            if (stationName.isEmpty()) {
                return null;
            }
            for (String base : stationBaseNames(stationName)) {
                for (String separator : separators) {
                    if (separator.isEmpty()) {
                        continue;
                    }
                    int index = work.lastIndexOf(separator);
                    if (index <= 0) {
                        continue;
                    }
                    String tail = work.substring(index + separator.length()).trim();
                    if (!tail.toLowerCase(Locale.ROOT)
                            .startsWith(base.toLowerCase(Locale.ROOT))) {
                        continue;
                    }
                    String rest = tail.substring(base.length()).trim();
                    if (!isProviderHint(rest)) {
                        continue;
                    }
                    String head = work.substring(0, index).trim();
                    if (!head.isEmpty()) {
                        return head;
                    }
                }
            }
            return null;
        }

        /**
         * The name of the station and the name of the station without the
         * words that say something about the quality of the stream.
         */
        @NotNull
        private static List<String> stationBaseNames(@NotNull String name) {
            List<String> names = new ArrayList<>();
            names.add(name);

            String base = name.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
            boolean changed = true;
            while (changed) {
                changed = false;
                String lower = base.toLowerCase(Locale.ROOT);
                for (String quality : QUALITY_WORDS) {
                    if (lower.endsWith(" " + quality)) {
                        base = base.substring(0, base.length() - quality.length() - 1).trim();
                        changed = true;
                        break;
                    }
                }
                if (!changed) {
                    String withoutFreq = base.replaceAll("\\s+\\d{2,4}(?:\\.\\d+)?$", "").trim();
                    if (!withoutFreq.isEmpty() && !withoutFreq.equals(base)) {
                        base = withoutFreq;
                        changed = true;
                    }
                }
            }
            if (!base.isEmpty() && !base.equals(name)) {
                names.add(base);
            }
            return names;
        }

        /**
         * Whether the text behind the name of the station names the provider
         * of the stream, for example {@code on walmradio.com}.
         */
        private static boolean isProviderHint(@NotNull String rest) {
            if (rest.isEmpty()) {
                // The name of the station stands at the end of the text.
                return true;
            }
            String lower = rest.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("on ")) {
                return false;
            }
            String host = rest.substring(3).trim();
            if (host.isEmpty() || host.contains(" ")) {
                return false;
            }
            return host.indexOf('.') > 0;
        }

        /**
         * Finds the separator that separates the artist from the song. The
         * separator must not make a number out of the part in front of it, so
         * that {@code 12. Song} is not read as an artist.
         */
        @Nullable
        private Split findSeparator(@NotNull String work) {
            for (String separator : separators) {
                if (separator.isEmpty()) {
                    continue;
                }
                int index = work.indexOf(separator);
                if (index < 0) {
                    continue;
                }
                String left = TrackTitleSplitter.normalize(work.substring(0, index));
                String right = TrackTitleSplitter.normalize(work.substring(index + separator.length()));
                if (left.isEmpty() || right.isEmpty()) {
                    continue;
                }
                if (!TrackTitleSplitter.looksLikeArtist(left)) {
                    continue;
                }
                return new Split(left, right);
            }
            return null;
        }

        /**
         * Reads a text of the form "Song by Artist" (including quoted titles
         * like {@code "Moments" by The Kinks on Surface Noise on WFMU}).
         *
         * <p>The reading is only done when the part behind the "by" can be the
         * name of an artist. A title like "Stand by Me" is not read, because
         * "Me" is not the name of an artist.</p>
         */
        @Nullable
        private ByArtist byArtist(@NotNull String part) {
            int index = part.indexOf(BY);
            if (index <= 0) {
                return null;
            }
            String left = stripOuterQuotes(part.substring(0, index).trim());
            String right = stripOuterQuotes(stripStationOnSuffix(
                    part.substring(index + BY.length()).trim(), stationName));
            if (left.isEmpty() || right.isEmpty()) {
                return null;
            }
            if (!looksLikeProperName(right)) {
                return null;
            }
            if (wordCount(left) < 2 && wordCount(right) < 2 && wordCount(part) < 3) {
                return null;
            }
            return new ByArtist(left, right);
        }

        /**
         * Strips balanced outer quotes around a title or artist (for example
         * {@code "Moments"} -> {@code Moments}) without altering titles that
         * contain multiple quoted segments like {@code "A" and "B"}.
         */
        @NotNull
        private static String stripOuterQuotes(@NotNull String text) {
            if (text.length() < 2) {
                return text;
            }
            char first = text.charAt(0);
            char last = text.charAt(text.length() - 1);
            boolean straight = first == '"' && last == '"';
            boolean curly = first == '\u201c' && last == '\u201d';
            if (!straight && !curly) {
                return text;
            }
            String inner = text.substring(1, text.length() - 1).trim();
            if (inner.isEmpty() || inner.indexOf('"') >= 0
                    || inner.indexOf('\u201c') >= 0 || inner.indexOf('\u201d') >= 0) {
                return text;
            }
            return inner;
        }

        /**
         * Strips trailing {@code on <Show> on <Station>} or {@code on <Station>}
         * suffixes from an artist string when the trailing name matches the
         * playing station (for example WFMU's
         * {@code The Kinks on Surface Noise on WFMU}).
         */
        @NotNull
        private static String stripStationOnSuffix(@NotNull String text, @NotNull String stationName) {
            if (text.isEmpty() || stationName.isEmpty()) {
                return text;
            }
            String lower = text.toLowerCase(Locale.ROOT);
            List<String> bases = new ArrayList<>(stationBaseNames(stationName));
            String firstToken = stationName.trim().split("\\s+")[0];
            if (firstToken.length() >= 3 && !bases.contains(firstToken)) {
                bases.add(firstToken);
            }
            for (String base : bases) {
                String suffix = " on " + base.toLowerCase(Locale.ROOT);
                if (lower.endsWith(suffix) && text.length() > suffix.length()) {
                    String withoutStation = text.substring(0, text.length() - suffix.length()).trim();
                    if (withoutStation.isEmpty()) {
                        return text;
                    }
                    int showOn = withoutStation.toLowerCase(Locale.ROOT).lastIndexOf(" on ");
                    if (showOn > 0) {
                        String beforeShow = withoutStation.substring(0, showOn).trim();
                        if (!beforeShow.isEmpty()) {
                            return beforeShow;
                        }
                    }
                    return withoutStation;
                }
            }
            return text;
        }

        /**
         * Whether the text can be the name of an artist. A name has a big
         * letter in it, and it is not one of the words that are used in an
         * ordinary sentence.
         */
        private static boolean looksLikeProperName(@NotNull String text) {
            boolean hasUpperCase = false;
            for (int i = 0; i < text.length(); i++) {
                if (Character.isUpperCase(text.charAt(i))) {
                    hasUpperCase = true;
                    break;
                }
            }
            if (!hasUpperCase) {
                return false;
            }
            return !NOT_ARTISTS.contains(text.toLowerCase(Locale.ROOT));
        }

        private static int wordCount(@NotNull String text) {
            int count = 0;
            for (String word : text.split("\\s+")) {
                if (!word.isEmpty()) {
                    count++;
                }
            }
            return count;
        }

        private static boolean sameText(@Nullable String one, @Nullable String two) {
            if (one == null || two == null) {
                return false;
            }
            return TrackTitleSplitter.normalize(one)
                    .equalsIgnoreCase(TrackTitleSplitter.normalize(two));
        }

        @NotNull
        private NormalizedTrackMetadata build(@NotNull String title,
                                              @NotNull String artist,
                                              @NotNull String ruleId,
                                              @NotNull String stationRuleId,
                                              @NotNull NormalizationConfidence confidence,
                                              @Nullable ConcertInfo concertInfo) {
            return build(title, artist, ruleId, stationRuleId, confidence, concertInfo, "");
        }

        /**
         * Makes the metadata of the track.
         *
         * @param title    the name of the song
         * @param artist   the name of the artist of the song
         * @param ruleId   the rule that found the title and the artist
         * @param stationRuleId the rule that removed the name of the station
         * @param confidence how sure the normalisation is
         * @param concertInfo the concert, when the station announced one
         * @param resolvedAlbum the album that was found in the text of the
         *                      source, empty when there is none
         */
        @NotNull
        private NormalizedTrackMetadata build(@NotNull String title,
                                              @NotNull String artist,
                                              @NotNull String ruleId,
                                              @NotNull String stationRuleId,
                                              @NotNull NormalizationConfidence confidence,
                                              @Nullable ConcertInfo concertInfo,
                                              @NotNull String resolvedAlbum) {
            return buildWithShow(title, artist, ruleId, stationRuleId, confidence,
                    concertInfo, resolvedAlbum, showName, hostName);
        }

        @NotNull
        private NormalizedTrackMetadata buildWithShow(@NotNull String title,
                                                      @NotNull String artist,
                                                      @NotNull String ruleId,
                                                      @NotNull String stationRuleId,
                                                      @NotNull NormalizationConfidence confidence,
                                                      @Nullable ConcertInfo concertInfo,
                                                      @NotNull String resolvedAlbum,
                                                      @NotNull String resolvedShowName,
                                                      @NotNull String resolvedHostName) {
            return input.stationId(stationId)
                    .stationName(stationName)
                    .rawTitle(rawTitle)
                    .rawArtist(rawArtist)
                    .album(album)
                    .resolvedAlbum(resolvedAlbum)
                    .showName(resolvedShowName)
                    .hostName(resolvedHostName)
                    .source(source)
                    .timestamp(timestamp)
                    .ruleId(ruleId)
                    .stationRuleId(stationRuleId)
                    .confidence(confidence)
                    .concertInfo(concertInfo)
                    .eventStamp(input.getEventStamp())
                    .freshness(input.getFreshness())
                    .songTitle(title)
                    .songArtist(artist)
                    .build();
        }
    }

    /**
     * The two parts of a text that was cut at a separator.
     */
    private static final class Split {
        private final String left;
        private final String right;

        Split(@NotNull String left, @NotNull String right) {
            this.left = left;
            this.right = right;
        }
    }

    /**
     * The two parts of a text of the form "Song by Artist".
     */
    private static final class ByArtist {
        private final String title;
        private final String artist;

        ByArtist(@NotNull String title, @NotNull String artist) {
            this.title = title;
            this.artist = artist;
        }
    }

    /**
     * The separators to use. When the user did not choose any, the default
     * ones are used.
     */
    @NotNull
    private static List<String> separatorsOf(@NotNull NormalizedTrackMetadata.Builder input) {
        List<String> separators = input.getSeparators();
        if (separators == null || separators.isEmpty()) {
            return TrackTitleSplitter.DEFAULT_SEPARATORS;
        }
        return separators;
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }
}
