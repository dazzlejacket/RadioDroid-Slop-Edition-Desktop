package net.programmierecke.radiodroid2.station.live.metadata.custom;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Simple, zero-regex per-station track formatting rules.
 *
 * <p>Allows a listener to fix common station quirks in one tap (for example
 * swapping {@code "Track-Artist"} on 89.3 The Current, picking a literal
 * separator like {@code "-"} or {@code ":"}, or stripping plain text like
 * {@code "on WFMU"}) without ever writing a regular expression.</p>
 */
public final class TrackFormatRule {

    public enum Format {
        AUTO,
        ARTIST_THEN_TRACK,
        TRACK_THEN_ARTIST,
        TRACK_BY_ARTIST,
        TITLE_ONLY
    }

    public static final class Parsed {
        @NotNull public final String title;
        @NotNull public final String artist;

        public Parsed(@NotNull String title, @NotNull String artist) {
            this.title = title.trim();
            this.artist = artist.trim();
        }
    }

    private static final String[] DEFAULT_SEPARATORS = new String[] {
            " - ", " \u2013 ", " \u2014 ", " | ", " / ", ": ", " : ", "-"
    };

    private TrackFormatRule() {
    }

    /**
     * Applies a simple per-station format rule to raw stream metadata.
     * Returns {@code null} when no rule applies (caller should use default normalizer).
     */
    @Nullable
    public static Parsed apply(@NotNull Format format,
                               @Nullable String customSeparator,
                               @Nullable String stripText,
                               @Nullable String rawTitle,
                               @Nullable String rawArtist) {
        String sep = customSeparator == null ? "" : customSeparator;
        String strip = stripText == null ? "" : stripText.trim();
        if (format == Format.AUTO && sep.isEmpty() && strip.isEmpty()) {
            return null;
        }

        String titleWork = stripLiteralPhrases(rawTitle == null ? "" : rawTitle.trim(), strip);
        String artistWork = stripLiteralPhrases(rawArtist == null ? "" : rawArtist.trim(), strip);

        if (titleWork.isEmpty() && artistWork.isEmpty()) {
            return new Parsed("", "");
        }

        if (format == Format.TITLE_ONLY) {
            String full = artistWork.isEmpty() ? titleWork : (artistWork + " - " + titleWork);
            return new Parsed(full, "");
        }

        // If the stream already provided a separate artist field:
        if (!artistWork.isEmpty()) {
            if (format == Format.TRACK_THEN_ARTIST) {
                return new Parsed(artistWork, titleWork);
            }
            return new Parsed(titleWork, artistWork);
        }

        // Single combined string in titleWork -> split according to format & separator.
        if (format == Format.TRACK_BY_ARTIST) {
            String bySep = sep.isEmpty() ? " by " : sep;
            String[] parts = splitOnce(titleWork, bySep, true);
            if (parts != null) {
                return new Parsed(stripOuterQuotes(parts[0]), stripOuterQuotes(parts[1]));
            }
            return new Parsed(titleWork, "");
        }

        String[] parts = !sep.isEmpty()
                ? splitOnce(titleWork, sep, false)
                : splitAuto(titleWork);

        if (parts == null) {
            return new Parsed(titleWork, "");
        }

        if (format == Format.TRACK_THEN_ARTIST) {
            return new Parsed(stripOuterQuotes(parts[0]), stripOuterQuotes(parts[1]));
        }
        // ARTIST_THEN_TRACK or AUTO with custom separator/strip
        return new Parsed(stripOuterQuotes(parts[1]), stripOuterQuotes(parts[0]));
    }

    @NotNull
    static String stripLiteralPhrases(@NotNull String input, @NotNull String commaSeparated) {
        if (input.isEmpty() || commaSeparated.isEmpty()) {
            return input;
        }
        String result = input;
        String[] phrases = commaSeparated.split(",");
        for (String rawPhrase : phrases) {
            String phrase = rawPhrase.trim();
            if (phrase.isEmpty()) continue;
            result = removeIgnoreCase(result, phrase);
        }
        return result.replaceAll("\\s{2,}", " ").trim();
    }

    @NotNull
    private static String removeIgnoreCase(@NotNull String text, @NotNull String target) {
        String lowerText = text.toLowerCase(Locale.ROOT);
        String lowerTarget = target.toLowerCase(Locale.ROOT);
        int idx = lowerText.indexOf(lowerTarget);
        if (idx < 0) return text;
        StringBuilder sb = new StringBuilder(text.length());
        int pos = 0;
        while (idx >= 0) {
            sb.append(text, pos, idx);
            pos = idx + target.length();
            idx = lowerText.indexOf(lowerTarget, pos);
        }
        sb.append(text, pos, text.length());
        return sb.toString();
    }

    @Nullable
    private static String[] splitAuto(@NotNull String text) {
        for (String sep : DEFAULT_SEPARATORS) {
            String[] parts = splitOnce(text, sep, false);
            if (parts != null) {
                return parts;
            }
        }
        return null;
    }

    @Nullable
    private static String[] splitOnce(@NotNull String text, @NotNull String sep, boolean ignoreCase) {
        if (sep.isEmpty()) return null;
        int idx = ignoreCase
                ? text.toLowerCase(Locale.ROOT).indexOf(sep.toLowerCase(Locale.ROOT))
                : text.indexOf(sep);
        if (idx <= 0 || idx + sep.length() >= text.length()) {
            return null;
        }
        String left = text.substring(0, idx).trim();
        String right = text.substring(idx + sep.length()).trim();
        if (left.isEmpty() || right.isEmpty()) {
            return null;
        }
        return new String[] {left, right};
    }

    @NotNull
    private static String stripOuterQuotes(@NotNull String text) {
        String t = text.trim();
        if (t.length() >= 2) {
            char first = t.charAt(0);
            char last = t.charAt(t.length() - 1);
            if ((first == '"' && last == '"') || (first == '\u201c' && last == '\u201d')) {
                String inner = t.substring(1, t.length() - 1).trim();
                if (!inner.isEmpty()) return inner;
            }
        }
        return t;
    }
}
