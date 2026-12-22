/*
 * Ported from RadioDroid (radiodroid-modern) lyrics/LyricsMatcher.java,
 * itself ported from xueshi86/RadioDroid (GPL-3.0).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports replaced with JetBrains
 * annotations; the matching rules are unchanged.
 */
package net.programmierecke.radiodroid2.lyrics;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Decides whether a candidate from a lyrics provider really is the track
 * that is playing.
 *
 * <p>The rule is deliberately strict: a wrong lyric is worse than no lyric.
 * The comparison normalises case, punctuation and the "remaster", "live",
 * "radio edit" style suffixes that stations add to the track title, and then
 * requires an exact match of the remaining text.</p>
 */
public final class LyricsMatcher {

    /** Suffixes that stations add and that carry no meaning for the match. */
    private static final String[] NOISE_SUFFIXES = {
            "remaster", "remastered", "remix", "radio edit", "single version",
            "album version", "extended mix", "edit", "live", "mono", "stereo",
            "explicit", "bonus track", "official video", "audio", "hd", "hq"
    };

    private LyricsMatcher() {
    }

    /**
     * True when the candidate artist is the same artist as the requested one.
     *
     * @param requested  the artist as reported by the station.
     * @param candidate  the artist as reported by the provider.
     */
    public static boolean artistMatches(@Nullable String requested, @Nullable String candidate) {
        String left = normalize(requested);
        String right = normalize(candidate);
        if (left.isEmpty() || right.isEmpty()) {
            return false;
        }
        if (left.equals(right)) {
            return true;
        }
        // "Artist feat. Someone" also matches a plain "Artist" entry.
        int feat = right.indexOf(" feat ");
        if (feat > 0 && right.substring(0, feat).equals(left)) {
            return true;
        }
        return false;
    }

    /**
     * True when the candidate title is the same track as the requested one.
     *
     * @param requested  the track title as reported by the station.
     * @param candidate  the track title as reported by the provider.
     */
    public static boolean titleMatches(@Nullable String requested, @Nullable String candidate) {
        String left = stripNoise(normalize(requested));
        String right = stripNoise(normalize(candidate));
        if (left.isEmpty() || right.isEmpty()) {
            return false;
        }
        return left.equals(right);
    }

    /**
     * Normalises a text for comparison: lower case, without punctuation and
     * without repeated whitespace.
     */
    @NotNull
    public static String normalize(@Nullable String value) {
        if (value == null) {
            return "";
        }
        String lower = value.toLowerCase(Locale.US).trim();
        StringBuilder builder = new StringBuilder(lower.length());
        boolean lastWasSpace = true;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                builder.append(c);
                lastWasSpace = false;
            } else if (!lastWasSpace) {
                builder.append(' ');
                lastWasSpace = true;
            }
        }
        String result = builder.toString().trim();
        // Collapse a trailing separator such as " - ".
        while (result.endsWith("-")) {
            result = result.substring(0, result.length() - 1).trim();
        }
        return result;
    }

    /**
     * Removes the bracketed and trailing noise from a normalised title.
     *
     * <p>"Song (Remastered 2011)" becomes "song". A year is only removed
     * when it belongs to a noise word, because a year can be part of a real
     * title - "1979" must stay "1979".</p>
     */
    @NotNull
    private static String stripNoise(@NotNull String normalized) {
        String result = normalized;

        // Remove a trailing "(...)" group.
        int open = result.lastIndexOf('(');
        int close = result.lastIndexOf(')');
        if (open >= 0 && close > open) {
            result = result.substring(0, open).trim();
        }

        // Remove a trailing noise word, and a year that belongs to it.
        boolean changed = true;
        while (changed) {
            changed = false;

            for (String noise : NOISE_SUFFIXES) {
                String suffix = " " + noise;
                if (result.endsWith(suffix)) {
                    result = result.substring(0, result.length() - suffix.length()).trim();
                    changed = true;
                    break;
                }
            }
            if (changed) {
                continue;
            }

            // "... remastered 2011" - the year belongs to the noise word.
            int space = result.lastIndexOf(' ');
            if (space > 0) {
                String tail = result.substring(space + 1);
                if (tail.length() == 4 && isYear(tail) && endsWithNoiseWord(result.substring(0, space))) {
                    result = result.substring(0, space).trim();
                    changed = true;
                }
            }
        }
        return result;
    }

    /** True when the text ends with one of the noise words. */
    private static boolean endsWithNoiseWord(@NotNull String text) {
        for (String noise : NOISE_SUFFIXES) {
            if (text.endsWith(" " + noise)) {
                return true;
            }
        }
        return false;
    }

    /** True when the text is a four digit year. */
    private static boolean isYear(@NotNull String text) {
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
