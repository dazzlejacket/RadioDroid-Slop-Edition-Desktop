package net.programmierecke.radiodroid2.station.live.metadata;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Desktop counterpart of RadioDroid's Media3-backed ID3 parser.
 *
 * <p>The proven key names and the raw ID3v2 text-frame decoding are kept. The
 * Android Media3 frame classes are not available on the desktop; an ID3v2 tag
 * is therefore decoded directly (TIT2, TPE1, TALB and COMM with a JSON or
 * key=value payload, which is then passed to {@link StructuredMetadataParser}).</p>
 */
public final class Id3MetadataParser {

    public static final String KEY_ARTIST = "artist";
    public static final String KEY_TITLE = "title";
    public static final String KEY_ALBUM = "album";

    public static final String FRAME_TITLE = "TIT2";
    public static final String FRAME_ARTIST = "TPE1";
    public static final String FRAME_ALBUM = "TALB";
    public static final String FRAME_COMMENT = "COMM";

    private Id3MetadataParser() {
    }

    /**
     * Reads the common text frames of an ID3v2.2/2.3/2.4 tag.
     *
     * @param tag the tag bytes, starting with "ID3"
     * @return a map with the keys artist, title and album where present
     */
    public static Map<String, String> parse(byte[] tag) {
        Map<String, String> result = new HashMap<>();
        if (tag == null || tag.length < 10
                || tag[0] != 'I' || tag[1] != 'D' || tag[2] != '3') {
            return result;
        }
        int version = tag[3] & 0xff;
        int flags = tag[5] & 0xff;
        int tagSize = ((tag[6] & 0x7f) << 21) | ((tag[7] & 0x7f) << 14)
                | ((tag[8] & 0x7f) << 7) | (tag[9] & 0x7f);

        int offset = 10;
        if ((flags & 0x40) != 0) {
            if (offset + 4 > tag.length) return result;
            int extSize = version == 4
                    ? ((tag[offset] & 0x7f) << 21) | ((tag[offset + 1] & 0x7f) << 14)
                    | ((tag[offset + 2] & 0x7f) << 7) | (tag[offset + 3] & 0x7f)
                    : ((tag[offset] & 0xff) << 24) | ((tag[offset + 1] & 0xff) << 16)
                    | ((tag[offset + 2] & 0xff) << 8) | (tag[offset + 3] & 0xff);
            offset += 4 + Math.max(0, extSize);
        }

        int end = Math.min(tag.length, 10 + tagSize);
        int headerSize = version == 2 ? 6 : 10;
        int idSize = version == 2 ? 3 : 4;

        while (offset + headerSize <= end) {
            String id = new String(tag, offset, idSize, StandardCharsets.ISO_8859_1);
            if (id.charAt(0) == '\0') break;

            int size;
            if (version == 2) {
                size = ((tag[offset + 3] & 0xff) << 16)
                        | ((tag[offset + 4] & 0xff) << 8) | (tag[offset + 5] & 0xff);
            } else if (version == 4) {
                size = ((tag[offset + 4] & 0x7f) << 21)
                        | ((tag[offset + 5] & 0x7f) << 14)
                        | ((tag[offset + 6] & 0x7f) << 7)
                        | (tag[offset + 7] & 0x7f);
            } else {
                size = ((tag[offset + 4] & 0xff) << 24)
                        | ((tag[offset + 5] & 0xff) << 16)
                        | ((tag[offset + 6] & 0xff) << 8)
                        | (tag[offset + 7] & 0xff);
            }
            int dataStart = offset + headerSize;
            if (size <= 0 || dataStart + size > end) break;

            String legacyId = version == 2 ? mapV22(id) : id;
            if (FRAME_TITLE.equals(legacyId) || FRAME_ARTIST.equals(legacyId)
                    || FRAME_ALBUM.equals(legacyId)) {
                String value = decodeText(tag, dataStart, size);
                if (!value.isEmpty()) {
                    String key = FRAME_TITLE.equals(legacyId) ? KEY_TITLE
                            : FRAME_ARTIST.equals(legacyId) ? KEY_ARTIST : KEY_ALBUM;
                    result.putIfAbsent(key, value);
                }
            } else if (FRAME_COMMENT.equals(legacyId)) {
                // COMM: encoding (1) + language (3) + description + NUL + text.
                String text = decodeComment(tag, dataStart, size);
                if (!text.isEmpty()) {
                    Map<String, String> structured = StructuredMetadataParser.parse(text);
                    for (Map.Entry<String, String> entry : structured.entrySet()) {
                        result.putIfAbsent(entry.getKey(), entry.getValue());
                    }
                }
            }
            offset = dataStart + size;
        }
        return result;
    }

    private static String mapV22(String id) {
        if ("TT2".equals(id)) return FRAME_TITLE;
        if ("TP1".equals(id)) return FRAME_ARTIST;
        if ("TAL".equals(id)) return FRAME_ALBUM;
        if ("COM".equals(id)) return FRAME_COMMENT;
        return id;
    }

    private static String decodeText(byte[] data, int start, int length) {
        if (length <= 0) return "";
        int encoding = data[start] & 0xff;
        Charset charset = charsetFor(encoding);
        String raw = new String(data, start + 1, length - 1, charset);
        if (encoding == 1 || encoding == 2) {
            // UTF-16 may carry a BOM and NUL separators; keep the first value.
            raw = raw.replace("\u0000", "\n");
            int newline = raw.indexOf('\n');
            if (newline >= 0) raw = raw.substring(0, newline);
        } else {
            int nul = raw.indexOf('\0');
            if (nul >= 0) raw = raw.substring(0, nul);
        }
        return raw.trim();
    }

    private static String decodeComment(byte[] data, int start, int length) {
        if (length <= 5) return "";
        int encoding = data[start] & 0xff;
        Charset charset = charsetFor(encoding);
        // Skip encoding, 3 language bytes and the description up to the first NUL.
        int pos = start + 4;
        int end = start + length;
        if (encoding == 1 || encoding == 2) {
            while (pos + 1 < end && !(data[pos] == 0 && data[pos + 1] == 0)) pos += 2;
            pos += 2;
        } else {
            while (pos < end && data[pos] != 0) pos++;
            pos++;
        }
        if (pos >= end) return "";
        String raw = new String(data, pos, end - pos, charset);
        int nul = raw.indexOf('\0');
        if (nul >= 0) raw = raw.substring(0, nul);
        return raw.trim();
    }

    private static Charset charsetFor(int encoding) {
        switch (encoding) {
            case 1:
            case 2:
                return StandardCharsets.UTF_16;
            case 3:
                return StandardCharsets.UTF_8;
            default:
                return StandardCharsets.ISO_8859_1;
        }
    }

    /** Read a complete ID3v2 tag from a stream without keeping the audio bytes. */
    public static byte[] readTag(java.io.InputStream input) throws java.io.IOException {
        byte[] header = new byte[10];
        int read = 0;
        while (read < 10) {
            int count = input.read(header, read, 10 - read);
            if (count < 0) return null;
            read += count;
        }
        if (header[0] != 'I' || header[1] != 'D' || header[2] != '3') return null;
        int size = ((header[6] & 0x7f) << 21) | ((header[7] & 0x7f) << 14)
                | ((header[8] & 0x7f) << 7) | (header[9] & 0x7f);
        if (size < 0 || size > 1024 * 1024) return null;
        byte[] tag = new byte[10 + size];
        System.arraycopy(header, 0, tag, 0, 10);
        int offset = 10;
        while (offset < tag.length) {
            int count = input.read(tag, offset, tag.length - offset);
            if (count < 0) break;
            offset += count;
        }
        if (offset < tag.length) {
            byte[] partial = new byte[offset];
            System.arraycopy(tag, 0, partial, 0, offset);
            return partial;
        }
        return tag;
    }

    /** Skip an ID3v2 tag that starts with "ID3". */
    public static boolean isId3Header(byte[] header) {
        return header != null && header.length >= 3
                && header[0] == 'I' && header[1] == 'D' && header[2] == '3';
    }

    /** Kept for compatibility with helpers that build a byte array. */
    public static byte[] concat(byte[] a, byte[] b) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (a != null) out.write(a, 0, a.length);
        if (b != null) out.write(b, 0, b.length);
        return out.toByteArray();
    }
}
