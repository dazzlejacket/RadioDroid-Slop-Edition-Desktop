/*
 * Ported from RadioDroid (radiodroid-modern) importing/M3uImportParser.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the stations out of a playlist.
 *
 * <p>The parser understands the extended M3U format that the radio browser
 * and the common IPTV panels write:</p>
 *
 * <pre>
 * #EXTM3U
 * #EXTINF:-1 tvg-id="siriusxm.sxm.siriusone" tvg-name="Sirius One" tvg-logo="http://..." group-title="SiriusXM",Sirius One
 * http://example.com/stream
 * </pre>
 *
 * <p>The plain format, where only the address is given and the name is the
 * file name of the address, works as well. The variants of an HLS playlist
 * are left out, because the playlist itself is the station.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class M3uImportParser {

    private static final String EXTINF = "#EXTINF:";
    private static final String STREAM_INF = "#EXT-X-STREAM-INF:";
    private static final String EXTVLCOPT = "#EXTVLCOPT:";
    private static final String EXTGRP = "#EXTGRP:";
    private static final String KODIPROP = "#KODIPROP:";
    private static final String RADIOBROWSER_UUID = "#RADIOBROWSERUUID:";

    private M3uImportParser() {
    }

    /**
     * Reads the stations out of a playlist.
     *
     * @param content the text of the playlist.
     * @param baseUrl the address the playlist came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of the playlist.
     */
    @NotNull
    public static List<ImportStation> parse(@Nullable String content, @Nullable String baseUrl) {
        if (content == null) {
            return new ArrayList<>();
        }
        try {
            return parse(new StringReader(content), baseUrl);
        } catch (IOException e) {
            // A StringReader does not throw, so this cannot happen.
            return new ArrayList<>();
        }
    }

    /**
     * Reads the stations out of a playlist.
     *
     * @param reader  the reader of the playlist.
     * @param baseUrl the address the playlist came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of the playlist.
     */
    @NotNull
    public static List<ImportStation> parse(@NotNull Reader reader, @Nullable String baseUrl) throws IOException {
        List<ImportStation> stations = new ArrayList<>();

        BufferedReader bufferedReader = new BufferedReader(reader);
        String line;

        Map<String, String> attributes = new LinkedHashMap<>();
        String title = "";
        String group = "";
        String userAgent = "";
        String radioBrowserUuid = "";
        int duration = -1;
        boolean insideVariant = false;
        boolean entryStarted = false;
        ImportStation lastStation = null;

        while ((line = bufferedReader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            if (trimmed.startsWith(RADIOBROWSER_UUID)) {
                String uuid = trimmed.substring(RADIOBROWSER_UUID.length()).trim();
                if (!entryStarted && lastStation != null && lastStation.radioBrowserUuid.isEmpty()) {
                    // The line comes after the address of the entry, so it
                    // belongs to the entry that was just read.
                    lastStation.radioBrowserUuid = uuid;
                } else {
                    radioBrowserUuid = uuid;
                }
                continue;
            }

            if (trimmed.startsWith(STREAM_INF)) {
                // The variants of an HLS playlist are not stations of their
                // own, so the whole playlist is left out.
                insideVariant = true;
                attributes = new LinkedHashMap<>();
                title = "";
                group = "";
                userAgent = "";
                radioBrowserUuid = "";
                continue;
            }

            if (trimmed.startsWith(EXTINF)) {
                insideVariant = false;
                entryStarted = true;
                String rest = trimmed.substring(EXTINF.length());
                int comma = rest.indexOf(',');
                if (comma >= 0) {
                    duration = parseDuration(rest.substring(0, comma).trim());
                    title = rest.substring(comma + 1).trim();
                    attributes = parseAttributes(rest.substring(0, comma));
                } else {
                    duration = parseDuration(rest.trim());
                    title = "";
                    attributes = parseAttributes(rest);
                }
                continue;
            }

            if (trimmed.startsWith(EXTVLCOPT)) {
                String option = trimmed.substring(EXTVLCOPT.length()).trim();
                int equals = option.indexOf('=');
                if (equals > 0) {
                    String key = option.substring(0, equals).trim().toLowerCase(Locale.US);
                    String value = option.substring(equals + 1).trim();
                    if (key.endsWith("user-agent")) {
                        userAgent = value;
                    }
                }
                continue;
            }

            if (trimmed.startsWith(EXTGRP)) {
                group = trimmed.substring(EXTGRP.length()).trim();
                continue;
            }

            if (trimmed.startsWith(KODIPROP)) {
                String property = trimmed.substring(KODIPROP.length()).trim();
                int equals = property.indexOf('=');
                if (equals > 0) {
                    String key = property.substring(0, equals).trim().toLowerCase(Locale.US);
                    if (key.equals("inputstream.adaptive.stream_headers") || key.equals("inputstream.adaptive.manifest_headers")) {
                        // The headers are not used by the app.
                        continue;
                    }
                }
                continue;
            }

            if (trimmed.startsWith("#")) {
                // Any other comment is not interesting for the import.
                continue;
            }

            if (insideVariant) {
                continue;
            }

            String streamUrl = resolve(trimmed, baseUrl);
            if (streamUrl.isEmpty()) {
                continue;
            }

            ImportStation station = new ImportStation();
            station.streamUrl = streamUrl;
            station.name = title.isEmpty() ? nameFromUrl(streamUrl) : title;
            station.group = group.isEmpty() ? attribute(attributes, "group-title") : group;
            station.logoUrl = attribute(attributes, "tvg-logo");
            station.userAgent = userAgent;
            station.radioBrowserUuid = radioBrowserUuid;
            station.country = attribute(attributes, "tvg-country");
            station.language = attribute(attributes, "tvg-language");
            station.xmPlaylistChannelId = channelIdOf(attributes);
            station.xmPlaylistChannelNumber = channelNumberOf(attributes);
            station.hls = isHlsUrl(streamUrl);
            if (duration > 0) {
                station.bitrate = 0;
            }
            if (!station.isUsable()) {
                // A line that is not an address of a stream is not a station.
                // The other readers of a playlist leave such lines out as
                // well, so that the preview shows the stations and not the
                // words of the file.
                attributes = new LinkedHashMap<>();
                title = "";
                group = "";
                userAgent = "";
                radioBrowserUuid = "";
                entryStarted = false;
                continue;
            }
            station.ensureUuid();
            stations.add(station);
            lastStation = station;

            attributes = new LinkedHashMap<>();
            title = "";
            group = "";
            userAgent = "";
            radioBrowserUuid = "";
            entryStarted = false;
        }

        return stations;
    }

    /**
     * Reads the {@code key="value"} pairs out of the attribute part of an
     * {@code #EXTINF} line.
     *
     * @param attributePart the part before the comma.
     * @return the attributes, in the order they were written.
     */
    @NotNull
    public static Map<String, String> parseAttributes(@Nullable String attributePart) {
        Map<String, String> attributes = new LinkedHashMap<>();
        if (attributePart == null) {
            return attributes;
        }

        int index = 0;
        int length = attributePart.length();

        // The part starts with the length of the entry, which is not an
        // attribute. It is only skipped when a real attribute follows it.
        int firstSpace = attributePart.indexOf(' ');
        if (firstSpace > 0 && attributePart.indexOf('=') > firstSpace) {
            index = firstSpace + 1;
        }

        while (index < length) {
            // The key is everything up to the equals sign.
            int equals = attributePart.indexOf('=', index);
            if (equals < 0) {
                break;
            }
            String key = attributePart.substring(index, equals).trim().toLowerCase(Locale.US);
            index = equals + 1;

            String value;
            if (index < length && attributePart.charAt(index) == '"') {
                int end = attributePart.indexOf('"', index + 1);
                if (end < 0) {
                    end = length;
                }
                value = attributePart.substring(index + 1, end);
                index = end + 1;
            } else {
                int end = index;
                while (end < length && !Character.isWhitespace(attributePart.charAt(end))) {
                    end++;
                }
                value = attributePart.substring(index, end);
                index = end;
            }

            if (!key.isEmpty()) {
                attributes.put(key, value.trim());
            }

            // Skip the spaces up to the next attribute.
            while (index < length && Character.isWhitespace(attributePart.charAt(index))) {
                index++;
            }
        }

        return attributes;
    }

    /**
     * Reads an attribute of the entry.
     *
     * <p>The method exists because {@code Map.getOrDefault} needs a newer
     * Android than the app supports.</p>
     *
     * @param attributes the attributes of the entry.
     * @param name       the name of the attribute.
     * @return the value of the attribute, or an empty string.
     */
    @NotNull
    private static String attribute(@NotNull Map<String, String> attributes, @NotNull String name) {
        String value = attributes.get(name);
        return value == null ? "" : value;
    }

    /**
     * Reads the identifier of the channel at the xmplaylist service out of
     * the attributes of an entry.
     *
     * <p>The identifier is written in the {@code tvg-id} attribute. Some
     * playlists write it in an {@code x-siriusxm-id} or an
     * {@code xmplaylist-id} attribute instead. The identifier of a stream at
     * an Xtream Codes server is a different thing and is never read here.</p>
     *
     * @param attributes the attributes of the entry.
     * @return the identifier of the channel, or an empty string.
     */
    /**
     * Reads the number of the channel out of the attributes of an
     * entry.
     *
     * <p>The number belongs to the channel, for example "22" for
     * Pearl Jam Radio. It is not the identifier of a stream at the provider of
     * the station.</p>
     *
     * @param attributes the attributes of the entry.
     * @return the number of the channel, or an empty string.
     */
    @NotNull
    private static String channelNumberOf(@NotNull Map<String, String> attributes) {
        String number = attribute(attributes, "tvg-channel-number");
        if (number.isEmpty()) {
            number = attribute(attributes, "x-siriusxm-channel");
        }
        if (number.isEmpty()) {
            number = attribute(attributes, "xmplaylist-channel-number");
        }
        return number;
    }
    private static String channelIdOf(@NotNull Map<String, String> attributes) {
        String id = attribute(attributes, "tvg-id");
        if (id.isEmpty()) {
            id = attribute(attributes, "x-siriusxm-id");
        }
        if (id.isEmpty()) {
            id = attribute(attributes, "xmplaylist-id");
        }
        return id;
    }

    /**
     * Makes a relative address absolute.
     *
     * @param address the address as it was written.
     * @param baseUrl the address of the playlist, may be {@code null}.
     * @return the absolute address, or the address itself when it cannot be
     *         resolved.
     */
    @NotNull
    static String resolve(@NotNull String address, @Nullable String baseUrl) {
        String lower = address.toLowerCase(Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("rtsp://") || lower.startsWith("rtmp://")
                || lower.startsWith("udp://") || lower.startsWith("rtsp:/")) {
            return address;
        }

        if (baseUrl == null || baseUrl.isEmpty()) {
            return address;
        }

        try {
            java.net.URL base = new java.net.URL(baseUrl);
            java.net.URL resolved = new java.net.URL(base, address);
            return resolved.toString();
        } catch (java.net.MalformedURLException e) {
            return address;
        }
    }

    /**
     * The name that is used when the playlist has none.
     */
    @NotNull
    private static String nameFromUrl(@NotNull String url) {
        String withoutQuery = url;
        int question = withoutQuery.indexOf('?');
        if (question > 0) {
            withoutQuery = withoutQuery.substring(0, question);
        }
        int slash = withoutQuery.lastIndexOf('/');
        if (slash >= 0 && slash < withoutQuery.length() - 1) {
            return withoutQuery.substring(slash + 1);
        }
        return withoutQuery;
    }

    /**
     * Whether the address points at an HLS playlist.
     */
    public static boolean isHlsUrl(@NotNull String url) {
        String lower = url.toLowerCase(Locale.US);
        return lower.contains(".m3u8") || lower.contains("/hls/") || lower.contains("/playlist.m3u");
    }

    /**
     * Reads the length out of the part before the comma.
     */
    private static int parseDuration(@NotNull String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
