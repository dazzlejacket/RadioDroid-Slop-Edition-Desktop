/*
 * Ported from RadioDroid (radiodroid-modern) importing/XtreamOutputFormat.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the playable set is the desktop's (libVLC), which
 * covers the formats RadioDroid's Media3 pipeline supports.
 */
package net.programmierecke.radiodroid2.importing;

import java.util.List;
import java.util.Locale;

/** Honors channel formats; otherwise uses an advertised format the player supports. */
public final class XtreamOutputFormat {
    private XtreamOutputFormat() {}

    public static String choose(String explicit, List<String> allowed) {
        String format = explicit == null ? "" : explicit.trim().toLowerCase(Locale.US);
        if (format.startsWith(".")) format = format.substring(1);
        if (supported(format)) return format;
        // HLS is explicitly advertised by some providers whose TS endpoints return 404.
        for (String candidate : allowed) if ("m3u8".equalsIgnoreCase(candidate)) return "m3u8";
        for (String candidate : allowed) {
            if (supported(candidate.toLowerCase(Locale.US))) return candidate.toLowerCase(Locale.US);
        }
        return "ts";
    }

    private static boolean supported(String value) {
        return "ts".equals(value) || "m3u8".equals(value) || "mp3".equals(value)
                || "aac".equals(value) || "ogg".equals(value) || "flac".equals(value);
    }
}
