/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/discovery/MetadataXml.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * no Android framework dependency. Parsing rules are unchanged.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import java.io.StringReader;
import java.util.Locale;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/** Shared XML reader for station metadata responses. */
final class MetadataXml {
    private MetadataXml() { }

    static Element root(String body) throws Exception {
        String upper = body.toUpperCase(Locale.ROOT);
        if (upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY")) return null;
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setExpandEntityReferences(false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(body)))
                .getDocumentElement();
    }

    static String text(Element node, String key) {
        NodeList values = node.getElementsByTagName(key);
        return values.getLength() == 1 ? values.item(0).getTextContent().trim() : "";
    }
}
