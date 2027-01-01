/*
 * Ported from radiodroid-desktop commit 94c7edc (GPL-3.0): WFMU live
 * now-playing parser that keeps song, programme and host-talk fields apart.
 */
package net.programmierecke.radiodroid2.station.live.metadata.discovery;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.station.live.metadata.ScrobbleTextCleaner;
import net.programmierecke.radiodroid2.station.live.metadata.ShowTitleGuard;
import net.programmierecke.radiodroid2.utils.HtmlText;

import org.json.JSONObject;

/**
 * Reads WFMU's structured live playlist answer. The station's Icecast title
 * is a display sentence ("song" by artist on show on WFMU), while this
 * endpoint carries the song, the programme and a host-talk segment in
 * separate fields. The parser keeps those fields separate and never guesses
 * at the boundary of an artist name.
 */
public final class WfmuNowPlaying {
    public enum Kind {
        MUSIC,
        SPEECH_OR_MISSING
    }

    @NotNull
    public final Kind kind;
    @NotNull
    public final String artist;
    @NotNull
    public final String title;
    @NotNull
    public final String album;
    @NotNull
    public final String artworkUrl;
    @NotNull
    public final String programId;
    @NotNull
    public final String programTitle;
    @NotNull
    public final String showName;
    @NotNull
    public final String hostName;
    @NotNull
    public final String programDescription;
    @NotNull
    public final String spokenText;
    public final long segmentId;
    public final boolean setBreak;
    public final boolean live;

    private WfmuNowPlaying(@NotNull Kind kind, @NotNull String artist, @NotNull String title,
                           @NotNull String album, @NotNull String artworkUrl,
                           @NotNull String programId, @NotNull String programTitle,
                           @NotNull String programDescription, @NotNull String spokenText,
                           long segmentId, boolean setBreak, boolean live) {
        this.kind = kind;
        this.artist = artist;
        this.title = title;
        this.album = album;
        this.artworkUrl = artworkUrl;
        this.programId = programId;
        this.programTitle = programTitle;
        ShowTitleGuard.ShowInfo splitProgram = ShowTitleGuard.splitProgramTitle(programTitle);
        this.showName = splitProgram.showName;
        this.hostName = splitProgram.hostName;
        this.programDescription = programDescription;
        this.spokenText = spokenText;
        this.segmentId = segmentId;
        this.setBreak = setBreak;
        this.live = live;
    }

    /** Parses the body of {@code currentliveshows.php?c=1&json=1}. */
    @Nullable
    public static WfmuNowPlaying parse(@Nullable String body) {
        if (body == null || body.length() > 262144) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONObject program = root.optJSONObject("program");
            JSONObject episode = root.optJSONObject("episode");
            JSONObject segment = root.optJSONObject("segment");

            String programId = program != null ? HtmlText.text(program.optString("id", "")) : "";
            String programTitle = program != null ? HtmlText.text(program.optString("title_html", "")) : "";
            String programDescription = program != null
                    ? HtmlText.text(program.optString("description_html", "")) : "";
            boolean live = episode == null || episode.optBoolean("live_indicator_flag", true);

            String artist = "";
            String title = "";
            String album = "";
            String artworkUrl = "";
            String spokenText = "No song information is available.";
            long segmentId = 0L;
            boolean setBreak = false;
            if (segment != null) {
                artist = HtmlText.text(segment.optString("artist_html", ""));
                title = HtmlText.text(segment.optString("title_html", ""));
                album = HtmlText.text(segment.optString("album_html", ""));
                artworkUrl = imageUrl(segment.opt("image"));
                segmentId = segment.optLong("id", 0L);
                setBreak = segment.optBoolean("set_break_flag", false);
                spokenText = firstText(segment.optString("set_break_text", ""),
                        segment.optString("song_text_formatted_plaintext", ""),
                        segment.optString("song_text_formatted_html", ""),
                        spokenText);
            }

            // Secondary WFMU streams (e.g. Give the Drummer Radio c=4) often
            // leave artist_html null and put "Artist - Song" into title_html.
            if (artist.isEmpty() && !title.isEmpty()) {
                int sep = title.indexOf(" - ");
                if (sep > 0 && sep + 3 < title.length()) {
                    String candidateArtist = title.substring(0, sep).trim();
                    String candidateTitle = title.substring(sep + 3).trim();
                    if (!candidateArtist.isEmpty() && !candidateTitle.isEmpty()) {
                        artist = candidateArtist;
                        title = candidateTitle;
                    }
                }
            }

            // NEVER treat a show title or non-music segment as a song title.
            boolean isShowTitle = ShowTitleGuard.isSameAsShowTitle(title, programTitle)
                    || ShowTitleGuard.detectShowAnnouncement(title, artist, "WFMU") != null;
            boolean isNonMusic = ScrobbleTextCleaner.isNonMusicRecord(title, artist, album);
            boolean music = !setBreak && !title.isEmpty() && !isShowTitle && !isNonMusic;
            if (!music) {
                artist = "";
                title = "";
            }
            return new WfmuNowPlaying(music ? Kind.MUSIC : Kind.SPEECH_OR_MISSING,
                    artist, title, album, artworkUrl, programId, programTitle,
                    programDescription, spokenText, segmentId, setBreak, live);
        } catch (Exception invalidPayload) {
            return null;
        }
    }

    /** The track-shaped part of a music segment; {@code null} while the host speaks. */
    @Nullable
    public DiscoveryTrack track() {
        if (kind != Kind.MUSIC) {
            return null;
        }
        return new DiscoveryTrack(artist, title, 0L, false)
                .withAlbum(album, artworkUrl)
                .withShowInfo(showName, hostName);
    }

    @NotNull
    private static String firstText(@NotNull String... values) {
        for (String value : values) {
            String text = HtmlText.text(value);
            if (!text.isEmpty()) {
                return text;
            }
        }
        return "";
    }

    @NotNull
    private static String imageUrl(@Nullable Object image) {
        if (image instanceof String) {
            return absoluteImage((String) image);
        }
        if (image instanceof JSONObject) {
            JSONObject object = (JSONObject) image;
            for (String key : new String[] {"url", "src", "image", "href"}) {
                String value = absoluteImage(object.optString(key, ""));
                if (!value.isEmpty()) {
                    return value;
                }
            }
        }
        return "";
    }

    @NotNull
    private static String absoluteImage(@NotNull String value) {
        String text = value.trim();
        if (text.startsWith("https://") || text.startsWith("http://")) {
            return text;
        }
        if (text.startsWith("/")) {
            return "https://www.wfmu.org" + text;
        }
        return "";
    }
}
