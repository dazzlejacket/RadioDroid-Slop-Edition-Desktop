/*
 * Ported from RadioDroid (radiodroid-modern) importing/PlsImportParser.java.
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads the stations out of a playlist in the PLS format of Shoutcast.
 *
 * <p>The format is a list of key and value pairs, one pair per line:</p>
 *
 * <pre>
 * [playlist]
 * NumberOfEntries=2
 * File1=http://example.com/stream1
 * Title1=Station One
 * Length1=-1
 * File2=http://example.com/stream2
 * Title2=Station Two
 * Length2=-1
 * </pre>
 *
 * <p>The rules that the reader follows:</p>
 *
 * <ul>
 * <li>The name of the key says what the value is. {@code File<n>} is the
 *     address of the station, {@code Title<n>} is its name and
 *     {@code Length<n>} is the length of the song in seconds.</li>
 * <li>The keys are not case sensitive. {@code file1} and {@code FILE1} are
 *     the same key.</li>
 * <li>The length is the length of the song, not the bitrate of the stream.
 *     It says nothing about the stream, so it is not used.</li>
 * <li>The number of the entries is only a hint. The entries that are really
 *     in the file win, because the number is often wrong.</li>
 * <li>The entries are read in the order of their number, not in the order
 *     they were written in.</li>
 * <li>An address that is relative is resolved against the address of the
 *     playlist, the same way the reader of the M3U format does it.</li>
 * <li>An entry without an address, or with an address that the app can not
 *     play, is left out of the import.</li>
 * </ul>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class PlsImportParser {

    private PlsImportParser() {
    }

    /**
     * Reads the stations out of a playlist in the PLS format.
     *
     * @param content the text of the playlist.
     * @param baseUrl the address the playlist came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of their number.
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
     * Reads the stations out of a playlist in the PLS format.
     *
     * @param reader  the reader of the playlist.
     * @param baseUrl the address the playlist came from, used to resolve the
     *                relative addresses. May be {@code null}.
     * @return the stations, in the order of their number.
     * @throws IOException when the playlist can not be read.
     */
    @NotNull
    public static List<ImportStation> parse(@NotNull Reader reader, @Nullable String baseUrl) throws IOException {
        // The map of the addresses is sorted by its key, so the entries are
        // read in the order of their number and not in the order they were
        // written in.
        Map<Integer, String> addresses = new TreeMap<>();
        Map<Integer, String> titles = new HashMap<>();

        BufferedReader bufferedReader = new BufferedReader(reader);
        String line;
        boolean sawSection = false;
        boolean insidePlaylist = false;

        while ((line = bufferedReader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            if (trimmed.startsWith("[")) {
                // The entries live in the section [playlist]. A file that
                // has no section at all is read leniently, because some
                // writers leave the header out.
                sawSection = true;
                insidePlaylist = trimmed.equalsIgnoreCase("[playlist]");
                continue;
            }

            if (sawSection && !insidePlaylist) {
                // The line belongs to another section, so it is not a
                // station of the playlist.
                continue;
            }

            int equals = trimmed.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = trimmed.substring(0, equals).trim().toLowerCase(Locale.US);
            String value = trimmed.substring(equals + 1).trim();

            if (key.startsWith("file")) {
                int number = numberOf(key, "file");
                if (number > 0) {
                    addresses.put(number, value);
                }
            } else if (key.startsWith("title")) {
                int number = numberOf(key, "title");
                if (number > 0) {
                    titles.put(number, value);
                }
            }
            // The length of an entry is the length of the song in seconds.
            // It says nothing about the bitrate, so it is left out.
        }

        List<ImportStation> stations = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : addresses.entrySet()) {
            String address = entry.getValue();
            if (address.isEmpty()) {
                // An entry without an address can not be played.
                continue;
            }
            String streamUrl = M3uImportParser.resolve(address, baseUrl);
            if (streamUrl.isEmpty()) {
                continue;
            }

            ImportStation station = new ImportStation();
            station.streamUrl = streamUrl;
            String title = titles.get(entry.getKey());
            station.name = title == null || title.isEmpty() ? nameFromUrl(streamUrl) : title;
            station.hls = M3uImportParser.isHlsUrl(streamUrl);
            if (!station.isUsable()) {
                // An address that the app does not know how to open can not
                // be played, so the station is left out of the import.
                continue;
            }
            station.ensureUuid();
            stations.add(station);
        }

        return stations;
    }

    /**
     * The name that is used when the playlist has none.
     *
     * <p>The rule is the one of {@code M3uImportParser.nameFromUrl}, which
     * is private there. The other parsers of this package use it as well, so
     * that a station without a name is called the same way in every
     * playlist format.</p>
     *
     * @param url the address of the stream.
     * @return the name of the file at the end of the address.
     */
    @NotNull
    static String nameFromUrl(@NotNull String url) {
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
     * Reads the number of an entry out of the name of its key.
     *
     * <p>The key of an entry is the name of the field and the number of the
     * entry, for example "file1" or "title12".</p>
     *
     * @param key    the name of the key, in lower case.
     * @param prefix the name of the field, for example "file".
     * @return the number of the entry, or -1 when the key has none.
     */
    private static int numberOf(@NotNull String key, @NotNull String prefix) {
        if (!key.startsWith(prefix)) {
            return -1;
        }
        int end = key.length();
        int start = end;
        while (start > prefix.length() && Character.isDigit(key.charAt(start - 1))) {
            start--;
        }
        if (start == end) {
            return -1;
        }
        try {
            return Integer.parseInt(key.substring(start, end));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
