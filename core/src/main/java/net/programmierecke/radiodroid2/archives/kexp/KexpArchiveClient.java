/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives.kexp;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Talks to the streaming archive of KEXP.
 *
 * <p>The station keeps the last two weeks on demand: one endpoint hands out
 * the MP3 of the show that was running at a moment and says where the
 * requested hour begins inside it, and the public playlist of the station
 * names every song with the moment at which it was played. A third list —
 * the shows — names the program, the DJ and the picture of the hour.</p>
 */
public final class KexpArchiveClient {

    private static final String TAG = "KexpArchive";

    /** The streaming archive holds the last fourteen days. */
    public static final long ARCHIVE_SPAN_MS = 14L * 24L * 60L * 60L * 1000L;

    private static final long MAX_BODY_BYTES = 512L * 1024L;

    private final OkHttpClient httpClient;

    public KexpArchiveClient(@NotNull OkHttpClient httpClient) {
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

    /** The programs of the station — the browse by show and by genre. */
    @NotNull
    public Outcome<List<KexpArchiveJson.Program>> programs() {
        return get(listUrl("programs", 100, null).build(), body -> {
            List<KexpArchiveJson.Program> programs = KexpArchiveJson.parsePrograms(body);
            return programs.isEmpty()
                    ? Outcome.<List<KexpArchiveJson.Program>>failure("No programs are available right now.")
                    : Outcome.ok(programs);
        });
    }

    /** The hosts of the station — the browse by DJ. */
    @NotNull
    public Outcome<List<KexpArchiveJson.Host>> hosts() {
        return get(listUrl("hosts", 200, null).build(), body -> {
            List<KexpArchiveJson.Host> hosts = KexpArchiveJson.parseHosts(body);
            return hosts.isEmpty()
                    ? Outcome.<List<KexpArchiveJson.Host>>failure("No hosts are available right now.")
                    : Outcome.ok(hosts);
        });
    }

    /** The show that was on the air at the beginning of an hour. */
    @NotNull
    public Outcome<KexpArchiveJson.Show> showAt(long hourMs) {
        HttpUrl.Builder url = listUrl("shows", 1, "-start_time");
        url.addQueryParameter("start_time_before", isoUtc(hourMs + 3_600_000L));
        return get(url.build(), body -> {
            KexpArchiveJson.Show show = KexpArchiveJson.parseFirstShow(body);
            return show != null ? Outcome.ok(show)
                    : Outcome.<KexpArchiveJson.Show>failure("No show is available for that hour.");
        });
    }

    /** The slots of the schedule of the last days, the newest first. */
    @NotNull
    public Outcome<List<KexpArchiveJson.ShowSlot>> recentShows(long sinceMs) {
        HttpUrl.Builder url = listUrl("shows", 200, "-start_time");
        url.addQueryParameter("start_time_after", isoUtc(sinceMs));
        return get(url.build(), body -> {
            List<KexpArchiveJson.ShowSlot> slots = KexpArchiveJson.parseShowSlots(body);
            return slots.isEmpty()
                    ? Outcome.<List<KexpArchiveJson.ShowSlot>>failure("No recent shows are available right now.")
                    : Outcome.ok(slots);
        });
    }

    /**
     * One hour of the archive: the address of the audio, the show that was
     * running and the songs of the hour with their places in the audio.
     *
     * <p>The streaming archive keeps the station in chunks that begin about
     * ten minutes before a program boundary, and the endpoint answers for a
     * timestamp with the chunk that contains it — which at a boundary can
     * be the chunk that is just ending, and between two chunks there are
     * minutes that no chunk holds. The hour is therefore asked for at its
     * middle first, then nearer to its start: the first answer that holds
     * wins, and the places of the songs are counted from where that chunk
     * begins.</p>
     */
    @NotNull
    public Outcome<Hour> hour(long hourMs) {
        KexpArchiveJson.Streaming audio = null;
        long chosenProbe = hourMs;
        long[] probes = {hourMs + 30 * 60_000L, hourMs + 5 * 60_000L, hourMs};
        for (long probe : probes) {
            Outcome<KexpArchiveJson.Streaming> streaming = streamingUrl(probe);
            if (streaming.successful && streaming.value != null) {
                audio = streaming.value;
                chosenProbe = probe;
                break;
            }
        }
        if (audio == null) {
            return Outcome.failure("The hour is not in the streaming archive.");
        }
        // Where the file begins, counted back from the probe that found it.
        long chunkStartMs = chosenProbe - audio.offsetSeconds * 1000L;
        Outcome<KexpArchiveJson.Show> show = showAt(hourMs);
        Outcome<List<ArchiveTrack>> plays =
                playsBetween(hourMs, hourMs + 3_600_000L, chunkStartMs);
        if (!plays.successful || plays.value == null) {
            return Outcome.failure(plays.errorMessage);
        }
        KexpArchiveJson.Show onAir = show.value;
        String programName = onAir != null ? onAir.programName : "KEXP";
        String dj = onAir != null && !onAir.hostNames.isEmpty() ? onAir.hostNames : null;
        String description = onAir != null ? onAir.tagline : null;
        String artwork = onAir != null ? onAir.imageUri : null;
        if (artwork == null && !plays.value.isEmpty() && plays.value.get(0).artworkUrl != null) {
            artwork = plays.value.get(0).artworkUrl;
        }
        long windowInFileMs = Math.max(0L, hourMs - chunkStartMs);
        ArchiveEpisode episode = new ArchiveEpisode("hour-" + hourMs, ArchiveSource.KEXP,
                "KEXP 90.3", programName, dj, description,
                audio.url, artwork,
                0L, hourMs, windowInFileMs / 1000L, null, false);
        return Outcome.ok(new Hour(episode, plays.value, audio.urlNext));
    }

    /** One hour of the archive: the broadcast and its songs. */
    public static final class Hour {
        @NotNull
        public final ArchiveEpisode episode;
        @NotNull
        public final List<ArchiveTrack> tracks;
        @Nullable
        public final String urlNext;

        Hour(@NotNull ArchiveEpisode episode, @NotNull List<ArchiveTrack> tracks,
             @Nullable String urlNext) {
            this.episode = episode;
            this.tracks = tracks;
            this.urlNext = urlNext;
        }
    }

    /** The address of the audio of an hour. */
    @NotNull
    Outcome<KexpArchiveJson.Streaming> streamingUrl(long timestampMs) {
        HttpUrl.Builder url = HttpUrl.get("https://api.kexp.org/get_streaming_url/").newBuilder()
                .addQueryParameter("bitrate", "256")
                .addQueryParameter("timestamp", isoUtc(timestampMs))
                .addQueryParameter("location", "3");
        return get(url.build(), body -> {
            KexpArchiveJson.Streaming streaming = KexpArchiveJson.parseStreamingUrl(body);
            return streaming != null ? Outcome.ok(streaming)
                    : Outcome.<KexpArchiveJson.Streaming>failure("This hour is not available yet.");
        });
    }

    /** The songs that were played in a window of time, with their places
     * counted from the moment the audio file begins ([offsetBaseMs]). */
    @NotNull
    public Outcome<List<ArchiveTrack>> playsBetween(long afterMs, long beforeMs, long offsetBaseMs) {
        HttpUrl.Builder url = HttpUrl.get("https://api.kexp.org/v2/plays/").newBuilder()
                .addQueryParameter("format", "json")
                .addQueryParameter("limit", "100")
                .addQueryParameter("ordering", "airdate")
                .addQueryParameter("airdate_after", isoUtc(afterMs))
                .addQueryParameter("airdate_before", isoUtc(beforeMs));
        return get(url.build(), body -> {
            List<ArchiveTrack> tracks =
                    KexpArchiveJson.parsePlays(body, afterMs, beforeMs, offsetBaseMs);
            return Outcome.ok(tracks);
        });
    }

    /** The address of a list of the station. */
    @NotNull
    private static HttpUrl.Builder listUrl(@NotNull String what, int limit, @Nullable String ordering) {
        HttpUrl.Builder url = HttpUrl.get("https://api.kexp.org/v2/" + what + "/").newBuilder()
                .addQueryParameter("format", "json")
                .addQueryParameter("limit", String.valueOf(limit));
        if (ordering != null) {
            url.addQueryParameter("ordering", ordering);
        }
        return url;
    }

    /** The moment as the API reads it: UTC, with milliseconds. */
    @NotNull
    static String isoUtc(long timestampMs) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(timestampMs));
    }

    /** One GET with a reader of the body. */
    @NotNull
    private <T> Outcome<T> get(@NotNull HttpUrl url, @NotNull BodyReader<T> reader) {
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "RadioDroid/0.87 (Android archives; https://github.com/morckx/RadioDroid)")
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return Outcome.failure("The archive of KEXP could not be read right now.");
            }
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            java.io.InputStream input = body.byteStream();
            byte[] buffer = new byte[16384];
            long total = 0L;
            int read;
            while ((read = input.read(buffer)) > 0) {
                total += read;
                if (total > MAX_BODY_BYTES) {
                    return Outcome.failure("The archive of KEXP could not be read right now.");
                }
                bytes.write(buffer, 0, read);
            }
            return reader.read(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Outcome.failure("KEXP could not be reached.");
        }
    }

    private interface BodyReader<T> {
        @NotNull
        Outcome<T> read(@NotNull String body);
    }
}
