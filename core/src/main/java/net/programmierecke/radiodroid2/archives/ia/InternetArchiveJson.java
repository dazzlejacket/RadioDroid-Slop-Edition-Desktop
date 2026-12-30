/*
 * Ported from RadioDroid (radiodroid-modern) app/src/main/java/
 * net/programmierecke/radiodroid2/archives — the Archives feature of
 * 2026-12-22. Upstream project: https://github.com/morckx/RadioDroid
 * (GPL-3.0). Desktop adaptation: no Android dependency; the request and
 * parsing logic is shared word for word with the Android build.
 */
package net.programmierecke.radiodroid2.archives.ia;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveSource;
import net.programmierecke.radiodroid2.archives.ArchiveTrack;
import net.programmierecke.radiodroid2.utils.HtmlText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The reading of the answers of the Internet Archive, in one place.
 *
 * <p>The two interfaces of the Internet Archive that the app uses are the
 * search of the collections and the metadata of one item. Everything the
 * app shows — the station, the date, the length, the picture, the note
 * that a recording may only be streamed — is read here, so that a change
 * of the interface is a change in one file.</p>
 */
public final class InternetArchiveJson {

    private InternetArchiveJson() {
    }

    /** The captures of a station end with the date and the time of the hour. */
    private static final Pattern DATE_IN_IDENTIFIER =
            Pattern.compile("_(\\d{4})(\\d{2})(\\d{2})_(\\d{2})(\\d{2})(\\d{2})$");

    /** The address of a file of an item. */
    @NotNull
    public static String fileUrl(@NotNull String identifier, @NotNull String name) {
        return "https://archive.org/download/" + identifier + "/" + urlEncode(name);
    }

    /** The address of the picture of an item. */
    @NotNull
    public static String thumbUrl(@NotNull String identifier) {
        return "https://archive.org/services/img/" + identifier;
    }

    /** The page of an item on the web. */
    @NotNull
    public static String detailsUrl(@NotNull String identifier) {
        return "https://archive.org/details/" + identifier;
    }

    /**
     * The moment at which a captured hour was on the air, taken from its
     * identifier, or {@code 0} when the identifier carries no date.
     */
    public static long broadcastDateMs(@NotNull String identifier) {
        Matcher matcher = DATE_IN_IDENTIFIER.matcher(identifier);
        if (!matcher.find()) {
            return 0L;
        }
        try {
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
            calendar.clear();
            calendar.set(Calendar.YEAR, Integer.parseInt(matcher.group(1)));
            calendar.set(Calendar.MONTH, Integer.parseInt(matcher.group(2)) - 1);
            calendar.set(Calendar.DAY_OF_MONTH, Integer.parseInt(matcher.group(3)));
            calendar.set(Calendar.HOUR_OF_DAY, Integer.parseInt(matcher.group(4)));
            return calendar.getTimeInMillis();
        } catch (Exception e) {
            return 0L;
        }
    }

    /** The answer of a search. */
    public static final class SearchAnswer {
        public final long numFound;
        @NotNull
        public final List<ArchiveEpisode> episodes;

        SearchAnswer(long numFound, @NotNull List<ArchiveEpisode> episodes) {
            this.numFound = numFound;
            this.episodes = episodes;
        }
    }

    /**
     * Reads the answer of a search. The episodes of a search have no address
     * of audio yet: the address is read from the item itself when the user
     * opens one.
     */
    @Nullable
    public static SearchAnswer parseSearch(@NotNull String json, @NotNull String station) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject response = root.optJSONObject("response");
            if (response == null) {
                return null;
            }
            JSONArray docs = response.optJSONArray("docs");
            if (docs == null) {
                return new SearchAnswer(response.optLong("numFound", 0L), new ArrayList<>());
            }
            List<ArchiveEpisode> episodes = new ArrayList<>(docs.length());
            for (int i = 0; i < docs.length(); i++) {
                JSONObject doc = docs.optJSONObject(i);
                if (doc == null) {
                    continue;
                }
                String identifier = doc.optString("identifier", "");
                if (identifier.isEmpty()) {
                    continue;
                }
                String title = HtmlText.text(doc.optString("title", identifier));
                if (title.isEmpty()) {
                    title = identifier;
                }
                long dateMs = broadcastDateMs(identifier);
                if (dateMs == 0L) {
                    dateMs = archiveDateMs(text(doc.opt("date")));
                }
                String description = text(doc.opt("description"));
                episodes.add(new ArchiveEpisode(identifier, ArchiveSource.INTERNET_ARCHIVE,
                        station, title, null,
                        description == null ? null : HtmlText.text(description),
                        "", thumbUrl(identifier),
                        0L, dateMs, 0L,
                        detailsUrl(identifier), streamOnly(doc)));
            }
            return new SearchAnswer(response.optLong("numFound", 0L), episodes);
        } catch (Exception e) {
            return null;
        }
    }


    /**
     * The publication date that the archive writes in the metadata of an
     * item. A bare year is deliberately not expanded into a day: the app
     * must not present a guessed first of January as the date of a broadcast.
     */
    public static long archiveDateMs(@Nullable String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0L;
        }
        String text = value.trim();
        for (String format : new String[] {"yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd"}) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
                parser.setLenient(false);
                parser.setTimeZone(TimeZone.getTimeZone("UTC"));
                ParsePosition position = new ParsePosition(0);
                Date parsed = parser.parse(text, position);
                if (parsed != null && position.getIndex() == text.length()) {
                    return parsed.getTime();
                }
            } catch (Exception e) {
                // Try the next shape of the archive.
            }
        }
        return 0L;
    }

    /** One file of an item, with the length that the archive names. */
    public static final class File {
        @NotNull
        public final String name;
        public final long lengthSeconds;

        File(@NotNull String name, long lengthSeconds) {
            this.name = name;
            this.lengthSeconds = lengthSeconds;
        }
    }

    /**
     * The audio file of an item that the player is to use. The archive keeps
     * several next to each other — the peaks, the transcripts, the pictures —
     * and a stable order of preference picks the one that plays everywhere.
     */
    @Nullable
    public static File bestAudioFile(@NotNull JSONArray files) {
        File best = null;
        int bestRank = -1;
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.optJSONObject(i);
            if (file == null) {
                continue;
            }
            String name = file.optString("name", "");
            String format = file.optString("format", "");
            if (name.isEmpty() || !isPlayableAudio(name, format)) {
                continue;
            }
            int rank = rankOf(format);
            if (rank > bestRank) {
                bestRank = rank;
                best = new File(name, lengthSeconds(file.optString("length", "")));
            }
        }
        return best;
    }

    /** True when a file of that name and format is audio that a player can play. */
    private static boolean isPlayableAudio(@NotNull String name, @NotNull String format) {
        String lower = name.toLowerCase(Locale.US);
        String lowerFormat = format.toLowerCase(Locale.US);
        if (lower.endsWith(".xml") || lower.endsWith(".sqlite") || lower.endsWith(".png")
                || lower.endsWith(".jpg") || lower.endsWith(".gif") || lower.endsWith(".txt")
                || lower.endsWith(".js") || lower.endsWith(".json") || lower.endsWith(".ffp")
                || lower.endsWith(".md5") || lower.endsWith(".sha1") || lower.endsWith(".sha256")
                || lower.endsWith(".log") || lowerFormat.contains("fingerprint")) {
            return false;
        }
        return format.contains("MP3") || format.contains("Ogg") || format.contains("Flac")
                || format.contains("Vorbis") || format.contains("Audio Coding")
                || format.contains("AAC");
    }

    /**
     * The preference among the audio formats: an MP3 plays everywhere and
     * seeks reliably, so it stands first.
     */
    private static int rankOf(@NotNull String format) {
        if (format.contains("MP3")) {
            return format.contains("VBR") ? 5 : 4;
        }
        if (format.contains("Ogg") || format.contains("Vorbis")) {
            return 3;
        }
        if (format.contains("Flac")) {
            return 2;
        }
        if (format.contains("Audio Coding") || format.contains("AAC")) {
            return 1;
        }
        return 0;
    }

    /** The length in seconds, as the archive writes it: {@code "3726.83"} or {@code "60:39"}. */
    public static long lengthSeconds(@NotNull String length) {
        String text = length.trim();
        if (text.isEmpty()) {
            return 0L;
        }
        if (text.indexOf(':') < 0) {
            try {
                return Math.max(0L, (long) Double.parseDouble(text));
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
        String[] parts = text.split(":");
        long seconds = 0L;
        for (String part : parts) {
            try {
                seconds = seconds * 60L + Math.max(0L, Long.parseLong(part.trim()));
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
        return seconds;
    }

    /** One item of the archive together with its ordered audio tracks when multi-file. */
    public static final class ItemWithTracks {
        @NotNull
        public final ArchiveEpisode episode;
        @NotNull
        public final List<ArchiveTrack> tracks;

        public ItemWithTracks(@NotNull ArchiveEpisode episode, @NotNull List<ArchiveTrack> tracks) {
            this.episode = episode;
            this.tracks = tracks;
        }
    }

    /** Reads the metadata of one item into the episode that the app plays. */
    @Nullable
    public static ArchiveEpisode parseItem(@NotNull String json, @NotNull String station) {
        ItemWithTracks full = parseItemWithTracks(json, station);
        return full != null ? full.episode : null;
    }

    /**
     * Reads the metadata of one item into the episode and, when the item
     * contains multiple playable audio files (e.g. a Live Music Archive
     * concert), its ordered list of selectable tracks.
     */
    @Nullable
    public static ItemWithTracks parseItemWithTracks(@NotNull String json, @NotNull String station) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject metadata = root.optJSONObject("metadata");
            String identifier = metadata != null && !metadata.optString("identifier", "").isEmpty()
                    ? metadata.optString("identifier") : root.optString("identifier", "");
            if (identifier.isEmpty()) {
                return null;
            }
            String title = metadata != null ? HtmlText.text(metadata.optString("title", identifier)) : identifier;
            if (title.isEmpty()) {
                title = identifier;
            }
            JSONArray files = root.optJSONArray("files") != null
                    ? root.getJSONArray("files") : new JSONArray();
            String creator = text(metadata != null ? metadata.opt("creator") : null);
            String cleanCreator = creator == null ? null : HtmlText.text(creator);
            String description = text(metadata != null ? metadata.opt("description") : null);

            List<TrackCandidate> ordered = collectOrderedAudioFiles(files);
            File primary;
            List<ArchiveTrack> tracks;
            if (!ordered.isEmpty()) {
                TrackCandidate first = ordered.get(0);
                primary = new File(first.name, first.lengthSeconds);
                if (ordered.size() > 1) {
                    tracks = new ArrayList<>(ordered.size());
                    for (TrackCandidate candidate : ordered) {
                        String trackTitle = candidate.title != null && !candidate.title.isEmpty()
                                ? HtmlText.text(candidate.title)
                                : cleanTrackNameFromFile(candidate.name);
                        String trackArtist = candidate.creator != null && !candidate.creator.isEmpty()
                                ? HtmlText.text(candidate.creator)
                                : (cleanCreator != null ? cleanCreator : "");
                        String trackAlbum = candidate.album != null && !candidate.album.isEmpty()
                                ? HtmlText.text(candidate.album)
                                : title;
                        tracks.add(new ArchiveTrack(
                                null,
                                trackArtist,
                                trackTitle,
                                trackAlbum,
                                null,
                                null,
                                null,
                                fileUrl(identifier, candidate.name),
                                candidate.lengthSeconds));
                    }
                } else {
                    tracks = Collections.emptyList();
                }
            } else {
                primary = bestAudioFile(files);
                tracks = Collections.emptyList();
            }
            if (primary == null) {
                return null;
            }
            boolean streamOnly = false;
            if (metadata != null) {
                Object restricted = metadata.opt("access-restricted-item");
                streamOnly = "true".equals(restricted);
            }
            long dateMs = broadcastDateMs(identifier);
            if (dateMs == 0L && metadata != null) {
                dateMs = archiveDateMs(text(metadata.opt("date")));
            }
            ArchiveEpisode episode = new ArchiveEpisode(identifier, ArchiveSource.INTERNET_ARCHIVE,
                    station, title,
                    cleanCreator,
                    description == null ? null : HtmlText.text(description),
                    fileUrl(identifier, primary.name), thumbUrl(identifier),
                    primary.lengthSeconds, dateMs, 0L,
                    detailsUrl(identifier), streamOnly);
            return new ItemWithTracks(episode, tracks);
        } catch (Exception e) {
            return null;
        }
    }

    private static final class TrackCandidate {
        @NotNull final String stem;
        @NotNull String name;
        int rank;
        long lengthSeconds;
        @Nullable String title;
        @Nullable String creator;
        @Nullable String album;
        @Nullable String track;
        int discOrder;
        int trackOrder;

        TrackCandidate(@NotNull String stem, @NotNull String name, int rank, long lengthSeconds) {
            this.stem = stem;
            this.name = name;
            this.rank = rank;
            this.lengthSeconds = lengthSeconds;
        }
    }

    private static final Pattern DISC_TRACK_PATTERN =
            Pattern.compile("(?:d|disc|cd)(\\d+)[-_ .]*(?:t|tk|tr|track)?(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRACK_NUM_PATTERN =
            Pattern.compile("(?:^|[^0-9])(?:tk|tr|track|t)(\\d+)(?:[^0-9]|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_NUM_PATTERN =
            Pattern.compile("^(\\d+)(?:\\s*[-._)]\\s*|\\s+)");

    @NotNull
    private static List<TrackCandidate> collectOrderedAudioFiles(@NotNull JSONArray files) {
        Map<String, JSONObject> byName = new HashMap<>();
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.optJSONObject(i);
            if (file == null) continue;
            String name = file.optString("name", "");
            if (!name.isEmpty()) {
                byName.put(name, file);
            }
        }
        Map<String, TrackCandidate> byStem = new LinkedHashMap<>();
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.optJSONObject(i);
            if (file == null) continue;
            String name = file.optString("name", "");
            String format = file.optString("format", "");
            if (name.isEmpty() || !isPlayableAudio(name, format)) {
                continue;
            }
            int rank = rankOf(format);
            long len = lengthSeconds(file.optString("length", ""));
            String original = file.optString("original", "");
            String stemSource = !original.isEmpty() ? original : name;
            String stem = stripExtension(stemSource).toLowerCase(Locale.US);

            TrackCandidate existing = byStem.get(stem);
            if (existing == null) {
                existing = new TrackCandidate(stem, name, rank, len);
                byStem.put(stem, existing);
            } else if (rank > existing.rank) {
                existing.name = name;
                existing.rank = rank;
                if (len > 0L) {
                    existing.lengthSeconds = len;
                }
            } else if (existing.lengthSeconds <= 0L && len > 0L) {
                existing.lengthSeconds = len;
            }
            mergeTrackMetadata(existing, file);
            if (!original.isEmpty()) {
                JSONObject origObj = byName.get(original);
                if (origObj != null) {
                    mergeTrackMetadata(existing, origObj);
                }
            }
        }
        List<TrackCandidate> result = new ArrayList<>(byStem.values());
        for (TrackCandidate candidate : result) {
            assignOrder(candidate);
        }
        Collections.sort(result, (a, b) -> {
            if (a.discOrder != b.discOrder) {
                return Integer.compare(a.discOrder, b.discOrder);
            }
            if (a.trackOrder != b.trackOrder) {
                return Integer.compare(a.trackOrder, b.trackOrder);
            }
            return compareNatural(a.stem, b.stem);
        });
        return result;
    }

    private static void mergeTrackMetadata(@NotNull TrackCandidate target, @NotNull JSONObject file) {
        if (target.title == null) target.title = text(file.opt("title"));
        if (target.creator == null) target.creator = text(file.opt("creator"));
        if (target.album == null) target.album = text(file.opt("album"));
        if (target.track == null) target.track = text(file.opt("track"));
        if (target.lengthSeconds <= 0L) {
            long len = lengthSeconds(file.optString("length", ""));
            if (len > 0L) target.lengthSeconds = len;
        }
    }

    private static void assignOrder(@NotNull TrackCandidate candidate) {
        int disc = Integer.MAX_VALUE;
        int track = Integer.MAX_VALUE;
        String baseName = baseFileName(candidate.stem);
        Matcher dt = DISC_TRACK_PATTERN.matcher(baseName);
        if (dt.find()) {
            disc = parseSafeInt(dt.group(1), Integer.MAX_VALUE);
            track = parseSafeInt(dt.group(2), Integer.MAX_VALUE);
        }
        if (candidate.track != null && !candidate.track.isEmpty()) {
            String raw = candidate.track.trim();
            int slash = raw.indexOf('/');
            if (slash > 0) raw = raw.substring(0, slash).trim();
            int dash = raw.indexOf('-');
            if (dash > 0) {
                int d = parseSafeInt(raw.substring(0, dash).trim(), -1);
                int t = parseSafeInt(raw.substring(dash + 1).trim(), -1);
                if (d >= 0 && t >= 0) {
                    disc = d;
                    track = t;
                }
            } else {
                int t = parseSafeInt(raw, -1);
                if (t >= 0) {
                    track = t;
                    if (disc == Integer.MAX_VALUE) disc = 0;
                }
            }
        }
        if (track == Integer.MAX_VALUE) {
            Matcher tm = TRACK_NUM_PATTERN.matcher(baseName);
            if (tm.find()) {
                track = parseSafeInt(tm.group(1), Integer.MAX_VALUE);
                if (disc == Integer.MAX_VALUE) disc = 0;
            } else {
                Matcher lm = LEADING_NUM_PATTERN.matcher(baseName);
                if (lm.find()) {
                    track = parseSafeInt(lm.group(1), Integer.MAX_VALUE);
                    if (disc == Integer.MAX_VALUE) disc = 0;
                }
            }
        }
        candidate.discOrder = disc;
        candidate.trackOrder = track;
    }

    private static int parseSafeInt(@Nullable String s, int fallback) {
        if (s == null || s.isEmpty()) return fallback;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @NotNull
    private static String stripExtension(@NotNull String name) {
        int dot = name.lastIndexOf('.');
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (dot > slash + 1) {
            return name.substring(0, dot);
        }
        return name;
    }

    @NotNull
    private static String baseFileName(@NotNull String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    @NotNull
    private static String cleanTrackNameFromFile(@NotNull String name) {
        String base = stripExtension(baseFileName(name));
        return base.replace('_', ' ').trim();
    }

    /** Natural numeric string comparison so {@code tk2} sorts before {@code tk10}. */
    private static int compareNatural(@NotNull String a, @NotNull String b) {
        int ia = 0;
        int ib = 0;
        int la = a.length();
        int lb = b.length();
        while (ia < la && ib < lb) {
            char ca = a.charAt(ia);
            char cb = b.charAt(ib);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int ja = ia;
                while (ja < la && Character.isDigit(a.charAt(ja))) ja++;
                int jb = ib;
                while (jb < lb && Character.isDigit(b.charAt(jb))) jb++;
                String na = a.substring(ia, ja).replaceFirst("^0+", "");
                String nb = b.substring(ib, jb).replaceFirst("^0+", "");
                if (na.length() != nb.length()) {
                    return Integer.compare(na.length(), nb.length());
                }
                int cmp = na.compareTo(nb);
                if (cmp != 0) return cmp;
                ia = ja;
                ib = jb;
            } else {
                if (ca != cb) return Character.compare(ca, cb);
                ia++;
                ib++;
            }
        }
        return Integer.compare(la - ia, lb - ib);
    }

    /** True when the collections of the item say that it may only be streamed. */
    private static boolean streamOnly(@NotNull JSONObject doc) {
        JSONArray collections = doc.optJSONArray("collection");
        if (collections == null) {
            return false;
        }
        for (int i = 0; i < collections.length(); i++) {
            if ("stream_only".equals(collections.optString(i, null))) {
                return true;
            }
        }
        return false;
    }

    /** A field of the archive can be one string or many; the app shows one. */
    @Nullable
    private static String text(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            return array.length() > 0 ? array.optString(0, null) : null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /** Encodes the name of a file for a URL, keeping the dots and the dashes. */
    @NotNull
    static String urlEncode(@NotNull String value) {
        return value.replace("%", "%25").replace(" ", "%20").replace("\"", "%22")
                .replace("<", "%3C").replace(">", "%3E").replace("#", "%23")
                .replace("?", "%3F").replace("{", "%7B").replace("}", "%7D");
    }

    /** The seconds of an hour, for tests and for the browse. */
    public static long secondsOfAnHour() {
        return TimeUnit.HOURS.toSeconds(1);
    }
}
