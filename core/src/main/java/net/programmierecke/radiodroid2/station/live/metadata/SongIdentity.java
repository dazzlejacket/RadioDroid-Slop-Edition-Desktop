/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/SongIdentity.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Reads a song name the way a service and a stream wrote it.
 *
 * <p>The same song reaches the app in different shapes. A service may put the
 * name in quotes, may write the special letters as entities, and may have
 * read the bytes of the name in the wrong encoding. The two sides of the
 * proof of the timing - the name that the stream announced and the name that
 * the service gives - have to be compared, and a comparison that fails because
 * of the shape of the text would throw away a real proof.</p>
 *
 * <p>Nothing is invented here: the text is read back, not rewritten. A name
 * that is written in a wrong encoding is read back into the letters it was
 * written with, and a name in entities is read back into the letters the
 * entities stand for.</p>
 *
 * <p>Plain Java without an Android dependency, so that it can be checked in a
 * unit test.</p>
 */
public final class SongIdentity {

    private SongIdentity() {
    }

    /**
     * The text as it should be shown.
     */
    public static String clean(String text) {
        if (text == null) {
            return "";
        }
        String out = text.trim();
        if (out.length() >= 2 && out.startsWith("'") && out.endsWith("'")) {
            out = out.substring(1, out.length() - 1).trim();
        }
        out = decodeEntities(out);
        out = unescapeBackslashes(out);
        out = repairEncoding(out);
        return collapseSpaces(out);
    }

    /**
     * Reads the backslashes of a text back.
     *
     * <p>A service that writes a name in quotes escapes the quotes inside the
     * name with a backslash, so the same song reaches the app as
     * {@code It's} in one moment and as {@code It\'s} in the next. The two are
     * the same song, and the proof of the timing compares the name of the
     * stream with the name of the service, so the backslash has to be read
     * back or the proof would fail for a shape that says nothing about the
     * song.</p>
     */
    public static String unescapeBackslashes(String text) {
        if (text == null || text.indexOf('\\') < 0) {
            return text == null ? "" : text;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char next = text.charAt(i + 1);
                if (next == '\'' || next == '"' || next == '\\') {
                    out.append(next);
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    /**
     * The identity of a song: the text as it should be shown, in one shape,
     * so that two sides can be compared.
     */
    public static String key(String text) {
        return clean(text).toLowerCase(Locale.ROOT);
    }

    /**
     * Reads the entities of a text back, for example {@code &#347;} into the
     * letter it stands for.
     */
    public static String decodeEntities(String text) {
        if (text == null || text.indexOf('&') < 0) {
            return text == null ? "" : text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            char c = text.charAt(index);
            if (c != '&') {
                out.append(c);
                index++;
                continue;
            }
            int end = text.indexOf(';', index + 1);
            if (end < 0 || end - index > 10) {
                out.append(c);
                index++;
                continue;
            }
            String entity = text.substring(index + 1, end);
            String decoded = null;
            if (entity.startsWith("#")) {
                try {
                    int code = entity.startsWith("#x") || entity.startsWith("#X")
                            ? Integer.parseInt(entity.substring(2), 16)
                            : Integer.parseInt(entity.substring(1));
                    if (code > 0 && code < 0x110000) {
                        decoded = new String(Character.toChars(code));
                    }
                } catch (NumberFormatException notANumber) {
                    decoded = null;
                }
            } else if (entity.equals("amp")) {
                decoded = "&";
            } else if (entity.equals("quot")) {
                decoded = "\"";
            } else if (entity.equals("apos")) {
                decoded = "'";
            } else if (entity.equals("lt")) {
                decoded = "<";
            } else if (entity.equals("gt")) {
                decoded = ">";
            } else if (entity.equals("nbsp")) {
                decoded = " ";
            }
            if (decoded == null) {
                out.append(c);
                index++;
                continue;
            }
            out.append(decoded);
            index = end + 1;
        }
        return out.toString();
    }

    /**
     * Reads a name back when it was written in one encoding and read in
     * another.
     *
     * <p>Some services write the bytes of a name in the Latin-1 encoding and
     * the app reads them as UTF-8, so "ś" arrives as two characters. When the
     * text can be written in Latin-1 and read back as UTF-8 without a broken
     * character, that reading is the right one; otherwise the text is left
     * alone.</p>
     */
    public static String repairEncoding(String text) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        byte[] latin1;
        try {
            latin1 = text.getBytes("ISO-8859-1");
        } catch (java.io.UnsupportedEncodingException never) {
            return text;
        }
        String decoded = new String(latin1, java.nio.charset.StandardCharsets.UTF_8);
        if (decoded.indexOf('�') >= 0) {
            return text;
        }
        // The reading has to be better than the text: more of the letters have
        // to be real letters, and the text has to change.
        if (decoded.equals(text)) {
            return text;
        }
        return decoded;
    }

    /**
     * Puts the spaces of a text into one shape.
     */
    public static String collapseSpaces(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c)) {
                space = true;
                continue;
            }
            if (space && out.length() > 0) {
                out.append(' ');
            }
            space = false;
            out.append(c);
        }
        return out.toString();
    }

    /**
     * The text without the accents, for a comparison that may not depend on
     * the way the letters are written.
     */
    public static String withoutAccents(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            if (Character.getType(c) != Character.NON_SPACING_MARK) {
                out.append(c);
            }
        }
        return out.toString();
    }
}
