/*
 * Desktop HLS support for RadioDroid Desktop.
 * Parsing follows RFC 8216 (HTTP Live Streaming) second edition.
 * GPL-3.0. See LICENCE.
 */
package net.programmierecke.radiodroid2.recording.hls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.HttpUrl;

/**
 * A parsed HLS playlist: either a master playlist (variant list) or a media
 * playlist (live or ended segment list).
 *
 * <p>Plain Java without any platform dependency, so the parsing rules are
 * unit-testable. Only the tags that a live internet-radio recorder needs are
 * interpreted; unknown tags are ignored as the specification allows.</p>
 */
public final class HlsPlaylist {

    /** One variant stream of a master playlist. */
    public static final class Variant {
        public final HttpUrl uri;
        public final long bandwidthBitsPerSecond;

        Variant(HttpUrl uri, long bandwidthBitsPerSecond) {
            this.uri = uri;
            this.bandwidthBitsPerSecond = bandwidthBitsPerSecond;
        }
    }

    /** One media segment of a media playlist. */
    public static final class Segment {
        public final HttpUrl uri;
        public final double durationSeconds;
        /** Absolute sequence number: media sequence base + position in the list. */
        public final long sequence;
        public final boolean afterDiscontinuity;

        Segment(HttpUrl uri, double durationSeconds, long sequence, boolean afterDiscontinuity) {
            this.uri = uri;
            this.durationSeconds = durationSeconds;
            this.sequence = sequence;
            this.afterDiscontinuity = afterDiscontinuity;
        }
    }

    /** True when the playlist is a master playlist (variants, no segments). */
    public final boolean master;
    /** The variant streams, in the order the broadcaster listed them. */
    public final List<Variant> variants;
    /** The media segments, oldest first. */
    public final List<Segment> segments;
    /** {@code #EXT-X-TARGETDURATION} in seconds, 0 when absent. */
    public final int targetDurationSeconds;
    /** {@code #EXT-X-MEDIA-SEQUENCE} of the first listed segment. */
    public final long mediaSequence;
    /** URI of the fMP4 initialization segment from {@code #EXT-X-MAP}, or null. */
    public final HttpUrl initSegmentUri;
    /** True when {@code #EXT-X-KEY} names a method other than NONE. */
    public final boolean encrypted;
    /** True when {@code #EXT-X-ENDLIST} was present (the playlist is complete). */
    public final boolean ended;

    private HlsPlaylist(boolean master, List<Variant> variants, List<Segment> segments,
                        int targetDurationSeconds, long mediaSequence,
                        HttpUrl initSegmentUri, boolean encrypted, boolean ended) {
        this.master = master;
        this.variants = Collections.unmodifiableList(variants);
        this.segments = Collections.unmodifiableList(segments);
        this.targetDurationSeconds = targetDurationSeconds;
        this.mediaSequence = mediaSequence;
        this.initSegmentUri = initSegmentUri;
        this.encrypted = encrypted;
        this.ended = ended;
    }

    /**
     * The variant the recorder prefers: the one with the highest bandwidth, so
     * a recording keeps the best quality the broadcaster offers.
     */
    public HttpUrl preferredVariantUri() {
        if (variants.isEmpty()) return null;
        Variant best = variants.get(0);
        for (Variant variant : variants) {
            if (variant.bandwidthBitsPerSecond > best.bandwidthBitsPerSecond) {
                best = variant;
            }
        }
        return best.uri;
    }

    /**
     * Parses a playlist body. {@code baseUrl} resolves relative segment and
     * variant URIs and is the final URL of the response after redirects.
     */
    public static HlsPlaylist parse(String body, HttpUrl baseUrl) {
        if (body == null || baseUrl == null) {
            throw new IllegalArgumentException("playlist body and base URL are required");
        }
        List<Variant> variants = new ArrayList<>();
        List<Segment> segments = new ArrayList<>();
        boolean sawStreamInf = false;
        Double pendingVariantBandwidth = null;
        boolean ended = false;
        boolean encrypted = false;
        int targetDuration = 0;
        long mediaSequence = 0;
        HttpUrl initUri = null;
        Double pendingDuration = null;
        boolean pendingDiscontinuity = false;

        String[] lines = body.split("\r?\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                sawStreamInf = true;
                pendingVariantBandwidth = readAttributeDouble(line, "BANDWIDTH");
                continue;
            }
            if (line.startsWith("#EXTINF:")) {
                String value = line.substring("#EXTINF:".length());
                int comma = value.indexOf(',');
                String seconds = comma >= 0 ? value.substring(0, comma) : value;
                try {
                    pendingDuration = Double.parseDouble(seconds.trim());
                } catch (NumberFormatException ignored) {
                    pendingDuration = 0.0;
                }
                continue;
            }
            if (line.startsWith("#EXT-X-TARGETDURATION:")) {
                try {
                    targetDuration = Integer.parseInt(
                            line.substring("#EXT-X-TARGETDURATION:".length()).trim());
                } catch (NumberFormatException ignored) {
                }
                continue;
            }
            if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                try {
                    mediaSequence = Long.parseLong(
                            line.substring("#EXT-X-MEDIA-SEQUENCE:".length()).trim());
                } catch (NumberFormatException ignored) {
                }
                continue;
            }
            if (line.startsWith("#EXT-X-DISCONTINUITY")) {
                // #EXT-X-DISCONTINUITY and #EXT-X-DISCONTINUITY-SEQUENCE both
                // mark a break; only the plain tag flags the next segment.
                if (!line.startsWith("#EXT-X-DISCONTINUITY-SEQUENCE")) {
                    pendingDiscontinuity = true;
                }
                continue;
            }
            if (line.startsWith("#EXT-X-MAP:")) {
                String uri = readAttributeString(line, "URI");
                if (uri != null && !uri.isEmpty()) {
                    HttpUrl resolved = baseUrl.resolve(uri);
                    if (resolved != null) initUri = resolved;
                }
                continue;
            }
            if (line.startsWith("#EXT-X-KEY:")) {
                String method = readAttributeString(line, "METHOD");
                if (method != null && !"NONE".equalsIgnoreCase(method.trim())) {
                    encrypted = true;
                }
                continue;
            }
            if (line.startsWith("#EXT-X-ENDLIST")) {
                ended = true;
                continue;
            }
            if (line.startsWith("#")) {
                continue;
            }
            HttpUrl resolved = baseUrl.resolve(line);
            if (resolved == null) continue;
            if (sawStreamInf && pendingVariantBandwidth != null && segments.isEmpty()) {
                // A URI line after #EXT-X-STREAM-INF names a variant stream.
                variants.add(new Variant(resolved, pendingVariantBandwidth.longValue()));
                sawStreamInf = false;
                pendingVariantBandwidth = null;
                continue;
            }
            segments.add(new Segment(resolved,
                    pendingDuration == null ? 0.0 : pendingDuration,
                    mediaSequence + segments.size(),
                    pendingDiscontinuity));
            pendingDuration = null;
            pendingDiscontinuity = false;
        }
        boolean master = !variants.isEmpty() && segments.isEmpty();
        return new HlsPlaylist(master, variants, segments, targetDuration, mediaSequence,
                initUri, encrypted, ended);
    }

    private static String readAttributeString(String line, String attribute) {
        String value = readAttributeRaw(line, attribute);
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static Double readAttributeDouble(String line, String attribute) {
        String value = readAttributeRaw(line, attribute);
        if (value == null) return null;
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /**
     * Reads one attribute of an {@code #EXT-...:<KEY>=VALUE,...} line. Quoted
     * values may contain commas, so the scan respects quotes.
     */
    private static String readAttributeRaw(String line, String attribute) {
        int colon = line.indexOf(':');
        if (colon < 0) return null;
        String attributes = line.substring(colon + 1);
        int index = 0;
        while (index < attributes.length()) {
            while (index < attributes.length() && attributes.charAt(index) == ',') index++;
            int equals = attributes.indexOf('=', index);
            if (equals < 0) return null;
            String name = attributes.substring(index, equals);
            int valueStart = equals + 1;
            boolean quoted = valueStart < attributes.length()
                    && attributes.charAt(valueStart) == '"';
            if (name.trim().equalsIgnoreCase(attribute)) {
                int valueEnd;
                if (quoted) {
                    // The quotes are not part of the value: slice the inner
                    // content between the opening and the closing quote.
                    valueEnd = attributes.indexOf('"', valueStart + 1);
                    if (valueEnd < 0) return null;
                    return attributes.substring(valueStart + 1, valueEnd);
                }
                valueEnd = attributes.indexOf(',', valueStart);
                if (valueEnd < 0) valueEnd = attributes.length();
                return attributes.substring(valueStart, valueEnd);
            }
            if (quoted) {
                int close = attributes.indexOf('"', valueStart + 1);
                index = close < 0 ? attributes.length() : close + 1;
            } else {
                int comma = attributes.indexOf(',', valueStart);
                index = comma < 0 ? attributes.length() : comma + 1;
            }
        }
        return null;
    }
}
