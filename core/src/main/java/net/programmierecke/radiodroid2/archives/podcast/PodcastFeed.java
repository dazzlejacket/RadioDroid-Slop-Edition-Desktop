package net.programmierecke.radiodroid2.archives.podcast;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * The RSS podcasts of the archive directory.
 *
 * <p>These feeds are real podcast episodes: they have dates, authors,
 * descriptions, finite audio and artwork, but they are not full recordings of
 * the broadcast day. The parser reads exactly what the feed says and leaves
 * absent artwork, authors and durations absent.</p>
 */
public final class PodcastFeed {

    /** One feed that the Archives screen offers. */
    public static final class Definition {
        public final String id;
        public final ArchiveSource source;
        public final String station;
        public final String title;
        public final String feedUrl;
        public final String detail;

        Definition(String id, ArchiveSource source, String station, String title,
                   String feedUrl, String detail) {
            this.id = id;
            this.source = source;
            this.station = station;
            this.title = title;
            this.feedUrl = feedUrl;
            this.detail = detail;
        }
    }

    private PodcastFeed() {
    }

    /** The podcast feeds whose addresses are publicly published by the stations. */
    public static List<Definition> definitions() {
        List<Definition> definitions = new ArrayList<>();
        definitions.add(new Definition("the-current-song-of-the-day", ArchiveSource.THE_CURRENT,
                "89.3 The Current", "Song of the Day",
                "https://feeds.publicradio.org/public_feeds/song-of-the-day",
                "Podcast episodes, not full broadcast recordings."));
        definitions.add(new Definition("the-current-rewind", ArchiveSource.THE_CURRENT,
                "89.3 The Current", "The Current Rewind",
                "https://feeds.publicradio.org/public_feeds/the-current-rewind/rss/rss.rss",
                "Music-documentary podcast episodes, not full broadcast recordings."));
        definitions.add(new Definition("the-current-wellness-wednesday", ArchiveSource.THE_CURRENT,
                "89.3 The Current", "Wellness Wednesday",
                "https://feeds.publicradio.org/public_feeds/wellness-wednesday/rss/rss.rss",
                "Archived podcast episodes, not full broadcast recordings."));
        definitions.add(new Definition("kvrx-podcast-network", ArchiveSource.KVRX,
                "KVRX 91.7", "KVRX Podcast Network",
                "https://anchor.fm/s/3fe96aa8/podcast/rss",
                "Interviews, live-session recordings and podcast episodes, not full broadcast recordings."));
        return definitions;
    }

    /** The feed with that directory id, or {@code null}. */
    public static Definition byId(String id) {
        for (Definition definition : definitions()) {
            if (definition.id.equals(id)) {
                return definition;
            }
        }
        return null;
    }

    /** Parses the episodes of one feed. */
    public static List<ArchiveEpisode> parse(String xml, Definition definition) {
        List<ArchiveEpisode> episodes = new ArrayList<>();
        if (xml == null || xml.isEmpty() || definition == null) {
            return episodes;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            } catch (Exception ignored) {
            }
            try {
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            } catch (Exception ignored) {
            }
            try {
                factory.setXIncludeAware(false);
            } catch (Exception ignored) {
            }
            try {
                factory.setExpandEntityReferences(false);
            } catch (Exception ignored) {
            }
            Document document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            NodeList channels = document.getElementsByTagName("channel");
            if (channels.getLength() == 0) {
                return episodes;
            }
            Element channel = (Element) channels.item(0);
            String channelArtwork = imageUrl(channel);
            for (Element item : children(channel, "item")) {
                String audioUrl = enclosureUrl(item);
                if (audioUrl.isEmpty()) {
                    continue;
                }
                String title = firstText(item, "title");
                if (title.isEmpty()) {
                    title = definition.title;
                }
                String link = firstText(item, "link");
                String guid = firstText(item, "guid");
                String key = !guid.isEmpty() ? guid : !link.isEmpty() ? link : audioUrl;
                String description = firstText(item, "description");
                if (description.isEmpty()) {
                    description = firstText(item, "summary");
                }
                if (description.isEmpty()) {
                    description = firstText(item, "encoded");
                }
                String author = firstText(item, "creator");
                if (author.isEmpty()) {
                    author = firstText(item, "author");
                }
                String artwork = imageUrl(item);
                if (artwork.isEmpty()) {
                    artwork = channelArtwork;
                }
                episodes.add(new ArchiveEpisode(
                        definition.id + ":" + key,
                        definition.source,
                        definition.station,
                        title.trim(),
                        emptyToNull(author),
                        emptyToNull(stripHtml(description)),
                        audioUrl,
                        emptyToNull(artwork),
                        durationSeconds(firstText(item, "duration")),
                        pubDateMs(firstText(item, "pubDate")),
                        0L,
                        emptyToNull(link),
                        false));
            }
        } catch (Exception ignored) {
            episodes.clear();
        }
        return episodes;
    }

    /** The audio enclosure of an episode, when it really is audio. */
    private static String enclosureUrl(Element item) {
        for (Element enclosure : children(item, "enclosure")) {
            String url = enclosure.getAttribute("url").trim();
            String type = enclosure.getAttribute("type").toLowerCase(Locale.US);
            if (!url.isEmpty() && (type.startsWith("audio/")
                    || url.contains(".mp3") || url.contains(".m4a") || url.contains(".aac"))) {
                return url;
            }
        }
        return "";
    }

    /** The artwork URL of a channel or item, including the iTunes image attribute. */
    private static String imageUrl(Element parent) {
        for (Element image : children(parent, "image")) {
            String href = image.getAttribute("href").trim();
            if (!href.isEmpty()) {
                return href;
            }
            String url = firstText(image, "url");
            if (!url.isEmpty()) {
                return url;
            }
        }
        return "";
    }

    /** Direct child elements whose local name matches, regardless of namespace. */
    private static List<Element> children(Element parent, String localName) {
        List<Element> matches = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            String local = node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
            int colon = local.indexOf(':');
            if (colon >= 0) {
                local = local.substring(colon + 1);
            }
            if (localName.equals(local)) {
                matches.add((Element) node);
            }
        }
        return matches;
    }

    /** The text of the first direct child with that local name. */
    private static String firstText(Element parent, String localName) {
        List<Element> matches = children(parent, localName);
        if (matches.isEmpty()) {
            return "";
        }
        return matches.get(0).getTextContent() != null ? matches.get(0).getTextContent().trim() : "";
    }

    /** The seconds of an iTunes duration, without inventing one when absent. */
    static long durationSeconds(String text) {
        if (text == null) {
            return 0L;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0L;
        }
        try {
            if (trimmed.contains(":")) {
                String[] pieces = trimmed.split(":");
                long seconds = 0L;
                for (String piece : pieces) {
                    seconds = seconds * 60L + (long) Double.parseDouble(piece.trim());
                }
                return seconds;
            }
            return (long) Double.parseDouble(trimmed);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** The publication moment of an RSS date, or zero when it cannot be read. */
    static long pubDateMs(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0L;
        }
        String trimmed = text.trim();
        String[] patterns = {
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss z",
                "dd MMM yyyy HH:mm:ss Z",
                "dd MMM yyyy HH:mm:ss z"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
                parser.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date date = parser.parse(trimmed);
                if (date != null) {
                    return date.getTime();
                }
            } catch (Exception ignored) {
            }
        }
        return 0L;
    }

    /** Turns the HTML of a podcast description into readable plain text. */
    static String stripHtml(String html) {
        if (html == null) {
            return "";
        }
        String text = html.replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p\\s*>", "\n\n")
                .replaceAll("(?s)<script.*?</script>", " ")
                .replaceAll("(?s)<style.*?</style>", " ")
                .replaceAll("(?s)<[^>]+>", " ");
        return unescapeHtml(text).replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll(" *\\n *", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    /** The common named and numeric entities of RSS/HTML text. */
    static String unescapeHtml(String text) {
        if (text == null) {
            return "";
        }
        String result = text;
        String[][] entities = {
                {"&nbsp;", " "}, {"&amp;", "&"}, {"&lt;", "<"}, {"&gt;", ">"},
                {"&quot;", "\""}, {"&apos;", "'"}, {"&#39;", "'"}, {"&#039;", "'"}
        };
        for (String[] entity : entities) {
            result = result.replace(entity[0], entity[1]);
        }
        StringBuilder out = new StringBuilder();
        int position = 0;
        while (position < result.length()) {
            int start = result.indexOf("&#", position);
            if (start < 0) {
                out.append(result, position, result.length());
                break;
            }
            out.append(result, position, start);
            int end = result.indexOf(';', start + 2);
            if (end < 0) {
                out.append(result, start, result.length());
                break;
            }
            String number = result.substring(start + 2, end);
            try {
                int code = number.startsWith("x") || number.startsWith("X")
                        ? Integer.parseInt(number.substring(1), 16)
                        : Integer.parseInt(number);
                out.append((char) code);
            } catch (Exception e) {
                out.append(result, start, end + 1);
            }
            position = end + 1;
        }
        return out.toString();
    }

    private static String emptyToNull(String text) {
        return text == null || text.trim().isEmpty() ? null : text.trim();
    }
}
