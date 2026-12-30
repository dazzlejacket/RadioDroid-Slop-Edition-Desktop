/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/ScrobbleTextCleaner.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Cleans the artist, title and album that a station sends before they are
 * displayed or sent to a scrobbling service.
 *
 * <p>The rules are adapted from ScrobbleRadio's metadata filter
 * (https://github.com/jbwharris/scrobblerad.io, MIT, Copyright (c) 2025 James
 * Harris) and from the patterns of Web Scrobbler metadata-filter (MIT). They
 * are rewritten in Java and kept conservative: the song identity is never
 * guessed and a title is only shortened by a decoration that is clearly not
 * part of the name.</p>
 */
public final class ScrobbleTextCleaner {

    private static final Pattern HTML_ENTITY = Pattern.compile("&(?:amp|lt|gt|quot|#0?39|apos);",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BRACKET_DECORATION = Pattern.compile(
            "(?i)\\s*(?:\\(|\\[)\\s*(?:"
                    + "(?:\\d{4}\\s+)?remaster(?:ed)?(?:\\s+\\d{4})?"
                    + "|album version|radio edit|single version|official (?:audio|video|music video)"
                    + "|lyric video|visuali[sz]er|explicit|clean|current track"
                    + ")\\s*(?:\\)|\\])");
    private static final Pattern TRAILING_DASH_DECORATION = Pattern.compile(
            "(?i)\\s+[-–—]\\s+(?:(?:\\d{4}\\s+)?remaster(?:ed)?(?:\\s+\\d{4})?"
                    + "|radio edit|single version|album version|official video|lyric video)\\s*$");
    private static final Pattern RADIO_DASH = Pattern.compile("(?i)\\s*-\\s*radio\\s*-\\s*");
    private static final Pattern DOUBLE_DASH = Pattern.compile("\\s*-\\s*-\\s*");
    private static final Pattern UNCLOSED_BRACKET = Pattern.compile("\\s*[\\(\\[][^\\)\\]]*$");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}]");

    private static final Pattern NON_MUSIC = Pattern.compile(
            "(?i)^\\s*[\\[(]?\\s*(?:ad\\s*break|adbreak|air\\s*break|airbreak|"
                    + "commercial\\s*break|commercials?|advert(?:isement)?|station\\s*id(?:entification)?|"
                    + "sponsor(?:ed)?\\s*(?:message|break)?|jingle|promo(?:tion)?|"
                    + "public\\s*service\\s*announcement|psa|now\\s*playing|coming\\s*up|"
                    + "up\\s*next|next\\s*up|programme?\\s*ident)\\s*[\\])]?\\s*$");
    private static final Pattern NON_MUSIC_PREFIX = Pattern.compile(
            "(?i)^\\s*[\\[(]?\\s*(?:ad\\s*break|air\\s*break|commercial\\s*break|"
                    + "station\\s*id(?:entification)?|sponsor(?:ed)?\\s*message|"
                    + "public\\s*service\\s*announcement|programme?\\s*ident)"
                    + "\\s*[\\])]?\\s*(?:[-:–—]|$)");
    private static final Pattern LINK_LED_MESSAGE = Pattern.compile(
            "(?i)^\\s*(?:https?://)?(?:www\\.)?[a-z0-9](?:[a-z0-9-]*[a-z0-9])?"
                    + "(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+(?:/\\S*)?"
                    + "\\s+[-–—]\\s+.+$");


    private ScrobbleTextCleaner() {
    }

    @NotNull
    public static String cleanArtist(@Nullable String value) {
        String text = base(value);
        // Some feeds append " - Topic" to the artist of an automatic channel.
        text = text.replaceAll("(?i)\\s+-\\s+topic\\s*$", "");
        return text.replaceAll("\\s+", " ").trim();
    }

    @NotNull
    public static String cleanTitle(@Nullable String value) {
        String text = base(value);
        text = BRACKET_DECORATION.matcher(text).replaceAll("");
        text = TRAILING_DASH_DECORATION.matcher(text).replaceAll("");
        text = RADIO_DASH.matcher(text).replaceAll(" - ");
        text = DOUBLE_DASH.matcher(text).replaceAll(" - ");
        text = UNCLOSED_BRACKET.matcher(text).replaceAll("");
        text = text.replaceAll("\\s+", " ").trim();
        return text;
    }

    @NotNull
    public static String cleanAlbum(@Nullable String value) {
        String text = base(value);
        text = BRACKET_DECORATION.matcher(text).replaceAll("");
        text = TRAILING_DASH_DECORATION.matcher(text).replaceAll("");
        return text.replaceAll("\\s+", " ").trim();
    }

    /** True for an announcement, advertisement, jingle or station ident. */
    public static boolean isNonMusic(@Nullable String value) {
        if (value == null) return false;
        String text = base(value);
        return NON_MUSIC.matcher(text).matches() || NON_MUSIC_PREFIX.matcher(text).find()
                || LINK_LED_MESSAGE.matcher(text).matches();
    }

    /** True when any of the texts of the record is clearly not a song. */
    public static boolean isNonMusicRecord(@Nullable String title, @Nullable String artist,
                                           @Nullable String album) {
        return isNonMusic(title) || isNonMusic(artist) || isNonMusic(album);
    }

    @NotNull
    private static String base(@Nullable String value) {
        if (value == null) return "";
        String text = value;
        text = text.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#039;", "'").replace("&apos;", "'")
                .replace("&#39;", "'").replace("&nbsp;", " ")
                .replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201c', '"')
                .replace('\u201d', '"').replace('\u00a0', ' ').replace("\u2026", "...");
        text = HTML_TAG.matcher(text).replaceAll(" ");
        text = CONTROL.matcher(text).replaceAll(" ");
        // Some feeds leave HTML entities behind after double decoding.
        text = HTML_ENTITY.matcher(text).replaceAll(" ");
        return text.trim();
    }
}
