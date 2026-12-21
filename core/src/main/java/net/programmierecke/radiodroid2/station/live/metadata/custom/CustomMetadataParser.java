/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/custom/CustomMetadataParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.custom;

import java.io.StringReader;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;
import javax.xml.parsers.DocumentBuilderFactory;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

public final class CustomMetadataParser {
    public static final int MAX_FIELD_CHARS = 1024;
    public static final class Track {
        public final String artist;
        public final String title;

        public final String album, artwork;
        public final long timestamp;

        public Track(String artist, String title, String album, String artwork, long timestamp) {
            this.artist = artist;
            this.title = title;
            this.album = album;
            this.artwork = artwork;
            this.timestamp = timestamp;
        }
    }

    private CustomMetadataParser() {}

    public static Track parse(String body, StationMetadataConfig config) throws Exception {
        return parse(body, config, null);
    }

    public static Track parse(String body, StationMetadataConfig config, String contentType) throws Exception {
        if (body == null || body.length() > 256 * 1024) throw new IllegalArgumentException("Oversized metadata");
        validateContentType(contentType, config.format, body);
        String artist;
        String title;
        String album = "", artwork = "", time = "";
        switch (config.format) {
            case JSON:
                Object root = new JSONTokener(body).nextValue();
                artist = json(root, config.artist);
                title = json(root, config.title);
                album = json(root, config.album);
                artwork = json(root, config.artwork);
                time = json(root, config.timestamp);
                break;
            case XML:
                if (body.contains("<!DOCTYPE")) throw new SAXException("Document types are disabled");
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setExpandEntityReferences(false);
                try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); }
                catch (Exception ignored) { }
                try { factory.setFeature("http://xml.org/sax/features/external-general-entities", false); }
                catch (Exception ignored) { }
                try { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false); }
                catch (Exception ignored) { }
                javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
                builder.setEntityResolver((publicId, systemId) -> {
                    throw new SAXException("External entities are disabled");
                });
                builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
                Element element = builder.parse(new InputSource(new StringReader(body))).getDocumentElement();
                artist = xml(element, config.artist);
                title = xml(element, config.title);
                album = xml(element, config.album);
                artwork = xml(element, config.artwork);
                time = xml(element, config.timestamp);
                break;
            default:
                if (hasNamedGroups(config.title) || hasNamedGroups(config.artist)) {
                    String primary = hasNamedGroups(config.title) ? config.title : config.artist;
                    NamedPattern compiledPrimary = compileNamedPattern(primary);
                    Matcher matcher = compiledPrimary.pattern.matcher(body);
                    if (!matcher.find()) throw new IllegalArgumentException("Missing regex mapping");
                    title = namedGroup(compiledPrimary, matcher, "title");
                    artist = namedGroup(compiledPrimary, matcher, "artist");
                    if (artist.isEmpty() && hasNamedGroups(config.artist) && !config.artist.equals(primary)) {
                        NamedPattern compiledOther = compileNamedPattern(config.artist);
                        Matcher other = compiledOther.pattern.matcher(body);
                        if (other.find()) artist = namedGroup(compiledOther, other, "artist");
                    }
                } else if (config.artist.isEmpty()) {
                    artist = "";
                    title = body;
                } else {
                    int divider = body.indexOf(config.artist);
                    if (divider < 0) throw new IllegalArgumentException("Missing text separator");
                    String left = body.substring(0, divider);
                    String right = body.substring(divider + config.artist.length());
                    boolean artistFirst = !"1".equals(config.title);
                    artist = artistFirst ? left : right;
                    title = artistFirst ? right : left;
                }
        }
        title = clean(title);
        if (title.isEmpty()) throw new IllegalArgumentException("Missing title");
        long timestamp = 0;
        if (!config.timestamp.isEmpty()) {
            timestamp = parseTime(time);
            if (config.format != StationMetadataConfig.Format.TEXT && timestamp <= 0) {
                throw new IllegalArgumentException("Invalid song timestamp");
            }
        }
        String cleanedArtist = clean(ScrobbleTextCleaner.cleanArtist(artist));
        String cleanedTitle = clean(ScrobbleTextCleaner.cleanTitle(title));
        String cleanedAlbum = clean(ScrobbleTextCleaner.cleanAlbum(album));
        if (ScrobbleTextCleaner.isNonMusicRecord(cleanedTitle, cleanedArtist, cleanedAlbum)
                && config.format != StationMetadataConfig.Format.TEXT) {
            throw new IllegalArgumentException("Not a song");
        }
        return new Track(cleanedArtist, cleanedTitle, cleanedAlbum, artwork.trim(), timestamp);
    }

    private static boolean hasNamedGroups(String text) {
        return text != null && (text.contains("(?<title>") || text.contains("(?<artist>"));
    }

    /**
     * Named groups are compiled to numbered groups here. {@code Matcher.group(String)}
     * only exists from API 26, while the app supports API 23; the syntax stays the
     * same for the user and the logic stays plain Java.
     */
    private static final class NamedPattern {
        final Pattern pattern;
        final java.util.Map<String, Integer> indices;

        NamedPattern(Pattern pattern, java.util.Map<String, Integer> indices) {
            this.pattern = pattern;
            this.indices = indices;
        }
    }

    private static NamedPattern compileNamedPattern(String source) {
        StringBuilder numbered = new StringBuilder(source.length());
        java.util.Map<String, Integer> indices = new java.util.HashMap<>();
        int groupCount = 0;
        boolean inClass = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            if (current == '\\' && i + 1 < source.length()) {
                numbered.append(current).append(source.charAt(++i));
                continue;
            }
            if (inClass) {
                if (current == ']') inClass = false;
                numbered.append(current);
                continue;
            }
            if (current == '[') {
                inClass = true;
                numbered.append(current);
                continue;
            }
            if (current != '(') {
                numbered.append(current);
                continue;
            }
            if (i + 1 < source.length() && source.charAt(i + 1) == '?') {
                if (i + 3 < source.length() && source.charAt(i + 2) == '<'
                        && source.charAt(i + 3) != '=' && source.charAt(i + 3) != '!') {
                    int close = source.indexOf('>', i + 3);
                    if (close > i + 3) {
                        String name = source.substring(i + 3, close);
                        numbered.append('(');
                        indices.put(name, ++groupCount);
                        i = close;
                        continue;
                    }
                }
                numbered.append(current);
                continue;
            }
            groupCount++;
            numbered.append(current);
        }
        return new NamedPattern(Pattern.compile(numbered.toString(), Pattern.DOTALL), indices);
    }

    private static String namedGroup(NamedPattern compiled, Matcher matcher, String name) {
        Integer index = compiled.indices.get(name);
        if (index == null) return "";
        try {
            String value = matcher.group(index);
            return value == null ? "" : value;
        } catch (IllegalArgumentException | IllegalStateException missing) {
            return "";
        }
    }

    private static void validateContentType(String contentType, StationMetadataConfig.Format format,
                                            String body) {
        String mime = contentType == null ? "" : contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (mime.startsWith("image/") || mime.startsWith("audio/") || mime.startsWith("video/")
                || mime.equals("application/octet-stream") || mime.equals("application/zip")) {
            throw new IllegalArgumentException("Unsupported content type");
        }
        String trimmed = body.trim();
        if (format == StationMetadataConfig.Format.JSON && !mime.isEmpty()
                && !mime.contains("json") && !trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            throw new IllegalArgumentException("Unsupported content type");
        }
        if (format == StationMetadataConfig.Format.XML && !mime.isEmpty()
                && !mime.contains("xml") && !trimmed.startsWith("<")) {
            throw new IllegalArgumentException("Unsupported content type");
        }
    }

    private static long parseTime(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) return 0;
        if (text.matches("[0-9]{10}|[0-9]{13}")) {
            long number = Long.parseLong(text);
            return text.length() == 10 ? number * 1000L : number;
        }
        // The ISO-8601-with-offset formats of RadioDroid's directory timestamp
        // helper are kept here without pulling in the external discovery stack.
        for (String format : new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
                "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd HH:mm:ss.SSSXXX",
                "yyyy-MM-dd HH:mm:ssXXX", "dd/MMM/yyyy:HH:mm:ss Z"}) {
            SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            ParsePosition position = new ParsePosition(0);
            Date result = parser.parse(text, position);
            if (result != null && position.getIndex() == text.length()) return result.getTime();
        }
        for (String format : new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss"}) {
            SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            ParsePosition position = new ParsePosition(0);
            Date result = parser.parse(text, position);
            if (result != null && position.getIndex() == text.length()) return result.getTime();
        }
        return 0;
    }

    private static String json(Object value, String path) {
        if (path.isEmpty()) return "";
        String cleanPath = path.startsWith("$.") ? path.substring(2) : path;
        for (String part : cleanPath.split("\\.")) {
            if (value instanceof JSONObject) {
                value = ((JSONObject) value).opt(part);
            } else if (value instanceof JSONArray && part.matches("[0-9]{1,8}")) {
                value = ((JSONArray) value).opt(Integer.parseInt(part));
            } else {
                return "";
            }
        }
        return value instanceof String || value instanceof Number ? value.toString() : "";
    }

    private static String xml(Element root, String path) {
        if (path.isEmpty()) return "";
        String cleanPath = path.startsWith("/") ? path.substring(1) : path;
        Node current = root;
        for (String part : cleanPath.split("\\.")) {
            Node child = current.getFirstChild();
            while (child != null && (child.getNodeType() != Node.ELEMENT_NODE
                    || !localName(child).equals(part))) child = child.getNextSibling();
            if (child == null) return "";
            current = child;
        }
        return current.getTextContent();
    }

    private static String localName(Node node) {
        String name = node.getNodeName();
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static String clean(String value) {
        if (value == null) return "";
        String text = value.replaceAll("[\\p{Cntrl}]", " ").trim();
        return text.substring(0, Math.min(text.length(), MAX_FIELD_CHARS));
    }
}
