/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/ExplicitArtist.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text that a source put into its own field of the artist.
 *
 * <p>The field of the artist does not always hold the name of an artist. The
 * SiriusXM channels of an artist use the field for other things too, and the
 * xmplaylist service copies those things into the field of the artist:</p>
 *
 * <ul>
 *   <li>the concert of the artist, for example {@code 5.21.10 New York, NY};</li>
 *   <li>the album that the song is on, for example {@code From "Born To Run"};</li>
 *   <li>the name of the artist in the form of a handle of a network,
 *       for example {@code @GratefulDead}.</li>
 * </ul>
 *
 * <p>Every one of them would end up as the name of the artist of the song, and
 * the song would be shown with the wrong artist. This class tells the shapes
 * apart, so that the normalisation can give every shape the right artist,
 * the right album and the right concert.</p>
 *
 * <p>The class is plain Java without any Android dependency, so the rules can
 * be tested in a unit test.</p>
 */
public final class ExplicitArtist {

    /**
     * The kind of text that the field of the artist held.
     */
    public enum Kind {

        /** The field was empty. */
        EMPTY,

        /** The field names the artist of the song. */
        ARTIST,

        /** The field announces the concert of the artist of the station. */
        CONCERT,

        /** The field names the album that the song is on. */
        ALBUM,

        /** The field holds a handle of a network, for example {@code @U2}. */
        HANDLE
    }

    /**
     * The name of the album, in the form {@code From "Born To Run"}.
     *
     * <p>The name of the album is in quotes, because the text of the field is
     * free text and the name of an album may contain everything. The quotes
     * are also what keeps a name of a band apart from an album: "From First
     * to Last" is a band and not the album "First to Last".</p>
     */
    private static final Pattern ALBUM_FROM_QUOTED =
            Pattern.compile("^from\\s+[\"“](.+)[\"”]$", Pattern.CASE_INSENSITIVE);

    /**
     * A handle of a network, for example {@code @GratefulDead}.
     */
    private static final Pattern HANDLE =
            Pattern.compile("^@([A-Za-z0-9._]+)$");

    private final Kind kind;
    private final String value;
    private final ConcertInfo concertInfo;

    private ExplicitArtist(@NotNull Kind kind, @NotNull String value,
                            @Nullable ConcertInfo concertInfo) {
        this.kind = kind;
        this.value = value;
        this.concertInfo = concertInfo;
    }

    /**
     * Reads the field of the artist.
     *
     * @param artistField the text that the source sent as the artist
     * @return what the text turned out to be, never {@code null}
     */
    @NotNull
    public static ExplicitArtist parse(@Nullable String artistField) {
        String text = artistField == null ? "" : artistField.trim();
        if (text.isEmpty()) {
            return new ExplicitArtist(Kind.EMPTY, "", null);
        }

        Matcher handle = HANDLE.matcher(text);
        if (handle.matches()) {
            // A handle never names a concert and never names an album, so it
            // is read first.
            return new ExplicitArtist(Kind.HANDLE, handle.group(1), null);
        }

        Matcher quotedAlbum = ALBUM_FROM_QUOTED.matcher(text);
        if (quotedAlbum.matches()) {
            return new ExplicitArtist(Kind.ALBUM, quotedAlbum.group(1).trim(), null);
        }

        ConcertInfo concert = ConcertInfo.parse(text);
        if (concert != null) {
            return new ExplicitArtist(Kind.CONCERT, concert.getFullText(), concert);
        }

        return new ExplicitArtist(Kind.ARTIST, text, null);
    }

    /**
     * Reads the field of the artist, when the station is known to belong to an
     * artist.
     *
     * <p>The shape of the text does not depend on the station, so the answer
     * is the same as the answer of the other method. The station is only
     * named here, because the caller has it at hand and it says how sure the
     * app is about the artist of the station.</p>
     *
     * @param artistField the text that the source sent as the artist
     * @param stationArtistKnown whether the station belongs to an artist
     * @return what the text turned out to be, never {@code null}
     */
    @NotNull
    public static ExplicitArtist parse(@Nullable String artistField, boolean stationArtistKnown) {
        return parse(artistField);
    }

    /**
     * What the field of the artist turned out to hold.
     */
    @NotNull
    public Kind getKind() {
        return kind;
    }

    /**
     * The name of the artist, the name of the album or the text of the handle,
     * depending on the kind.
     */
    @NotNull
    public String getValue() {
        return value;
    }

    /**
     * The concert, when the field held one.
     */
    @Nullable
    public ConcertInfo getConcertInfo() {
        return concertInfo;
    }

    /**
     * The name of the artist without the handle sign, for example
     * {@code GratefulDead} out of {@code @GratefulDead}.
     */
    @NotNull
    public String getHandleName() {
        return kind == Kind.HANDLE ? value : "";
    }

    /**
     * Whether the field held nothing that names an artist.
     */
    public boolean isEmpty() {
        return kind == Kind.EMPTY;
    }
}
