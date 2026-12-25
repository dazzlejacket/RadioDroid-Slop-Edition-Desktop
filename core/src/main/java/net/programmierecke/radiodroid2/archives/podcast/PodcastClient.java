package net.programmierecke.radiodroid2.archives.podcast;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveHttp;

import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

/** Reads one public podcast feed of a station. */
public final class PodcastClient {

    private static final long MAX_BODY_BYTES = 3L * 1024L * 1024L;

    private final OkHttpClient httpClient;

    public PodcastClient(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** The episodes of one feed, exactly as the feed publishes them. */
    public ArchiveHttp.Outcome<List<ArchiveEpisode>> episodes(PodcastFeed.Definition definition) {
        return ArchiveHttp.getText(httpClient, definition.feedUrl, Collections.<String, String>emptyMap(),
                MAX_BODY_BYTES, body -> {
                    List<ArchiveEpisode> episodes = PodcastFeed.parse(body, definition);
                    return episodes.isEmpty()
                            ? ArchiveHttp.<List<ArchiveEpisode>>failure("This feed has no playable episodes.")
                            : ArchiveHttp.ok(episodes);
                });
    }
}
