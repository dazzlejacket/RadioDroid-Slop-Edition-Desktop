/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/SecureNetPlaylistParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;
import okhttp3.HttpUrl;
import org.w3c.dom.Element;

/** Parses the exact WHSN station endpoint documented in the bundled registry. */
final class SecureNetPlaylistParser {
    private SecureNetPlaylistParser() { }

    static DiscoveryTrack parse(String body, HttpUrl stream) throws Exception {
        Element root = MetadataXml.root(body);
        if (root == null || !root.getTagName().equals("playlist")
                || !stream.encodedPath().equals("/" + MetadataXml.text(root, "stationCallSign"))
                || !MetadataXml.text(root, "programType").equals("PGM")
                || !MetadataXml.text(root, "mediaType").equals("AUD")) {
            return null;
        }
        String artist = ScrobbleTextCleaner.cleanArtist(MetadataXml.text(root, "artist"));
        String title = ScrobbleTextCleaner.cleanTitle(MetadataXml.text(root, "title"));
        String album = ScrobbleTextCleaner.cleanAlbum(MetadataXml.text(root, "album"));
        if (artist.isEmpty() || title.isEmpty() || "WHSN".equalsIgnoreCase(artist)
                || ScrobbleTextCleaner.isNonMusicRecord(title, artist, album)) {
            return null;
        }
        String stamp = MetadataXml.text(root, "programStartTS");
        SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        format.setLenient(false);
        ParsePosition position = new ParsePosition(0);
        Date started = format.parse(stamp, position);
        if (started == null || position.getIndex() != stamp.length()) return null;
        String cover = MetadataXml.text(root, "cover");
        return new DiscoveryTrack(artist, title, started.getTime())
                .withAlbum(album, cover.startsWith("https://") ? cover : "");
    }
}
