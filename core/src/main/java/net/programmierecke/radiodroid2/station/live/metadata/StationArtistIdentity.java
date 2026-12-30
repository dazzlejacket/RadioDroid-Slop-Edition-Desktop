/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/StationArtistIdentity.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The artist that belongs to a station.
 *
 * <p>A station of SiriusXM that belongs to an artist plays the songs of that
 * artist. The stations do not send the name of the artist, they send the
 * concert of the artist in the field of the artist. The mapping tells the app
 * which artist belongs to which station.</p>
 *
 * <p>The identity of the station is the identifier of the channel at the
 * xmplaylist service, because that one does not change when the station is
 * renamed. The number of the channel and the name of the station are the
 * fallbacks for the stations that are not mapped to a channel.</p>
 */
public final class StationArtistIdentity {

    private final String channelId;
    private final String channelNumber;
    private final String channelName;
    private final String artist;
    private final List<String> aliases;

    StationArtistIdentity(@NotNull String channelId,
                          @NotNull String channelNumber,
                          @NotNull String channelName,
                          @NotNull String artist,
                          @NotNull List<String> aliases) {
        this.channelId = channelId;
        this.channelNumber = channelNumber;
        this.channelName = channelName;
        this.artist = artist;
        this.aliases = Collections.unmodifiableList(new ArrayList<>(aliases));
    }

    /**
     * The identifier of the channel at the xmplaylist service. Empty when the
     * station is not a channel of that service.
     */
    @NotNull
    public String getChannelId() {
        return channelId;
    }

    /**
     * The number of the channel, for example {@code 22} for Pearl Jam Radio.
     * Empty when the station is not a channel of SiriusXM.
     */
    @NotNull
    public String getChannelNumber() {
        return channelNumber;
    }

    /**
     * The name of the channel at the xmplaylist service.
     */
    @NotNull
    public String getChannelName() {
        return channelName;
    }

    /**
     * The artist that plays on the station.
     */
    @NotNull
    public String getArtist() {
        return artist;
    }

    /**
     * The other names that the station is known by.
     */
    @NotNull
    public List<String> getAliases() {
        return aliases;
    }

    /**
     * Whether the name is the name of this station.
     */
    boolean matchesName(@Nullable String stationName) {
        if (stationName == null) {
            return false;
        }
        String needle = normalizeName(stationName);
        if (needle.isEmpty()) {
            return false;
        }
        if (needle.equals(normalizeName(channelName))) {
            return true;
        }
        for (String alias : aliases) {
            if (needle.equals(normalizeName(alias))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reduces a name to the letters and the digits in it, so that
     * {@code Pearl Jam Radio} and {@code pearljamradio} are the same name.
     */
    static String normalizeName(@Nullable String name) {
        if (name == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(name.length());
        String lower = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    @Override
    public String toString() {
        return channelName + " -> " + artist;
    }

    /**
     * The stations of SiriusXM that play the music of one artist.
     *
     * <p>The identifiers of the channels are the ones of the xmplaylist
     * service, they were read from the list of the channels on the 26th of
     * October 2026. A station that is not in this list is not changed.</p>
     *
     * <p>The list holds only the channels that belong to one act. A channel
     * that plays the music of many acts, such as a channel of a genre, is
     * deliberately not in it, because naming one act for it would be a
     * guess.</p>
     */
    public static final class Registry {

        private static final List<StationArtistIdentity> IDENTITIES =
                Collections.unmodifiableList(Arrays.asList(
                        new StationArtistIdentity(
                                "916d7bd2-33ad-2fac-5787-cc1865a499be", "4",
                                "Life with John Mayer", "John Mayer",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "dc5d3e2e-4729-7a6b-25f9-fe15dcc352d3", "12",
                                "The Kelly Clarkson Connection", "Kelly Clarkson",
                                Arrays.asList("Kelly Clarkson Connection")),
                        new StationArtistIdentity(
                                "20801778-3df2-d607-eab5-e03de0ca7815", "18",
                                "The Beatles Channel", "The Beatles",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "881c9b1f-e7fd-4637-b87a-0dd06f1831a5", "19",
                                "Bob Marley's Tuff Gong", "Bob Marley",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "727fa612-6e53-458e-720d-b662dc974e5d", "20",
                                "E Street Radio", "Bruce Springsteen",
                                Arrays.asList("E Street", "E-Street Radio")),
                        new StationArtistIdentity(
                                "cdc9bee8-9317-37fa-ec8e-464096670c60", "22",
                                "Pearl Jam Radio", "Pearl Jam",
                                Arrays.asList("Pearl Jam Radio HD", "Ten Club Radio",
                                        "Pearl Jam Ten Club Radio")),
                        new StationArtistIdentity(
                                "067801cb-bb3f-1707-dd21-d77e06bb27c0", "23",
                                "Grateful Dead", "Grateful Dead",
                                Arrays.asList("Grateful Dead Channel")),
                        new StationArtistIdentity(
                                "c636d008-7cb0-99eb-7fb7-7c489f862a26", "24",
                                "Radio Margaritaville", "Jimmy Buffett",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "0b5b5f60-dfcf-eba9-1dc6-ec3c909f4541", "29",
                                "Phish Radio", "Phish",
                                Arrays.asList("Phish Radio XM", "Phish Radio HD")),
                        new StationArtistIdentity(
                                "69e5185d-d218-8fbc-082f-6ea5a16ca4db", "30",
                                "Dave Matthews Band Radio", "Dave Matthews Band",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "60b0ea2e-dec7-1d4a-da2a-6de09f273fe7", "31",
                                "Tom Petty Radio", "Tom Petty",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "a4b7a4f7-af96-3ae6-53df-f78ff9ac9aab", "32",
                                "U2 X-Radio", "U2",
                                Arrays.asList("U2 X Radio", "U2 X-Radio SiriusXM")),
                        new StationArtistIdentity(
                                "fed8de31-8d51-8949-6c69-2035fb0485b0", "38",
                                "Ozzy's Boneyard", "Ozzy Osbourne",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "35b0a4e3-b63d-b68e-4c34-6462579a8721", "42",
                                "Maximum Metallica", "Metallica",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "988d25d1-db91-ee15-72e1-386c1972b8b0", "43",
                                "Rock The Bells Radio", "LL Cool J",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "2022dfab-580f-675f-6aad-00aad9c3be9b", "45",
                                "Shade 45", "Eminem",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "4a121e6f-9d04-d2bb-763f-2b9119a5d281", "505",
                                "Talking Heads Radio", "Talking Heads",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "f95497ef-39c0-66fd-5749-f6c7b6f768b9", "711",
                                "Petty's Buried Treasure", "Tom Petty",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "6d5e6d8a-dbc8-b328-72ef-cb5e2a62a3a0", "735",
                                "Steve Aoki's Remix Radio", "Steve Aoki",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "44a043a9-4ad8-4f24-fbef-866695c96c95", "736",
                                "A State of Armin", "Armin van Buuren",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "b7ef42fd-843b-8aa2-27ab-3723e312b978", "737",
                                "Experts Only Radio", "John Summit",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "ab42e288-7fde-7598-31fd-2ca6e09d7559", "738",
                                "One World Radio", "Armin van Buuren",
                                Collections.<String>emptyList()),
                        new StationArtistIdentity(
                                "38e112ec-cc49-1802-1062-f9a64518d19b", "757",
                                "The Tragically Hip Radio", "The Tragically Hip",
                                Collections.<String>emptyList())));

        /**
         * The words that describe the station and not the act behind it. A
         * name that carries one of these words at its end names the station
         * and not the act, so the word is read away from the name.
         */
        private static final List<String> GENERIC_STATION_WORDS = Collections.unmodifiableList(
                Arrays.asList("radio", "channel", "station", "fm", "am", "hd", "tv"));

        private Registry() {
        }

        /**
         * All the stations that are known to belong to an artist.
         */
        @NotNull
        public static List<StationArtistIdentity> all() {
            return IDENTITIES;
        }

        /**
         * The artist that belongs to a station.
         *
         * <p>The identifier of the channel is the strongest sign, then the
         * number of the channel, and the name of the station is the last
         * fallback. When the name of the station names the act itself, as in
         * {@code Pearl Jam Radio}, the act is only taken when the list knows
         * it, so that a channel of a genre never becomes an artist.</p>
         *
         * <p>The identifier of the channel is also the identifier that a
         * station carries when it comes from an import of SiriusXM, so the
         * identifier of the station needs no second key here.</p>
         *
         * @param channelId     the identifier of the channel at the xmplaylist
         *                      service, may be empty
         * @param channelNumber the number of the channel, may be empty
         * @param stationName   the name of the station, may be empty
         * @return the identity of the station, or {@code null} when the station
         *         does not belong to an artist
         */
        @Nullable
        public static StationArtistIdentity find(@Nullable String channelId,
                                                 @Nullable String channelNumber,
                                                 @Nullable String stationName) {
            String wantedId = trimToEmpty(channelId);
            if (!wantedId.isEmpty()) {
                for (StationArtistIdentity identity : IDENTITIES) {
                    if (identity.getChannelId().equalsIgnoreCase(wantedId)) {
                        return identity;
                    }
                }
            }

            String wantedNumber = trimToEmpty(channelNumber);
            if (!wantedNumber.isEmpty()) {
                for (StationArtistIdentity identity : IDENTITIES) {
                    if (identity.getChannelNumber().equals(wantedNumber)) {
                        return identity;
                    }
                }
            }

            for (StationArtistIdentity identity : IDENTITIES) {
                if (identity.matchesName(stationName)) {
                    return identity;
                }
            }

            // The name of the station names the act itself, for example
            // "Pearl Jam Radio". The act is only taken when the list knows it,
            // so that "Classic Rock Radio" stays without an artist.
            StationArtistIdentity derived = findByArtist(actNameOf(stationName));
            if (derived != null) {
                return derived;
            }

            return null;
        }

        /**
         * The act that the name of a station carries, for example
         * {@code Pearl Jam} out of {@code Pearl Jam Radio} or {@code Phish}
         * out of {@code Phish Radio HD}.
         *
         * <p>The words that describe the station and not the act behind it are
         * read away from the end of the name. A name that is made only of
         * those words carries no act at all.</p>
         *
         * @param stationName the name of the station
         * @return the name of the act, or {@code null} when the name carries
         *         none
         */
        @Nullable
        public static String actNameOf(@Nullable String stationName) {
            String name = stationName == null ? "" : stationName.trim();
            if (name.isEmpty()) {
                return null;
            }
            if (GENERIC_STATION_WORDS.contains(name.toLowerCase(Locale.ROOT))) {
                return null;
            }
            boolean changed = true;
            while (changed) {
                changed = false;
                for (String word : GENERIC_STATION_WORDS) {
                    int index = indexOfGenericWord(name, word);
                    if (index < 0) {
                        continue;
                    }
                    String head = name.substring(0, index).trim();
                    if (head.isEmpty()) {
                        continue;
                    }
                    name = head;
                    changed = true;
                }
            }
            return name.length() >= 2 ? name : null;
        }

        /**
         * Whether the name is the name of an act that a channel of the list
         * established.
         *
         * @param artist the name of the act
         * @return true when the list knows the act
         */
        public static boolean isKnownArtist(@Nullable String artist) {
            return findByArtist(artist) != null;
        }

        /**
         * The station of the act, when the list knows the act.
         */
        @Nullable
        private static StationArtistIdentity findByArtist(@Nullable String artist) {
            String wanted = normalizeName(artist);
            if (wanted.isEmpty()) {
                return null;
            }
            for (StationArtistIdentity identity : IDENTITIES) {
                if (normalizeName(identity.getArtist()).equals(wanted)) {
                    return identity;
                }
            }
            return null;
        }

        /**
         * The place where a word that describes the station stands in the
         * name, or -1 when the name does not carry the word.
         *
         * <p>The word has to stand behind a space and it must not be the
         * beginning of a longer word, so that "Radiohead" keeps its name and
         * "Pearl Jam Radio" does not.</p>
         */
        private static int indexOfGenericWord(@NotNull String name, @NotNull String word) {
            String lower = name.toLowerCase(Locale.ROOT);
            int index = lower.indexOf(word);
            while (index >= 0) {
                int end = index + word.length();
                boolean behindSpace = index > 0 && Character.isWhitespace(name.charAt(index - 1));
                boolean insideWord = end < name.length() && isWordChar(name.charAt(end));
                if (behindSpace && !insideWord) {
                    return index;
                }
                index = lower.indexOf(word, index + 1);
            }
            return -1;
        }

        private static boolean isWordChar(char c) {
            return Character.isLetterOrDigit(c) || c == '_';
        }

        private static String trimToEmpty(@Nullable String value) {
            return value == null ? "" : value.trim();
        }
    }
}
