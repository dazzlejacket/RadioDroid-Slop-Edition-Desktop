package net.programmierecke.radiodroid2.archives.wwoz;

import net.programmierecke.radiodroid2.archives.ArchiveEpisode;
import net.programmierecke.radiodroid2.archives.ArchiveHttp;

import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

/** Reads the public two-week stream archive of WWOZ. */
public final class WwozArchiveClient {

    private static final String ARCHIVE_PAGE = "https://wwoz.org/listen/archive/";
    private static final long MAX_BODY_BYTES = 1024L * 1024L;

    private final OkHttpClient httpClient;

    public WwozArchiveClient(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** The playable broadcast segments of the last two weeks. */
    public ArchiveHttp.Outcome<List<ArchiveEpisode>> recentEpisodes() {
        return ArchiveHttp.getText(httpClient, ARCHIVE_PAGE, Collections.<String, String>emptyMap(),
                MAX_BODY_BYTES, body -> {
                    List<ArchiveEpisode> episodes = WwozArchiveHtml.parseArchivePage(body);
                    return episodes.isEmpty()
                            ? ArchiveHttp.<List<ArchiveEpisode>>failure("The archive of WWOZ has no playable broadcasts right now.")
                            : ArchiveHttp.ok(episodes);
                });
    }
}
