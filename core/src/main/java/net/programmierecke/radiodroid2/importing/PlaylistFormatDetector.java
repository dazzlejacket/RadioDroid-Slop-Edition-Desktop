/*
 * Ported from RadioDroid (radiodroid-modern) importing/PlaylistFormatDetector.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains annotations;
 * Android storage/network glue is provided by the desktop core.
 */
package net.programmierecke.radiodroid2.importing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Finds out in which format a playlist of stations is written.
 *
 * <p>The import never asks the user for the format. The content of the file
 * is looked at instead, because the name of a file says nothing about its
 * content: a playlist that was downloaded is often called "playlist" or
 * "stations" and a file with the wrong extension is common.</p>
 *
 * <p>The rules are:</p>
 *
 * <ul>
 * <li>A line that starts with {@code #EXTM3U} is an M3U playlist.</li>
 * <li>A line that starts with {@code [playlist]} is a PLS playlist.</li>
 * <li>A text that starts with {@code <?xml} or with {@code <opml} and that
 *     holds an {@code <outline} element is an OPML document.</li>
 * <li>A text that starts with {@code [} or with {@code {} is JSON.</li>
 * <li>A text with a line that is the address of a stream is a plain M3U
 *     playlist, one without the {@code #EXTM3U} header.</li>
 * <li>Everything else is unknown.</li>
 * </ul>
 *
 * <p>PLS, OPML and JSON are looked for before the plain M3U, because a file
 * of one of those formats can hold lines that look like the address of a
 * stream - the {@code File1=} line of a PLS playlist holds one.</p>
 *
 * <p>The class has no Android dependency, so every rule can be checked in a
 * unit test.</p>
 */
public final class PlaylistFormatDetector {

    /** The byte order mark that some editors write at the start of a file. */
    private static final char BYTE_ORDER_MARK = '\uFEFF';

    private PlaylistFormatDetector() {
    }

    /**
     * Finds out in which format the playlist is written.
     *
     * @param content the text of the playlist, may be {@code null}.
     * @return the format of the playlist, {@link PlaylistFormat#UNKNOWN} when
     *         the content says nothing about it.
     */
    @NotNull
    public static PlaylistFormat detect(@Nullable String content) {
        return detect(content, null);
    }

    /**
     * Finds out in which format the playlist is written.
     *
     * <p>The name of the file is only used to break a tie: it is asked when
     * the content does not name a format at all. A content that names its
     * format is never overruled by the name of the file, because the name of
     * a file is often wrong and the content never lies about its own
     * format.</p>
     *
     * @param content      the text of the playlist, may be {@code null}.
     * @param fileNameHint the name of the file, may be {@code null}.
     * @return the format of the playlist, {@link PlaylistFormat#UNKNOWN} when
     *         neither the content nor the name of the file name a format.
     */
    @NotNull
    public static PlaylistFormat detect(@Nullable String content, @Nullable String fileNameHint) {
        PlaylistFormat format = detectByContent(content);
        if (format != PlaylistFormat.UNKNOWN) {
            return format;
        }
        PlaylistFormat byName = detectByFileName(fileNameHint);
        if (byName != PlaylistFormat.UNKNOWN) {
            return byName;
        }
        return PlaylistFormat.UNKNOWN;
    }

    /**
     * Finds out in which format the playlist is written by its name.
     *
     * <p>Only the extension of the name is looked at. The name itself says
     * nothing about the content.</p>
     *
     * @param fileName the name of the file, may be {@code null}.
     * @return the format of the name, {@link PlaylistFormat#UNKNOWN} when the
     *         extension is not one of the known ones.
     */
    @NotNull
    public static PlaylistFormat detectByFileName(@Nullable String fileName) {
        if (fileName == null) {
            return PlaylistFormat.UNKNOWN;
        }
        String name = fileName.trim().toLowerCase(Locale.US);
        if (name.isEmpty()) {
            return PlaylistFormat.UNKNOWN;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return PlaylistFormat.UNKNOWN;
        }
        String extension = name.substring(dot + 1);
        if (extension.equals("m3u") || extension.equals("m3u8")) {
            return PlaylistFormat.M3U;
        }
        if (extension.equals("pls")) {
            return PlaylistFormat.PLS;
        }
        if (extension.equals("opml")) {
            return PlaylistFormat.OPML;
        }
        if (extension.equals("json")) {
            return PlaylistFormat.JSON;
        }
        return PlaylistFormat.UNKNOWN;
    }

    /**
     * Looks at the content of the playlist and finds its format.
     */
    @NotNull
    private static PlaylistFormat detectByContent(@Nullable String content) {
        if (content == null) {
            return PlaylistFormat.UNKNOWN;
        }
        String text = clean(content);
        if (text.isEmpty()) {
            return PlaylistFormat.UNKNOWN;
        }

        // The header of an M3U playlist names its format, so nothing else
        // has to be looked for.
        if (hasM3uHeader(text)) {
            return PlaylistFormat.M3U;
        }

        // The other formats are looked for before the plain M3U, because
        // their files can hold lines that look like the address of a stream.
        if (hasPlaylistSection(text)) {
            return PlaylistFormat.PLS;
        }
        if (isOpml(text)) {
            return PlaylistFormat.OPML;
        }
        if (isJson(text)) {
            return PlaylistFormat.JSON;
        }
        if (hasStreamAddress(text)) {
            return PlaylistFormat.M3U;
        }
        return PlaylistFormat.UNKNOWN;
    }

    /**
     * Whether the text holds the header of an M3U playlist.
     */
    private static boolean hasM3uHeader(@NotNull String text) {
        for (String line : lines(text)) {
            if (line.toLowerCase(Locale.US).startsWith("#extm3u")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the text holds the section of a PLS playlist.
     */
    private static boolean hasPlaylistSection(@NotNull String text) {
        for (String line : lines(text)) {
            if (line.toLowerCase(Locale.US).startsWith("[playlist]")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the text is an OPML document.
     *
     * <p>An OPML document is an XML text that starts with the declaration
     * of the XML or with the element of the outline list, and that holds at
     * least one outline. The outline is what makes it a list of stations - an
     * XML text without an outline is something else.</p>
     */
    private static boolean isOpml(@NotNull String text) {
        String lower = text.toLowerCase(Locale.US);
        boolean isOutlineList = lower.startsWith("<?xml") || lower.startsWith("<opml");
        return isOutlineList && lower.contains("<outline");
    }

    /**
     * Whether the text is JSON.
     */
    private static boolean isJson(@NotNull String text) {
        return text.startsWith("[") || text.startsWith("{");
    }

    /**
     * Whether the text holds the address of a stream.
     *
     * <p>This is the rule for the plain M3U playlist, one that has no
     * {@code #EXTM3U} header. A comment is not an address, so the lines that
     * start with a {@code #} are left out.</p>
     */
    private static boolean hasStreamAddress(@NotNull String text) {
        for (String line : lines(text)) {
            if (line.startsWith("#")) {
                continue;
            }
            String lower = line.toLowerCase(Locale.US);
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Splits the text into its lines and cleans them.
     */
    @NotNull
    private static String[] lines(@NotNull String text) {
        String[] raw = text.split("\r\n|\r|\n");
        String[] cleaned = new String[raw.length];
        for (int i = 0; i < raw.length; i++) {
            cleaned[i] = clean(raw[i]);
        }
        return cleaned;
    }

    /**
     * Removes the spaces around a text and the byte order mark at its
     * start.
     *
     * <p>Some editors write the byte order mark at the start of the file.
     * The parser of the app would see it as the first character of the first
     * line, so it is removed here.</p>
     */
    @NotNull
    private static String clean(@NotNull String text) {
        String cleaned = text.trim();
        if (!cleaned.isEmpty() && cleaned.charAt(0) == BYTE_ORDER_MARK) {
            cleaned = cleaned.substring(1).trim();
        }
        return cleaned;
    }
}
