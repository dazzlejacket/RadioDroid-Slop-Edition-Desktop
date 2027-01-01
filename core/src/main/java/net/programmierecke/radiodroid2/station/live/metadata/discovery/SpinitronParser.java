package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;
import net.programmierecke.radiodroid2.station.live.metadata.ShowTitleGuard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Spinitron now-playing-v2 widget responses (JSONP or HTML).
 *
 * <p>Connector endpoint pattern and parsing logic adapted from ScrobbleRadio
 * (https://github.com/jbwharris/scrobblerad.io, MIT License, Copyright (c) 2025 James Harris).
 * Plain Java without Android dependencies so it can be verified directly in unit tests.</p>
 */
final class SpinitronParser {
    private static final Pattern JSONP_WRAPPER = Pattern.compile(
            "_spinitron\\d+\\(\"(.*)\"\\)\\s*;?\\s*", Pattern.DOTALL);
    private static final Pattern FIRST_SPIN_ROW = Pattern.compile(
            "<tr\\b[^>]*class=\"[^\"]*\\bspin-item\\b[^\"]*\"[^>]*>.*?</tr>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DATA_SPIN_ATTR = Pattern.compile(
            "data-spin=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPAN_ARTIST = Pattern.compile(
            "<span\\b[^>]*class=\"[^\"]*\\bartist\\b[^\"]*\"[^>]*>(.*?)</span>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SPAN_SONG = Pattern.compile(
            "<span\\b[^>]*class=\"[^\"]*\\bsong\\b[^\"]*\"[^>]*>(.*?)</span>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SPAN_RELEASE = Pattern.compile(
            "<span\\b[^>]*class=\"[^\"]*\\brelease\\b[^\"]*\"[^>]*>(.*?)</span>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SPIN_TIME = Pattern.compile(
            "<td\\b[^>]*class=\"[^\"]*\\bspin-time\\b[^\"]*\"[^>]*>(.*?)</td>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SPIN_ART_IMG = Pattern.compile(
            "<td\\b[^>]*class=\"[^\"]*\\bspin-art\\b[^\"]*\"[^>]*>.*?<img\\b[^>]*src=\"(https://[^\"]+)\"",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SHOW_TITLE = Pattern.compile(
            "<h3\\b[^>]*class=\"[^\"]*\\bshow-title\\b[^\"]*\"[^>]*>(.*?)</h3>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DJ_NAME = Pattern.compile(
            "<a\\b[^>]*class=\"[^\"]*\\bdj-name\\b[^\"]*\"[^>]*>(.*?)</a>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TIME_12H = Pattern.compile(
            "^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*([AP]M)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME_24H = Pattern.compile(
            "^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$");
    private static final Pattern HTML_TAGS = Pattern.compile("<[^>]+>");
    private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(x?[0-9a-fA-F]+);");
    private static final long SIX_HOURS_MS = 6L * 60 * 60 * 1000L;
    private static final long EIGHTEEN_HOURS_MS = 18L * 60 * 60 * 1000L;
    private static final long DAY_MS = 24L * 60 * 60 * 1000L;

    private SpinitronParser() {
    }

    @Nullable
    static DiscoveryTrack parse(@Nullable JSONObject config, @Nullable String body, long now) {
        if (body == null || body.isEmpty() || body.length() > 524_288) {
            return null;
        }
        String html = unwrapJsonp(body.trim());
        if (html == null || html.isEmpty()) {
            return null;
        }
        Matcher rowMatcher = FIRST_SPIN_ROW.matcher(html);
        String row = rowMatcher.find() ? rowMatcher.group(0) : html;

        String artist = "";
        String title = "";
        String album = "";

        Matcher dataSpin = DATA_SPIN_ATTR.matcher(row);
        if (dataSpin.find()) {
            try {
                JSONObject spinJson = new JSONObject(unescapeHtml(dataSpin.group(1)));
                artist = spinJson.optString("a", "");
                title = spinJson.optString("s", "");
                album = spinJson.optString("r", "");
            } catch (Exception ignored) {
                // Fall back to HTML span extraction below.
            }
        }
        if (artist.isEmpty()) {
            artist = extractText(SPAN_ARTIST, row);
        }
        if (title.isEmpty()) {
            title = extractText(SPAN_SONG, row);
        }
        if (album.isEmpty()) {
            album = extractText(SPAN_RELEASE, row);
        }

        String rawShow = clean(extractText(SHOW_TITLE, html));
        String djName = clean(extractText(DJ_NAME, html));
        ShowTitleGuard.ShowInfo showInfo = ShowTitleGuard.splitProgramTitle(rawShow);
        String showName = showInfo.showName;
        String hostName = !djName.isEmpty() ? djName : showInfo.hostName;

        artist = clean(ScrobbleTextCleaner.cleanArtist(artist));
        title = clean(ScrobbleTextCleaner.cleanTitle(title));
        album = clean(ScrobbleTextCleaner.cleanAlbum(album));
        if (artist.isEmpty() || title.isEmpty()) {
            return null;
        }
        if (ShowTitleGuard.isSameAsShowTitle(title, rawShow)
                || ShowTitleGuard.isSameAsShowTitle(title, showName)) {
            return null;
        }
        if (ScrobbleTextCleaner.isNonMusicRecord(title, artist, album)) {
            return null;
        }
        JSONArray filters = config == null ? null : config.optJSONArray("filters");
        if (matchesFilter(artist, title, album, filters)) {
            return null;
        }

        String timezone = config == null ? "" : config.optString("timezone", "");
        String timeText = extractText(SPIN_TIME, row);
        long stamp = 0;
        long deadline = 0;
        if (!timeText.isEmpty()) {
            stamp = parseSpinTime(timeText, timezone, now);
            if (stamp <= 0) {
                return null;
            }
            if (stamp > now + 30_000L) {
                return null;
            }
            deadline = stamp + DiscoveryTrack.CURRENT_SONG_LEASE_MS;
            if (now > deadline) {
                return null;
            }
        }

        String artwork = "";
        Matcher artMatcher = SPIN_ART_IMG.matcher(row);
        if (artMatcher.find()) {
            String candidate = unescapeHtml(artMatcher.group(1)).trim();
            if (candidate.matches("https://[^\\s]+")) {
                artwork = candidate;
            }
        }

        DiscoveryTrack track = deadline > 0
                ? new DiscoveryTrack(artist, title, stamp, false, deadline)
                : new DiscoveryTrack(artist, title, stamp);
        return track.withAlbum(album, artwork).withShowInfo(showName, hostName);
    }

    @Nullable
    static String unwrapJsonp(@NotNull String raw) {
        if (raw.startsWith("<")) {
            return raw;
        }
        Matcher matcher = JSONP_WRAPPER.matcher(raw);
        if (!matcher.matches()) {
            return null;
        }
        return unescapeJsString(matcher.group(1));
    }

    @NotNull
    static String unescapeJsString(@NotNull String escaped) {
        StringBuilder out = new StringBuilder(escaped.length());
        for (int i = 0; i < escaped.length(); i++) {
            char c = escaped.charAt(i);
            if (c == '\\' && i + 1 < escaped.length()) {
                char next = escaped.charAt(++i);
                switch (next) {
                    case '"':
                        out.append('"');
                        break;
                    case '\'':
                        out.append('\'');
                        break;
                    case '\\':
                        out.append('\\');
                        break;
                    case '/':
                        out.append('/');
                        break;
                    case 'n':
                        out.append('\n');
                        break;
                    case 'r':
                        out.append('\r');
                        break;
                    case 't':
                        out.append('\t');
                        break;
                    case 'u':
                        if (i + 4 < escaped.length()) {
                            String hex = escaped.substring(i + 1, i + 5);
                            try {
                                out.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                                break;
                            } catch (NumberFormatException ignored) {
                                // Keep literal escape on malformed sequence.
                            }
                        }
                        out.append("\\u");
                        break;
                    default:
                        out.append(next);
                        break;
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Parses a Spinitron local spin time such as {@code "1:10\u202fPM"} in the station's timezone,
     * resolving midnight rollover relative to {@code now}.
     */
    static long parseSpinTime(@Nullable String timeText, @Nullable String timezoneId, long now) {
        if (timeText == null || now <= 0) {
            return 0;
        }
        String normalized = normalizeSpaces(timeText).trim();
        if (normalized.isEmpty()) {
            return 0;
        }

        int hour;
        int minute;
        int second = 0;

        Matcher m12 = TIME_12H.matcher(normalized);
        if (m12.matches()) {
            hour = Integer.parseInt(m12.group(1));
            minute = Integer.parseInt(m12.group(2));
            if (m12.group(3) != null) {
                second = Integer.parseInt(m12.group(3));
            }
            String meridiem = m12.group(4).toUpperCase(Locale.US);
            if (hour < 1 || hour > 12 || minute > 59 || second > 59) {
                return 0;
            }
            if ("PM".equals(meridiem) && hour != 12) {
                hour += 12;
            } else if ("AM".equals(meridiem) && hour == 12) {
                hour = 0;
            }
        } else {
            Matcher m24 = TIME_24H.matcher(normalized);
            if (!m24.matches()) {
                return 0;
            }
            hour = Integer.parseInt(m24.group(1));
            minute = Integer.parseInt(m24.group(2));
            if (m24.group(3) != null) {
                second = Integer.parseInt(m24.group(3));
            }
            if (hour > 23 || minute > 59 || second > 59) {
                return 0;
            }
        }

        TimeZone zone = (timezoneId == null || timezoneId.trim().isEmpty())
                ? TimeZone.getDefault()
                : TimeZone.getTimeZone(timezoneId.trim());
        Calendar cal = Calendar.getInstance(zone, Locale.US);
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, second);
        cal.set(Calendar.MILLISECOND, 0);

        long candidate = cal.getTimeInMillis();
        if (candidate - now > SIX_HOURS_MS) {
            candidate -= DAY_MS;
        } else if (now - candidate > EIGHTEEN_HOURS_MS) {
            candidate += DAY_MS;
        }
        return candidate;
    }

    @NotNull
    private static String extractText(@NotNull Pattern pattern, @NotNull String html) {
        Matcher matcher = pattern.matcher(html);
        if (!matcher.find()) {
            return "";
        }
        String withoutTags = HTML_TAGS.matcher(matcher.group(1)).replaceAll(" ");
        return unescapeHtml(withoutTags).trim();
    }

    @NotNull
    static String unescapeHtml(@NotNull String text) {
        String result = text
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ");
        Matcher matcher = NUMERIC_ENTITY.matcher(result);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String code = matcher.group(1);
            try {
                int cp = code.startsWith("x") || code.startsWith("X")
                        ? Integer.parseInt(code.substring(1), 16)
                        : Integer.parseInt(code, 10);
                if (cp > 0 && cp <= 0x10FFFF) {
                    matcher.appendReplacement(buffer, Matcher.quoteReplacement(new String(Character.toChars(cp))));
                    continue;
                }
            } catch (Exception ignored) {
                // Keep original entity if invalid.
            }
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(matcher.group(0)));
        }
        matcher.appendTail(buffer);
        return buffer.toString().replace("&amp;", "&");
    }

    @NotNull
    private static String normalizeSpaces(@NotNull String text) {
        return text.replace('\u00A0', ' ')
                .replace('\u202F', ' ')
                .replace('\u2009', ' ')
                .replaceAll("\\s+", " ");
    }

    private static boolean matchesFilter(@NotNull String artist, @NotNull String title,
                                         @NotNull String album, @Nullable JSONArray filters) {
        if (filters == null) {
            return false;
        }
        String all = (artist + "\n" + title + "\n" + album).toLowerCase(Locale.ROOT);
        for (int i = 0; i < filters.length(); i++) {
            String filter = filters.optString(i, "").trim().toLowerCase(Locale.ROOT);
            if (!filter.isEmpty() && all.contains(filter)) {
                return true;
            }
        }
        return false;
    }

    @NotNull
    private static String clean(@NotNull String text) {
        String result = normalizeSpaces(text.replaceAll("[\\p{Cntrl}]", " ")).trim();
        return result.length() > 300 ? result.substring(0, 300) : result;
    }
}
