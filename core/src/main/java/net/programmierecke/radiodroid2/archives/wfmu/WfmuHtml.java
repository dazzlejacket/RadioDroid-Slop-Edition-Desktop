/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives.wfmu;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reading of the pages of WFMU, in one place.
 *
 * <p>WFMU keeps the archive of every show on its own site: a directory of
 * the shows, an RSS feed of the MP3 archives of each show, and a playlist
 * page per broadcast with the songs of that broadcast. The pages are HTML,
 * and they are read here with narrow patterns that take exactly what the
 * app shows — the times of the songs are never invented, and a playlist
 * without timestamps is shown as the list it is.</p>
 */
public final class WfmuHtml {

    private WfmuHtml() {
    }

    /** One show of the station, with the code that its archive is kept under. */
    public static final class Show {
        @NotNull
        public final String code;
        @NotNull
        public final String name;
        @Nullable
        public final String dj;

        Show(@NotNull String code, @NotNull String name, @Nullable String dj) {
            this.code = code;
            this.name = name;
            this.dj = dj;
        }
    }

    /**
     * The pattern of one show in the directory page: the name in bold, the
     * host under it, and the link to the playlists of the show.
     */
    private static final Pattern SHOW_IN_DIRECTORY = Pattern.compile(
            "<b>([^<]{1,120})</b>\\s*(?:with\\s+([^\\n<]{1,80})\\s*)?\\s*-\\s*"
                    + "<a href=\"/playlists/([A-Za-z0-9_-]{1,12})\">");

    /** Reads the directory of the shows of the station. */
    @NotNull
    public static List<Show> parseShowDirectory(@NotNull String html) {
        List<Show> shows = new ArrayList<>();
        Matcher matcher = SHOW_IN_DIRECTORY.matcher(html);
        while (matcher.find()) {
            String name = htmlText(matcher.group(1));
            String dj = matcher.group(2) != null ? htmlText(matcher.group(2)) : null;
            String code = matcher.group(3);
            if (!name.isEmpty() && !code.isEmpty() && !hasShow(shows, code)) {
                shows.add(new Show(code, name, dj));
            }
        }
        return shows;
    }

    private static boolean hasShow(List<Show> shows, String code) {
        for (Show show : shows) {
            if (show.code.equals(code)) {
                return true;
            }
        }
        return false;
    }

    /** The feed of the MP3 archives of one show. */
    private static final Pattern FEED_ITEM = Pattern.compile(
            "<item>([\\s\\S]*?)</item>");

    /** Reads the episodes of a show out of its RSS feed of MP3 archives. */
    @NotNull
    public static List<ArchiveEpisode> parseArchivesFeed(@NotNull String xml,
                                                          @Nullable String dj) {
        List<ArchiveEpisode> episodes = new ArrayList<>();
        Matcher item = FEED_ITEM.matcher(xml);
        while (item.find()) {
            String block = item.group(1);
            String title = tagText(block, "title");
            String link = tagText(block, "link");
            String date = tagText(block, "pubDate");
            String showId = queryParameter(link, "show");
            String archiveId = queryParameter(link, "archive");
            if (showId.isEmpty() || link.isEmpty()) {
                continue;
            }
            String name = title.startsWith("WFMU MP3 Archive: ")
                    ? title.substring("WFMU MP3 Archive: ".length()) : title;
            String id = showId + "@" + (archiveId.isEmpty() ? "0" : archiveId);
            episodes.add(new ArchiveEpisode(id, ArchiveSource.WFMU, "WFMU", name,
                    dj, null, link, null,
                    0L, pubDateMs(date), 0L,
                    "https://wfmu.org/playlists/shows/" + showId, false));
        }
        return episodes;
    }

    /** The tracklist of one broadcast. */
    public static final class Playlist {
        @NotNull
        public final String title;
        @NotNull
        public final List<ArchiveTrack> tracks;

        Playlist(@NotNull String title, @NotNull List<ArchiveTrack> tracks) {
            this.title = title;
            this.tracks = tracks;
        }
    }

    /** One row of a song of a playlist page. */
    private static final Pattern TRACK_ROW = Pattern.compile(
            "<tr id=\"drop_(\\d+)\"[^>]*>([\\s\\S]*?)</tr>");

    /** Reads the songs of a broadcast out of its playlist page. */
    @NotNull
    public static Playlist parsePlaylistPage(@NotNull String html) {
        String title = htmlText(tagText(htmlTitleBlock(html), "title"));
        List<ArchiveTrack> tracks = new ArrayList<>();
        Matcher row = TRACK_ROW.matcher(html);
        while (row.find()) {
            String cells = row.group(2);
            String artist = cellText(cells, "col_artist");
            String songTitle = cellText(cells, "col_song_title");
            if (artist.isEmpty() && songTitle.isEmpty()) {
                continue;
            }
            tracks.add(new ArchiveTrack(startTimeSeconds(cells), artist, songTitle,
                    emptyToNull(cellText(cells, "col_album_title")),
                    emptyToNull(cellText(cells, "col_record_label")),
                    emptyToNull(cellText(cells, "col_year")),
                    null));
        }
        return new Playlist(title, tracks);
    }

    /** The pattern of a start time in the cell of the song. */
    private static final Pattern START_TIME = Pattern.compile("(\\d{1,2}):(\\d{2}):(\\d{2})");

    /**
     * The moment at which the song begins in the archive, in seconds, as
     * the station logs it in the column "Approx. start time". The station
     * writes the time next to a jump link into the same archive, so the
     * number is the place in the audio that the player plays - it is never
     * guessed here. A song without a time stays without one, and the row
     * of it cannot be jumped to.
     */
    @Nullable
    private static Long startTimeSeconds(@NotNull String cells) {
        String time = cellText(cells, "col_live_timestamps_flag");
        Matcher matcher = START_TIME.matcher(time);
        if (!matcher.find()) {
            return null;
        }
        try {
            long seconds = Long.parseLong(matcher.group(1)) * 3600L
                    + Long.parseLong(matcher.group(2)) * 60L
                    + Long.parseLong(matcher.group(3));
            return seconds;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The first visible text run of a playlist cell. */
    private static final Pattern FIRST_FONT_TEXT = Pattern.compile(
            "<font[^>]*>([\\s\\S]*?)</font>");

    /** The cell of a class of a row of the playlist table. */
    @Nullable
    private static String cellText(@NotNull String cells, @NotNull String columnClass) {
        Pattern cell = Pattern.compile(
                "<td[^>]*class=\"[^\"]*" + columnClass + "\"[^>]*>([\\s\\S]*?)</td>");
        Matcher matcher = cell.matcher(cells);
        if (!matcher.find()) {
            return "";
        }
        String cellHtml = matcher.group(1);
        // WFMU appends hidden comment/favorite markup to a song cell. The
        // visible value is the first font element; reading the entire cell
        // would turn a title into "title -> \"title\" by \"artist\"".
        Matcher visible = FIRST_FONT_TEXT.matcher(cellHtml);
        if (visible.find()) {
            return htmlText(visible.group(1));
        }
        return htmlText(cellHtml);
    }

    /** The head of the page, where the title stands. */
    private static String htmlTitleBlock(@NotNull String html) {
        int end = html.indexOf("</head>");
        return end > 0 ? html.substring(0, end) : html.substring(0, Math.min(html.length(), 4000));
    }

    /** The named zones that the feed uses, as offsets. */
    private static final Map<String, String> ZONES = new HashMap<>();

    static {
        ZONES.put("EST", "-0500");
        ZONES.put("EDT", "-0400");
        ZONES.put("CST", "-0600");
        ZONES.put("CDT", "-0500");
        ZONES.put("MST", "-0700");
        ZONES.put("MDT", "-0600");
        ZONES.put("PST", "-0800");
        ZONES.put("PDT", "-0700");
        ZONES.put("UT", "+0000");
        ZONES.put("GMT", "+0000");
    }

    /**
     * The moment of a publication of the feed, or {@code 0}. The feed writes
     * the zone as a word ({@code EST}), which the date classes of the device
     * do not read, so the word is turned into the offset that it names.
     */
    public static long pubDateMs(@NotNull String pubDate) {
        String text = pubDate.trim();
        if (text.isEmpty()) {
            return 0L;
        }
        String[] parts = text.split(" ");
        if (parts.length > 0) {
            String last = parts[parts.length - 1];
            String offset = ZONES.get(last);
            if (offset != null) {
                text = text.substring(0, text.length() - last.length()) + offset;
                return parseWith("EEE, dd MMM yyyy HH:mm:ss Z", text);
            }
        }
        long withZone = parseWith("EEE, dd MMM yyyy HH:mm:ss Z", text);
        if (withZone > 0L) {
            return withZone;
        }
        return parseWith("EEE, dd MMM yyyy HH:mm:ss zzz", text);
    }

    private static long parseWith(@NotNull String pattern, @NotNull String text) {
        try {
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
            parser.setLenient(false);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parsed = parser.parse(text, new ParsePosition(0));
            return parsed != null ? parsed.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    /** The text of one XML tag. */
    @NotNull
    private static String tagText(@NotNull String xml, @NotNull String tag) {
        Pattern pattern = Pattern.compile("<" + tag + ">([\\s\\S]*?)</" + tag + ">");
        Matcher matcher = pattern.matcher(xml);
        return matcher.find() ? htmlText(matcher.group(1)) : "";
    }

    /** The value of a parameter of a URL, or {@code ""}. */
    @NotNull
    private static String queryParameter(@NotNull String url, @NotNull String name) {
        for (String pair : url.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).endsWith(name)) {
                return pair.substring(eq + 1);
            }
        }
        return "";
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /** A decimal or hexadecimal numeric entity of HTML. */
    private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(x[0-9A-Fa-f]+|[0-9]+);");

    /** Clears the entities and the tags out of a piece of HTML. */
    @NotNull
    static String htmlText(@Nullable String html) {
        if (html == null) {
            return "";
        }
        String tagged = html.replaceAll("<[^>]*>", " ");
        StringBuffer decodedNumeric = new StringBuffer();
        Matcher numeric = NUMERIC_ENTITY.matcher(tagged);
        while (numeric.find()) {
            String entity = numeric.group(1);
            String replacement = numeric.group(0);
            try {
                int codePoint = entity.charAt(0) == 'x' || entity.charAt(0) == 'X'
                        ? Integer.parseInt(entity.substring(1), 16)
                        : Integer.parseInt(entity, 10);
                if (codePoint >= 0 && codePoint <= Character.MAX_CODE_POINT) {
                    replacement = new String(Character.toChars(codePoint));
                }
            } catch (IllegalArgumentException e) {
                // Keep an entity that is not a number HTML can mean.
            }
            numeric.appendReplacement(decodedNumeric, Matcher.quoteReplacement(replacement));
        }
        numeric.appendTail(decodedNumeric);
        String text = decodedNumeric.toString().replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
                .replace("&mdash;", "—").replace("&ndash;", "–")
                .replace("&hellip;", "…");
        return text.replaceAll("\\s+", " ").trim();
    }
}
