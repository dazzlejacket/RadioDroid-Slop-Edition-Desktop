/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The stations and the genres that the Archives screen offers, with the way
 * of asking each one for its broadcasts.
 *
 * <p>The stations with an identifier prefix are covered by the recordings of
 * the Internet Archive: the prefix is the first part of the identifier of
 * every capture of that station, so a browse by date is a query by
 * prefix. The stations with their own archive name their own place.</p>
 */
public final class ArchiveDirectory {

    /** How the broadcasts of one entry are browsed. */
    public enum Kind {
        /** The archive of WFMU itself: shows, episodes, playlists. */
        WFMU,
        /** The streaming archive of KEXP: hours, DJs, programs, plays. */
        KEXP,
        /** The two-week rewind archive of KOOP. */
        KOOP,
        /** The two-week stream archive of WWOZ. */
        WWOZ,
        /** A podcast feed published by a station. */
        PODCAST,
        /** The captures of a station on the Internet Archive. */
        INTERNET_ARCHIVE_STATION,
        /** A free search over the Internet Archive. */
        INTERNET_ARCHIVE_SEARCH
    }

    /** One entry of the directory: a station, or a slice of the Internet Archive. */
    public static final class Entry {
        @NotNull
        public final String id;
        @NotNull
        public final Kind kind;
        @NotNull
        public final String name;
        @NotNull
        public final String detail;
        /** The identifier prefix (INTERNET_ARCHIVE_STATION) or the query (INTERNET_ARCHIVE_SEARCH). */
        @NotNull
        public final String query;

        public Entry(@NotNull String id, @NotNull Kind kind, @NotNull String name,
              @NotNull String detail, @NotNull String query) {
            this.id = id;
            this.kind = kind;
            this.name = name;
            this.detail = detail;
            this.query = query;
        }
    }

    private ArchiveDirectory() {
    }

    /** The stations of the Archives screen, in the order in which they stand. */
    @NotNull
    public static List<Entry> stations() {
        List<Entry> stations = new ArrayList<>();
        stations.add(new Entry("wfmu", Kind.WFMU, "WFMU",
                "The own show archive of the station: playlists, DJs, MP3 archives.", "wfmu"));
        stations.add(new Entry("kexp", Kind.KEXP, "KEXP 90.3",
                "The streaming archive of the last two weeks, with the playlist of every hour.", "kexp"));
        stations.add(new Entry("koop", Kind.KOOP, "KOOP 91.7",
                "Time-shifted broadcast recordings from the last two weeks; recent shows may still be completing.", "koop"));
        stations.add(new Entry("wwoz", Kind.WWOZ, "WWOZ 90.7",
                "Broadcast recordings from the station's two-week archive. Tracklists are not published here.", "wwoz"));
        stations.add(new Entry("the-current-song-of-the-day", Kind.PODCAST, "Song of the Day",
                "89.3 The Current: podcast episodes, not full broadcast recordings.", "the-current-song-of-the-day"));
        stations.add(new Entry("the-current-rewind", Kind.PODCAST, "The Current Rewind",
                "89.3 The Current: music-documentary podcast episodes, not full broadcast recordings.", "the-current-rewind"));
        stations.add(new Entry("the-current-wellness-wednesday", Kind.PODCAST, "Wellness Wednesday",
                "89.3 The Current: archived podcast episodes, not full broadcast recordings.", "the-current-wellness-wednesday"));
        stations.add(new Entry("kvrx-podcast-network", Kind.PODCAST, "KVRX Podcast Network",
                "KVRX 91.7: interviews, live-session recordings and podcast episodes, not full broadcast recordings.", "kvrx-podcast-network"));
        stations.add(new Entry("kalx", Kind.INTERNET_ARCHIVE_STATION, "KALX 90.7",
                "Berkeley: thousands of captured hours on the Internet Archive.",
                "identifier:(KALX_90_7_FM_*)"));
        stations.add(new Entry("wxyc", Kind.INTERNET_ARCHIVE_STATION, "WXYC 89.3",
                "Chapel Hill: captured hours on the Internet Archive.",
                "identifier:(WXYC_89_3_FM_*)"));
        stations.add(new Entry("wuvt", Kind.INTERNET_ARCHIVE_STATION, "WUVT 90.7",
                "Blacksburg: what the Internet Archive holds of the station.",
                "identifier:(WUVT_*)"));
        return stations;
    }

    /** The other ways into the Internet Archive, under the stations. */
    @NotNull
    public static List<Entry> collections() {
        List<Entry> collections = new ArrayList<>();
        collections.add(new Entry("ia-radio", Kind.INTERNET_ARCHIVE_SEARCH, "Radio recordings",
                "Every captured hour of every station.", "collection:(radio)"));
        collections.add(new Entry("ia-airchecks", Kind.INTERNET_ARCHIVE_SEARCH, "Airchecks",
                "Historical off-air recordings and jingles.", "aircheck AND collection:(radioprograms)"));
        collections.add(new Entry("ia-oldtimeradio", Kind.INTERNET_ARCHIVE_SEARCH, "Old time radio",
                "The radio dramas and the comedies of the thirties to the sixties.", "collection:(oldtimeradio)"));
        collections.add(new Entry("ia-etree", Kind.INTERNET_ARCHIVE_SEARCH, "Live concerts",
                "The Live Music Archive: concerts that allow taping.", "collection:(etree)"));
        return collections;
    }

    /** The entry with that id, or {@code null}. */
    @Nullable
    public static Entry byId(@NotNull String id) {
        List<Entry> all = new ArrayList<>(stations());
        all.addAll(collections());
        for (Entry entry : all) {
            if (entry.id.equals(id)) {
                return entry;
            }
        }
        return null;
    }

    /** The genres that the Archives screen offers for a browse. */
    @NotNull
    public static List<String> genres() {
        return Arrays.asList("Rock", "Jazz", "Blues", "Classical", "Hip Hop",
                "Country", "Electronic", "Folk", "Reggae", "Soul", "Punk",
                "Experimental", "Old Time Radio", "News");
    }

    /** The query that browses a genre inside the Internet Archive. */
    @NotNull
    public static String genreQuery(@NotNull String genre) {
        return "subject:(\"" + genre + "\") AND collection:(radioprograms)";
    }
}
