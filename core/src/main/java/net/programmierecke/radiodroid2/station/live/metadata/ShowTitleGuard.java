package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Distinguishes radio show / DJ / host announcements and non-music station
 * segments from actual song metadata so a show title is NEVER displayed or
 * scrobbled as a song title.
 *
 * <p>Plain Java with zero Android dependencies — the single place for
 * show-vs-song classification.</p>
 */
public final class ShowTitleGuard {

    public static final class ShowInfo {
        @NotNull public final String showName;
        @NotNull public final String hostName;

        public ShowInfo(@NotNull String showName, @NotNull String hostName) {
            this.showName = showName.trim();
            this.hostName = hostName.trim();
        }

        public boolean isEmpty() {
            return showName.isEmpty() && hostName.isEmpty();
        }
    }

    // e.g. "Transpacific Sound Paradise with Rob Weisberg" or "Jazz from Jax Brewery w/ Al Colon"
    private static final Pattern SHOW_WITH_HOST = Pattern.compile(
            "^(.{2,100}?)\\s+(?:with|w/|hosted by|featuring host)\\s+([A-Z][^\\r\\n]{1,60})$");

    // e.g. "Surface Noise on WFMU" or "Morning Show on The Current" (no " by " song marker)
    private static final Pattern SHOW_ON_STATION = Pattern.compile(
            "^(.{2,100}?)\\s+on\\s+([A-Za-z0-9 .!&'\\-]{2,50})$",
            Pattern.CASE_INSENSITIVE);

    // Explicit non-song broadcast keywords (show intros, pledge drives, underwriting, station IDs)
    private static final Pattern NON_SONG_PROGRAM_TERMS = Pattern.compile(
            "(?i)(?:\\b(?:pledge drive|fund\\s*drive|membership drive|underwriting|station id|"
                    + "legal id|dj chatter|host talk|air\\s*break|set\\s*break|promo|public service|"
                    + "psa|news update|weather update|traffic update|sports update|npr news|"
                    + "bbc world service|marketplace|all things considered|morning edition|"
                    + "democracy now|fresh air|wait wait|this american life|radiolab|"
                    + "the best show|listener supported|thank you for listening|"
                    + "you are listening to|now streaming|donate now|support\\s+\\w+)\\b)");

    private ShowTitleGuard() {
    }

    /**
     * Splits a known program title (e.g. from WFMU, WWOZ, or KOOP schedules)
     * into separate {@code showName} and {@code hostName} fields.
     */
    @NotNull
    public static ShowInfo splitProgramTitle(@Nullable String programTitle) {
        if (programTitle == null) {
            return new ShowInfo("", "");
        }
        String cleaned = programTitle.trim();
        if (cleaned.isEmpty()) {
            return new ShowInfo("", "");
        }
        Matcher m = SHOW_WITH_HOST.matcher(cleaned);
        if (m.matches()) {
            return new ShowInfo(m.group(1), m.group(2));
        }
        return new ShowInfo(cleaned, "");
    }

    /**
     * Detects when raw stream metadata (such as ICY {@code StreamTitle}) is
     * actually a radio show/host announcement rather than a song title.
     *
     * <p>Returns {@link ShowInfo} when the text is clearly a show title (so
     * the caller can display it as show/host context with an empty song title),
     * or {@code null} when the text looks like normal song metadata.</p>
     */
    @Nullable
    public static ShowInfo detectShowAnnouncement(@Nullable String rawTitle,
                                                  @Nullable String rawArtist,
                                                  @Nullable String stationName) {
        String title = rawTitle == null ? "" : rawTitle.trim();
        String artist = rawArtist == null ? "" : rawArtist.trim();
        if (title.isEmpty()) {
            return null;
        }
        // A quoted song sentence like '"Mofé" by Artist on Show on WFMU' IS a song, not a bare show.
        if (title.contains(" by ") && (title.startsWith("\"") || title.startsWith("\u201c"))) {
            return null;
        }

        // NTS Radio live channels send "NTS 1 - <Show Name>" or "NTS 2 - <Show Name>".
        if (artist.isEmpty() && title.matches("(?i)^NTS\\s*[12]\\s*-\\s*.+$")) {
            int dash = title.indexOf('-');
            String show = title.substring(dash + 1).trim();
            if (!show.isEmpty()) {
                return splitProgramTitle(show);
            }
        }

        // If rawArtist is empty, check for "<Show> on <Station>" without " by ".
        if (artist.isEmpty() && !title.contains(" by ") && !title.contains(" - ")) {
            Matcher onStation = SHOW_ON_STATION.matcher(title);
            if (onStation.matches()) {
                String tail = onStation.group(2).trim();
                if (matchesStation(tail, stationName)) {
                    return splitProgramTitle(onStation.group(1).trim());
                }
            }
            // "<Show Name> with <DJ Name>" without any song separator.
            Matcher withHost = SHOW_WITH_HOST.matcher(title);
            if (withHost.matches()) {
                String show = withHost.group(1).trim();
                String host = withHost.group(2).trim();
                // Avoid false positives on song titles like "Dancing With Myself"
                // (lowercase "with" + multi-word proper-name host or "Show"/"Radio"/"Hour"/"Paradise"/"Noise").
                if (looksLikeHostName(host) && looksLikeShowTitle(show)) {
                    return new ShowInfo(show, host);
                }
            }
        }

        // Explicit non-song show/broadcast phrases.
        if (NON_SONG_PROGRAM_TERMS.matcher(title).find()
                && (artist.isEmpty() || matchesStation(artist, stationName))) {
            return splitProgramTitle(title);
        }

        return null;
    }

    /**
     * Checks whether a candidate song title is actually identical to (or a
     * trivial wrapper around) the currently airing show title.
     */
    public static boolean isSameAsShowTitle(@Nullable String candidateTitle,
                                            @Nullable String showName) {
        if (candidateTitle == null || showName == null) {
            return false;
        }
        String c = normalizeForCompare(candidateTitle);
        String s = normalizeForCompare(showName);
        if (c.isEmpty() || s.isEmpty()) {
            return false;
        }
        return c.equals(s) || (s.length() >= 8 && c.startsWith(s + " with "));
    }

    /**
     * Extracts the show name from a WFMU-style ICY sentence:
     * {@code "Mofé" by Kaleta on Transpacific Sound Paradise on WFMU}
     * -> {@code "Transpacific Sound Paradise"}.
     */
    @NotNull
    public static String extractWfmuShowFromIcy(@Nullable String rawTitle, @Nullable String stationName) {
        if (rawTitle == null || rawTitle.isEmpty()) {
            return "";
        }
        int byIdx = rawTitle.indexOf(" by ");
        if (byIdx <= 0) {
            return "";
        }
        String afterBy = rawTitle.substring(byIdx + 4).trim();
        String lower = afterBy.toLowerCase(Locale.ROOT);
        int lastOn = lower.lastIndexOf(" on ");
        if (lastOn <= 0) {
            return "";
        }
        String tail = afterBy.substring(lastOn + 4).trim();
        if (!matchesStation(tail, stationName)) {
            return "";
        }
        String beforeStation = afterBy.substring(0, lastOn).trim();
        int prevOn = beforeStation.toLowerCase(Locale.ROOT).lastIndexOf(" on ");
        if (prevOn <= 0) {
            return "";
        }
        return beforeStation.substring(prevOn + 4).trim();
    }

    private static boolean matchesStation(@NotNull String candidate, @Nullable String stationName) {
        String c = normalizeForCompare(candidate);
        if (c.isEmpty()) return false;
        if (c.equals("wfmu") || c.equals("wwoz") || c.equals("koop") || c.equals("the current")
                || c.equals("kcmp") || c.equals("kexp")) {
            return true;
        }
        if (stationName == null || stationName.trim().isEmpty()) return false;
        String s = normalizeForCompare(stationName);
        return !s.isEmpty() && (s.contains(c) || c.contains(s));
    }

    private static boolean looksLikeHostName(@NotNull String host) {
        String[] words = host.trim().split("\\s+");
        if (words.length < 2 || words.length > 5) {
            return false;
        }
        for (String w : words) {
            if (w.isEmpty() || !Character.isUpperCase(w.charAt(0))) {
                // Allow "DJ", "MC", "the", "on", "of", "van", "de"
                String lw = w.toLowerCase(Locale.ROOT);
                if (!lw.equals("the") && !lw.equals("on") && !lw.equals("of")
                        && !lw.equals("van") && !lw.equals("de") && !lw.equals("la")) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean looksLikeShowTitle(@NotNull String show) {
        String lower = show.toLowerCase(Locale.ROOT);
        return lower.contains("show") || lower.contains("radio") || lower.contains("hour")
                || lower.contains("paradise") || lower.contains("oldies") || lower.contains("morning")
                || lower.contains("afternoon") || lower.contains("evening") || lower.contains("session")
                || lower.contains("live") || lower.contains("noise") || lower.contains("jazz")
                || lower.contains("blues") || lower.contains("soul") || lower.contains("mix")
                || lower.contains("block") || lower.contains("program") || lower.contains("broadcast");
    }

    @NotNull
    private static String normalizeForCompare(@NotNull String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }
}
