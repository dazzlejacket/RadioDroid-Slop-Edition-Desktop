package net.programmierecke.radiodroid2.desktop.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmApiClient;
import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmScrobblePolicy;
import net.programmierecke.radiodroid2.station.live.metadata.listenbrainz.ListenBrainzApiClient;

import okhttp3.OkHttpClient;

/**
 * Desktop scrobbling coordinator.
 *
 * <p>The listening-time and once-per-broadcast rules are the ported
 * {@link LfmScrobblePolicy} of RadioDroid, and the protocol calls go through
 * the ported {@link LfmApiClient} and {@link ListenBrainzApiClient}. This
 * class only connects the policy to the desktop metadata pipeline and reports
 * each result back to the UI/history.</p>
 */
public final class ScrobbleEngine {

    public interface Listener {
        void onScrobbleEvent(ScrobbleEvent event);
    }

    public static final class ScrobbleEvent {
        public final String service;
        public final String action;
        public final String artist;
        public final String title;
        public final String status;
        public final String detail;
        public final long timestampMillis;

        ScrobbleEvent(String service, String action, String artist, String title,
                      String status, String detail) {
            this.service = service;
            this.action = action;
            this.artist = artist;
            this.title = title;
            this.status = status;
            this.detail = detail;
            this.timestampMillis = System.currentTimeMillis();
        }
    }

    public static final class Config {
        public final boolean lastFmEnabled;
        public final String lastFmApiKey;
        public final String lastFmApiSecret;
        public final String lastFmSessionKey;
        public final String lastFmUsername;
        public final boolean listenBrainzEnabled;
        public final String listenBrainzToken;
        public final String listenBrainzUsername;
        public final int minimumListeningSeconds;
        public final String lastFmApiBase;
        public final String listenBrainzApiBase;

        public Config(boolean lastFmEnabled, String lastFmApiKey, String lastFmApiSecret,
                      String lastFmSessionKey, String lastFmUsername,
                      boolean listenBrainzEnabled, String listenBrainzToken,
                      String listenBrainzUsername, int minimumListeningSeconds) {
            this(lastFmEnabled, lastFmApiKey, lastFmApiSecret, lastFmSessionKey, lastFmUsername,
                    listenBrainzEnabled, listenBrainzToken, listenBrainzUsername,
                    minimumListeningSeconds, "", "");
        }

        public Config(boolean lastFmEnabled, String lastFmApiKey, String lastFmApiSecret,
                      String lastFmSessionKey, String lastFmUsername,
                      boolean listenBrainzEnabled, String listenBrainzToken,
                      String listenBrainzUsername, int minimumListeningSeconds,
                      String lastFmApiBase, String listenBrainzApiBase) {
            this.lastFmEnabled = lastFmEnabled;
            this.lastFmApiKey = safe(lastFmApiKey);
            this.lastFmApiSecret = safe(lastFmApiSecret);
            this.lastFmSessionKey = safe(lastFmSessionKey);
            this.lastFmUsername = safe(lastFmUsername);
            this.listenBrainzEnabled = listenBrainzEnabled;
            this.listenBrainzToken = safe(listenBrainzToken);
            this.listenBrainzUsername = safe(listenBrainzUsername);
            this.minimumListeningSeconds = Math.max(1, minimumListeningSeconds);
            this.lastFmApiBase = safe(lastFmApiBase);
            this.listenBrainzApiBase = safe(listenBrainzApiBase);
        }

        private static String safe(String value) {
            return value == null ? "" : value.trim();
        }
    }

    private final Listener listener;
    private final ExecutorService executor;
    private final OkHttpClient apiHttp;

    private LfmScrobblePolicy lfmPolicy;
    private LfmScrobblePolicy lbPolicy;
    private int minimumSeconds = 30;

    private LfmApiClient lfmClient;
    private String lfmSessionKey = "";
    private String lfmUsername = "";
    private boolean lfmEnabled;
    private boolean lfmConfigured;

    private ListenBrainzApiClient lbClient;
    private String lbToken = "";
    private String lbUsername = "";
    private boolean lbEnabled;
    private boolean lbConfigured;

    private String currentArtist = "";
    private String currentTitle = "";
    private String currentAlbum = "";
    private String broadcastId = "";
    private long trackStartedAtSeconds;
    private boolean playing;

    private boolean lfmNowPlayingSent;
    private boolean lbNowPlayingSent;

    public ScrobbleEngine(OkHttpClient baseHttp, Listener listener) {
        this.listener = listener;
        this.apiHttp = baseHttp.newBuilder()
                .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .build();
        this.lfmPolicy = new LfmScrobblePolicy(minimumSeconds);
        this.lbPolicy = new LfmScrobblePolicy(minimumSeconds);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "radiodroid-scrobbler");
            thread.setDaemon(true);
            return thread;
        };
        this.executor = Executors.newFixedThreadPool(2, factory);
    }

    public synchronized void configure(Config config) {
        if (config == null) return;
        boolean minChanged = minimumSeconds != config.minimumListeningSeconds;
        if (minChanged) {
            minimumSeconds = config.minimumListeningSeconds;
            lfmPolicy = new LfmScrobblePolicy(minimumSeconds);
            lbPolicy = new LfmScrobblePolicy(minimumSeconds);
            rearmPolicies(System.currentTimeMillis());
        }

        boolean lfmWasEnabled = lfmEnabled;
        boolean lbWasEnabled = lbEnabled;

        lfmEnabled = config.lastFmEnabled;
        lfmUsername = config.lastFmUsername;
        lfmSessionKey = config.lastFmSessionKey;
        if (!config.lastFmApiKey.isEmpty() && !config.lastFmApiSecret.isEmpty()) {
            String lfmBase = config.lastFmApiBase.isEmpty() ? LfmApiClient.API_BASE : config.lastFmApiBase;
            lfmClient = new LfmApiClient(apiHttp, config.lastFmApiKey, config.lastFmApiSecret, lfmBase);
        } else {
            lfmClient = null;
        }
        lfmConfigured = lfmEnabled && lfmClient != null && !lfmSessionKey.isEmpty();

        lbEnabled = config.listenBrainzEnabled;
        lbUsername = config.listenBrainzUsername;
        lbToken = config.listenBrainzToken;
        if (!lbToken.isEmpty()) {
            String lbBase = config.listenBrainzApiBase.isEmpty()
                    ? ListenBrainzApiClient.DEFAULT_BASE : config.listenBrainzApiBase;
            lbClient = new ListenBrainzApiClient(apiHttp, lbToken, lbBase);
        } else {
            lbClient = null;
        }
        lbConfigured = lbEnabled && lbClient != null && !lbToken.isEmpty();

        if ((lfmWasEnabled && !lfmEnabled) || minChanged) {
            lfmPolicy.reset();
            lfmNowPlayingSent = false;
            rearmPolicy(lfmPolicy);
        }
        if ((lbWasEnabled && !lbEnabled) || minChanged) {
            lbPolicy.reset();
            lbNowPlayingSent = false;
            rearmPolicy(lbPolicy);
        }
        if ((!lfmWasEnabled && lfmEnabled) || (!lbWasEnabled && lbEnabled)) {
            rearmPolicies(System.currentTimeMillis());
        }
    }

    private void rearmPolicies(long now) {
        rearmPolicy(lfmPolicy);
        rearmPolicy(lbPolicy);
        if (playing) {
            lfmPolicy.onPlaybackChanged(true, now);
            lbPolicy.onPlaybackChanged(true, now);
        }
    }

    private void rearmPolicy(LfmScrobblePolicy policy) {
        if (policy == null) return;
        policy.reset();
        if (!currentArtist.isEmpty() || !currentTitle.isEmpty()) {
            policy.onTrackChanged(currentArtist, currentTitle, broadcastId, System.currentTimeMillis());
        }
    }

    public synchronized void onTrackChanged(String artist, String title, String album,
                                            String broadcast, long playedAtMillis, long nowMillis) {
        String newArtist = safe(artist).trim();
        String newTitle = safe(title).trim();
        String newAlbum = safe(album).trim();
        String newBroadcast = safe(broadcast);
        boolean sameTrack = newBroadcast.equals(broadcastId)
                && newArtist.equals(currentArtist) && newTitle.equals(currentTitle);
        if (sameTrack) {
            currentAlbum = newAlbum;
            return;
        }
        currentArtist = newArtist;
        currentTitle = newTitle;
        currentAlbum = newAlbum;
        broadcastId = newBroadcast;
        long start = playedAtMillis > 0 ? playedAtMillis : nowMillis;
        trackStartedAtSeconds = start / 1000L;
        lfmNowPlayingSent = false;
        lbNowPlayingSent = false;
        lfmPolicy.onTrackChanged(currentArtist, currentTitle, broadcastId, nowMillis);
        lbPolicy.onTrackChanged(currentArtist, currentTitle, broadcastId, nowMillis);
    }

    public synchronized void onPlaybackChanged(boolean isPlaying, long nowMillis) {
        playing = isPlaying;
        lfmPolicy.onPlaybackChanged(isPlaying, nowMillis);
        lbPolicy.onPlaybackChanged(isPlaying, nowMillis);
    }

    public synchronized int getListenedSeconds() {
        return (int) Math.max(lfmPolicy.getListenedSeconds(), lbPolicy.getListenedSeconds());
    }

    public synchronized int getMinimumListeningSeconds() {
        return minimumSeconds;
    }

    public synchronized boolean isLastFmConfigured() {
        return lfmConfigured;
    }

    public synchronized boolean isListenBrainzConfigured() {
        return lbConfigured;
    }

    public synchronized void reset() {
        currentArtist = "";
        currentTitle = "";
        currentAlbum = "";
        broadcastId = "";
        trackStartedAtSeconds = 0;
        lfmNowPlayingSent = false;
        lbNowPlayingSent = false;
        lfmPolicy.reset();
        lbPolicy.reset();
    }

    /**
     * Called once per second by the backend while a station is selected. It
     * accumulates listened time for both policies even while a service is
     * disabled, and dispatches all network work asynchronously.
     */
    public void tick(long nowMillis) {
        List<Runnable> tasks = new ArrayList<>();
        synchronized (this) {
            LfmScrobblePolicy.Decision lfmDecision = lfmPolicy.evaluate(nowMillis);
            LfmScrobblePolicy.Decision lbDecision = lbPolicy.evaluate(nowMillis);
            if (playing && !currentArtist.isEmpty() && !currentTitle.isEmpty()) {
                if (lfmConfigured) {
                    if (!lfmNowPlayingSent) {
                        lfmNowPlayingSent = true;
                        final LfmApiClient client = lfmClient;
                        final String session = lfmSessionKey;
                        final String artist = currentArtist;
                        final String title = currentTitle;
                        final String album = currentAlbum;
                        final long started = trackStartedAtSeconds;
                        tasks.add(() -> sendLfmNowPlaying(client, session, artist, title, album, started));
                    }
                    if (lfmDecision == LfmScrobblePolicy.Decision.READY) {
                        lfmPolicy.markScrobbled();
                        final LfmApiClient client = lfmClient;
                        final String session = lfmSessionKey;
                        final String artist = currentArtist;
                        final String title = currentTitle;
                        final String album = currentAlbum;
                        final long started = trackStartedAtSeconds;
                        tasks.add(() -> sendLfmScrobble(client, session, artist, title, album, started));
                    }
                }
                if (lbConfigured) {
                    if (!lbNowPlayingSent) {
                        lbNowPlayingSent = true;
                        final ListenBrainzApiClient client = lbClient;
                        final String artist = currentArtist;
                        final String title = currentTitle;
                        final String album = currentAlbum;
                        tasks.add(() -> sendLbNowPlaying(client, artist, title, album));
                    }
                    if (lbDecision == LfmScrobblePolicy.Decision.READY) {
                        lbPolicy.markScrobbled();
                        final ListenBrainzApiClient client = lbClient;
                        final String artist = currentArtist;
                        final String title = currentTitle;
                        final String album = currentAlbum;
                        final long started = trackStartedAtSeconds;
                        tasks.add(() -> sendLbListen(client, artist, title, album, started));
                    }
                }
            }
        }
        for (Runnable task : tasks) {
            try {
                executor.execute(task);
            } catch (Exception rejected) {
                // Engine shut down; nothing to send.
            }
        }
    }

    private void sendLfmNowPlaying(LfmApiClient client, String session, String artist,
                                   String title, String album, long started) {
        boolean accepted;
        try {
            accepted = client.updateNowPlaying(session, artist, title, album, started, 0);
        } catch (Exception failure) {
            accepted = false;
        }
        emit("Last.fm", "Now playing", artist, title,
                accepted ? "accepted" : "failed",
                accepted ? "Now playing accepted" : "Last.fm rejected the request or was unreachable");
    }

    private void sendLfmScrobble(LfmApiClient client, String session, String artist,
                                 String title, String album, long started) {
        boolean accepted;
        try {
            accepted = client.scrobble(session, artist, title, album, started, 0);
        } catch (Exception failure) {
            accepted = false;
        }
        emit("Last.fm", "Scrobble", artist, title,
                accepted ? "accepted" : "failed",
                accepted ? "Scrobble accepted" : "Last.fm rejected the request or was unreachable");
    }

    private void sendLbNowPlaying(ListenBrainzApiClient client, String artist,
                                  String title, String album) {
        boolean accepted;
        try {
            accepted = client.submitPlayingNow(artist, title, album);
        } catch (Exception failure) {
            accepted = false;
        }
        emit("ListenBrainz", "Now playing", artist, title,
                accepted ? "accepted" : "failed",
                accepted ? "Now playing accepted" : "ListenBrainz rejected the request or was unreachable");
    }

    private void sendLbListen(ListenBrainzApiClient client, String artist, String title,
                              String album, long started) {
        boolean accepted;
        try {
            accepted = client.submitSingle(artist, title, album, started);
        } catch (Exception failure) {
            accepted = false;
        }
        emit("ListenBrainz", "Scrobble", artist, title,
                accepted ? "accepted" : "failed",
                accepted ? "Listen accepted" : "ListenBrainz rejected the request or was unreachable");
    }

    private void emit(String service, String action, String artist, String title,
                      String status, String detail) {
        try {
            listener.onScrobbleEvent(new ScrobbleEvent(service, action, artist, title, status, detail));
        } catch (Exception ignored) {
        }
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
