/*
 * Ported from RadioDroid (radiodroid-modern) importing/OpmlImportParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Reads the stations out of a playlist in the OPML format.
 *
 * <p>The format is used by the directories of podcasts. Every station is an
 * outline that holds the address of its stream:</p>
 *
 * <pre>
 * &lt;?xml version="1.0"?&gt;
 * &lt;opml version="1.0"&gt;
 *   &lt;body&gt;
 *     &lt;outline text="Group" title="Group"&gt;
 *       &lt;outline type="rss" text="Station One" title="Station One"
 *                xmlUrl="http://example.com/stream1" htmlUrl="http://example.com" /&gt;
 *     &lt;/outline&gt;
 *   &lt;/body&gt;
 * &lt;/opml&gt;
 * </pre>
 *
 * <p>The rules that the reader follows:</p>
 *
 * <ul>
 * <li>Every outline that holds an {@code xmlUrl} is a station. An outline
 *     without one is a group of stations.</li>
 * <li>The name of the station is the {@code title} of the outline, or its
 *     {@code text} when it has no title, or the name of the address when it
 *     has neither.</li>
 * <li>The group of the station is the {@code title} or the {@code text} of
 *     the outline that holds it. The outline of the station itself is never
 *     its own group.</li>
 * <li>The address of the stream is the {@code xmlUrl}. An address that is
 *     relative is resolved against the address of the playlist, the same way
 *     the reader of the M3U format does it.</li>
 * <li>An outline whose address the app can not play is left out of the
 *     import.</li>
 * </ul>
 *
 * <p>The format has no place for the page of the station - the attribute
 * {@code htmlUrl} of the outline is not read, because the station of the
 * import has no field for it. The logo of the station is read from the
 * attribute {@code image} and from the attribute {@code itunes:image}.</p>
 *
 * <p>A file that is not valid XML is not an OPML file. The import gets no
 * stations in that case, instead of an error that the user can not do
 * anything about.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class OpmlImportParser {

    private OpmlImportParser() {
    }

    /**
     * Reads the stations out of a playlist in the OPML format.
     *
     * @param content the text of the playlist.
     * @param baseUrl the address the playlist came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of the document.
     */
    @NotNull
    public static List<ImportStation> parse(@Nullable String content, @Nullable String baseUrl) {
        List<ImportStation> stations = new ArrayList<>();
        if (content == null || content.trim().isEmpty()) {
            return stations;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(new InputSource(new StringReader(content)));
            collect(document.getDocumentElement(), "", stations, baseUrl);
        } catch (Exception e) {
            // The text is not a valid XML document, so it is not an OPML
            // file. The import gets no stations instead of an error.
            return new ArrayList<>();
        }
        return stations;
    }

    /**
     * Reads the outlines of an element and of the elements below it.
     *
     * <p>The group of the stations is kept while the document is walked
     * down, so that the outline that holds a station is the group of that
     * station.</p>
     *
     * @param node     the element to walk through.
     * @param group    the group of the stations below the element.
     * @param stations the list the stations are added to.
     * @param baseUrl  the address the playlist came from.
     */
    private static void collect(@Nullable Node node, @NotNull String group,
                                @NotNull List<ImportStation> stations, @Nullable String baseUrl) {
        if (node == null) {
            return;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            String childGroup = group;
            if (child instanceof Element) {
                Element element = (Element) child;
                if ("outline".equalsIgnoreCase(element.getTagName())) {
                    ImportStation station = stationOf(element, group, baseUrl);
                    if (station != null) {
                        stations.add(station);
                    }
                    // The outline that holds stations is the group of the
                    // stations below it. The outline of a station is never
                    // its own group.
                    String ownName = ownName(element);
                    if (!ownName.isEmpty()) {
                        childGroup = ownName;
                    }
                }
            }
            collect(child, childGroup, stations, baseUrl);
        }
    }

    /**
     * Reads the station of an outline.
     *
     * @param element the outline of the station.
     * @param group   the group the station is in.
     * @param baseUrl the address the playlist came from.
     * @return the station, or {@code null} when the outline does not hold a
     *         station that the app can play.
     */
    @Nullable
    private static ImportStation stationOf(@NotNull Element element, @NotNull String group,
                                           @Nullable String baseUrl) {
        String address = attribute(element, "xmlurl");
        if (address.isEmpty()) {
            // The directory of the radio writes the address as "xmlurl", but
            // a file of another program may write it as "url".
            address = attribute(element, "url");
        }
        if (address.isEmpty()) {
            // An outline without an address is a group of stations.
            return null;
        }
        String streamUrl = M3uImportParser.resolve(address, baseUrl);
        if (streamUrl.isEmpty()) {
            return null;
        }

        ImportStation station = new ImportStation();
        station.streamUrl = streamUrl;
        String name = ownName(element);
        station.name = name.isEmpty() ? PlsImportParser.nameFromUrl(streamUrl) : name;
        station.group = group;
        station.logoUrl = attribute(element, "image");
        if (station.logoUrl.isEmpty()) {
            station.logoUrl = attribute(element, "itunes:image");
        }
        if (!station.isUsable()) {
            // An address that the app does not know how to open can not be
            // played, so the station is left out of the import.
            return null;
        }
        station.ensureUuid();
        return station;
    }

    /**
     * The name of an outline.
     *
     * <p>The title is the name of the outline. The text is used when the
     * outline has no title, because the text is what the directory shows
     * when the title is missing.</p>
     *
     * @param element the outline.
     * @return the name of the outline, or an empty string.
     */
    @NotNull
    private static String ownName(@NotNull Element element) {
        String title = attribute(element, "title");
        if (!title.isEmpty()) {
            return title;
        }
        return attribute(element, "text");
    }

    /**
     * Reads an attribute of an outline.
     *
     * <p>The name of an attribute is not written in the same way in every
     * document - the address of the stream is written as "xmlUrl" by some
     * writers and as "xmlurl" by others. The attributes of the element are
     * therefore compared without their case.</p>
     *
     * @param element the outline.
     * @param name    the name of the attribute.
     * @return the value of the attribute, or an empty string.
     */
    @NotNull
    private static String attribute(@NotNull Element element, @NotNull String name) {
        NamedNodeMap attributes = element.getAttributes();
        if (attributes == null) {
            return "";
        }
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            if (!attribute.getNodeName().equalsIgnoreCase(name)) {
                continue;
            }
            String value = attribute.getNodeValue();
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }
}
