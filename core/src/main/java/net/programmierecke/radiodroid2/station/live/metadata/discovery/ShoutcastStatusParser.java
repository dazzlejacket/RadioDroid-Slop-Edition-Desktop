/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/ShoutcastStatusParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import okhttp3.HttpUrl;

/** Unqualified /currentsong and /7.html cannot identify a mount and are never probed. */
final class ShoutcastStatusParser {
    private ShoutcastStatusParser() { }

    static DiscoveryTrack parse(String body, HttpUrl stream) throws Exception {
        Element root = MetadataXml.root(body);
        if (root == null) return null;
        if (!root.getTagName().equals("SHOUTCASTSERVER")) return null;
        NodeList streams = root.getElementsByTagName("STREAM");
        Element match = null;
        String sid = stream.queryParameter("sid");
        for (int i = 0; i < streams.getLength(); i++) {
            Element item = (Element) streams.item(i);
            if (MetadataXml.text(item, "STREAMPATH").equals(stream.encodedPath())
                    && (sid == null || sid.equals(item.getAttribute("id")))) {
                if (match != null) return null;
                match = item;
            }
        }
        if (match == null || !MetadataXml.text(match, "STREAMSTATUS").equals("1")) return null;
        // SHOUTcast statistics has no song timestamp. Display with UNKNOWN confidence only.
        return new DiscoveryTrack("", MetadataXml.text(match, "SONGTITLE"), 0);
    }

}
