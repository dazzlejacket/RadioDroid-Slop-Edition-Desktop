package net.programmierecke.radiodroid2.archives.wwoz;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The two-week archive page of WWOZ.
 *
 * <p>The page publishes one MP3 address for every broadcast segment, together
 * with the name of the program and the archive page of that segment. The file
 * name carries the local start moment of the recording. The page does not
 * publish a duration or a tracklist, so neither is invented here.</p>
 */
public final class WwozArchiveHtml {

    private static final Pattern SHOW = Pattern.compile(
            "<div\\s+class=\"show[^\"]*\"\\s+data-stream=\"([^\"]+)\"[^>]*>.*?"
                    + "show-title[^>]*>\\s*(.*?)\\s*</div>.*?href=\"([^\"]*show\\.php[^\"]*)\"",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern FILE_TIME = Pattern.compile("/(\\d{14})-[^/]+\\.mp3(?:\\?|$)");

    private WwozArchiveHtml() {
    }

    /** Every playable broadcast segment of the archive page. */
    public static List<ArchiveEpisode> parseArchivePage(String html) {
        List<ArchiveEpisode> episodes = new ArrayList<>();
        if (html == null || html.isEmpty()) {
            return episodes;
        }
        Matcher matcher = SHOW.matcher(html);
        while (matcher.find()) {
            String audioUrl = decodeHtml(matcher.group(1)).trim();
            String title = decodeHtml(matcher.group(2)).replaceAll("\\s+", " ").trim();
            String webUrl = decodeHtml(matcher.group(3)).replace("&amp;", "&").trim();
            if (audioUrl.isEmpty() || title.isEmpty()) {
                continue;
            }
            String id = fileId(audioUrl);
            if (id.isEmpty()) {
                id = audioUrl;
            }
            episodes.add(new ArchiveEpisode(id, ArchiveSource.WWOZ, "WWOZ 90.7",
                    title, null, null, audioUrl, null, 0L, fileTimeMs(audioUrl), 0L,
                    webUrl.isEmpty() ? null : webUrl, false));
        }
        return episodes;
    }

    /** The local start moment encoded in the file name of the recording. */
    static long fileTimeMs(String audioUrl) {
        if (audioUrl == null) {
            return 0L;
        }
        Matcher matcher = FILE_TIME.matcher(audioUrl);
        if (!matcher.find()) {
            return 0L;
        }
        try {
            SimpleDateFormat parser = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US);
            parser.setTimeZone(TimeZone.getTimeZone("America/Chicago"));
            Date date = parser.parse(matcher.group(1));
            return date != null ? date.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    /** The stable part of the file address of one segment. */
    static String fileId(String audioUrl) {
        if (audioUrl == null) {
            return "";
        }
        int slash = audioUrl.lastIndexOf('/');
        int end = audioUrl.indexOf('?', slash + 1);
        String name = audioUrl.substring(slash + 1, end >= 0 ? end : audioUrl.length());
        return name.endsWith(".mp3") ? name.substring(0, name.length() - 4) : name;
    }

    /** The small entity vocabulary used by the archive page. */
    static String decodeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#039;", "'")
                .replace("&#39;", "'");
    }
}
