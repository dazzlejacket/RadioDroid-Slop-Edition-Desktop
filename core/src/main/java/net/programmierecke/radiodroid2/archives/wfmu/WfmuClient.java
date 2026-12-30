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

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to WFMU, the freeform station in Jersey City.
 *
 * <p>The station keeps the archive of every show itself, decades deep: the
 * directory of the shows, the MP3 archives of each show as a feed, and the
 * playlist of every broadcast. The audio is a plain MP3 on the servers of
 * the station, and the app streams it from there.</p>
 */
public final class WfmuClient {

    private static final String SITE = "https://wfmu.org";

    /** The largest page the app accepts. */
    private static final long MAX_BODY_BYTES = 2L * 1024L * 1024L;

    private final OkHttpClient httpClient;

    public WfmuClient(@NotNull OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** The outcome of one request. */
    public static final class Outcome<T> {
        public final boolean successful;
        @Nullable
        public final T value;
        @Nullable
        public final String errorMessage;

        private Outcome(boolean successful, @Nullable T value, @Nullable String errorMessage) {
            this.successful = successful;
            this.value = value;
            this.errorMessage = errorMessage;
        }

        static <T> Outcome<T> ok(@NotNull T value) {
            return new Outcome<>(true, value, null);
        }

        static <T> Outcome<T> failure(@Nullable String message) {
            return new Outcome<>(false, null, message);
        }
    }

    /** The directory of the shows of the station, with their hosts. */
    @NotNull
    public Outcome<java.util.List<WfmuHtml.Show>> showDirectory() {
        return getText(SITE + "/playlists/", body -> {
            java.util.List<WfmuHtml.Show> shows = WfmuHtml.parseShowDirectory(body);
            return shows.isEmpty() ? Outcome.failure("The directory of the shows could not be read.")
                    : Outcome.ok(shows);
        });
    }

    /** The episodes of one show, out of the feed of its MP3 archives. */
    @NotNull
    public Outcome<java.util.List<ArchiveEpisode>> episodes(@NotNull String showCode,
                                                            @Nullable String dj) {
        return getText(SITE + "/archivefeed/mp3/" + showCode + ".xml", body -> {
            java.util.List<ArchiveEpisode> episodes = WfmuHtml.parseArchivesFeed(body, dj);
            return episodes.isEmpty() ? Outcome.failure("The show has no archives in its feed.")
                    : Outcome.ok(episodes);
        });
    }

    /** The playlist of one broadcast, with the songs of that broadcast. */
    @NotNull
    public Outcome<WfmuHtml.Playlist> playlist(@NotNull String showId) {
        return getText(SITE + "/playlists/shows/" + showId, body -> {
            WfmuHtml.Playlist playlist = WfmuHtml.parsePlaylistPage(body);
            return Outcome.ok(playlist);
        });
    }

    /**
     * The address of the MP3 of one archive entry. The station hands out a
     * small playlist file that holds one address, and the address is what
     * the player plays. If the address is already a direct audio URL (for
     * example, saved in Continue Listening from an earlier play), return it
     * as-is instead of trying to download the whole MP3 as a text playlist.
     */
    @NotNull
    public Outcome<String> resolveAudio(@NotNull String listenM3uUrl) {
        if (!isPlaylistUrl(listenM3uUrl)) {
            return Outcome.ok(listenM3uUrl);
        }
        return getText(listenM3uUrl, body -> {
            for (String line : body.split("\\n")) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                    return Outcome.ok(trimmed);
                }
            }
            return Outcome.<String>failure("This broadcast cannot be played.");
        });
    }

    /** True when the URL points to a small playlist file rather than a direct audio file. */
    public static boolean isPlaylistUrl(@NotNull String url) {
        String lower = url.toLowerCase(java.util.Locale.US);
        int query = lower.indexOf('?');
        String path = query >= 0 ? lower.substring(0, query) : lower;
        return path.endsWith(".m3u") || path.endsWith(".m3u8") || path.endsWith(".pls")
                || lower.contains("listen.m3u");
    }

    /** One GET of a page, with a reader of the body. */
    @NotNull
    private <T> Outcome<T> getText(@NotNull String address, @NotNull BodyReader<T> reader) {
        Request request = new Request.Builder()
                .url(address)
                .header("User-Agent", "RadioDroid/0.87 (Android archives; https://github.com/morckx/RadioDroid)")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return Outcome.failure("The archive of WFMU could not be read right now.");
            }
            byte[] bytes = readCapped(body.byteStream(), MAX_BODY_BYTES);
            if (bytes == null) {
                return Outcome.failure("The archive of WFMU could not be read right now.");
            }
            return reader.read(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Outcome.failure("WFMU could not be reached.");
        }
    }

    /** Reads a stream up to a bound; {@code null} when the stream is larger. */
    @Nullable
    private static byte[] readCapped(java.io.InputStream input, long maxBytes) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        long total = 0L;
        int read;
        while ((read = input.read(buffer)) > 0) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            bytes.write(buffer, 0, read);
        }
        return bytes.toByteArray();
    }

    private interface BodyReader<T> {
        @NotNull
        Outcome<T> read(@NotNull String body);
    }
}
