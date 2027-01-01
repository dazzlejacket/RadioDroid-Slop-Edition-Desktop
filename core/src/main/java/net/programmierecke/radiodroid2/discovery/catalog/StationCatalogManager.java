package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

/**
 * Orchestrates all scalable station discovery catalog providers, local JSON
 * caching with periodic TTL refresh, parallel resilient fetching, intelligent
 * deduplication, multi-facet search, and browsable network collections.
 *
 * <p>No external server is required: every provider talks directly to its
 * official public catalog endpoint, and any unavailable provider degrades
 * gracefully to its local cache (or empty list) without affecting other
 * providers or Radio Browser.</p>
 */
public final class StationCatalogManager {

    public static final class ProviderSnapshot {
        @NotNull public final String providerId;
        @NotNull public final String displayName;
        public final int stationCount;
        public final boolean fromCache;
        public final boolean healthy;
        @NotNull public final String errorMessage;

        public ProviderSnapshot(@NotNull String providerId,
                                @NotNull String displayName,
                                int stationCount,
                                boolean fromCache,
                                boolean healthy,
                                @NotNull String errorMessage) {
            this.providerId = providerId;
            this.displayName = displayName;
            this.stationCount = stationCount;
            this.fromCache = fromCache;
            this.healthy = healthy;
            this.errorMessage = errorMessage;
        }
    }

    public static final class CatalogReport {
        @NotNull public final List<NetworkCollection> collections;
        @NotNull public final List<CatalogStation> allStations;
        @NotNull public final List<ProviderSnapshot> providers;
        public final int rawStationCount;
        public final int duplicatesRemoved;

        public CatalogReport(@NotNull List<NetworkCollection> collections,
                             @NotNull List<CatalogStation> allStations,
                             @NotNull List<ProviderSnapshot> providers,
                             int rawStationCount,
                             int duplicatesRemoved) {
            this.collections = Collections.unmodifiableList(collections);
            this.allStations = Collections.unmodifiableList(allStations);
            this.providers = Collections.unmodifiableList(providers);
            this.rawStationCount = rawStationCount;
            this.duplicatesRemoved = duplicatesRemoved;
        }
    }

    private static volatile StationCatalogManager sharedInstance;

    private final List<StationCatalogProvider> providers;
    private final CatalogCacheStore cacheStore;
    private final long ttlMs;
    private final Map<String, List<CatalogStation>> memoryCache = new LinkedHashMap<>();
    private final Map<String, ProviderSnapshot> lastSnapshots = new LinkedHashMap<>();

    public StationCatalogManager(@NotNull List<StationCatalogProvider> providers,
                                 @NotNull CatalogCacheStore cacheStore,
                                 long ttlMs) {
        this.providers = Collections.unmodifiableList(new ArrayList<>(providers));
        this.cacheStore = cacheStore;
        this.ttlMs = ttlMs > 0 ? ttlMs : CatalogCacheStore.DEFAULT_TTL_MS;
    }

    @NotNull
    public static List<StationCatalogProvider> defaultProviders() {
        return Arrays.<StationCatalogProvider>asList(
                new YouRadioCatalogProvider(),
                new RadioBobCatalogProvider(),
                new MiledMusicCatalogProvider(),
                new SomaFmCatalogProvider(),
                new RadioParadiseCatalogProvider(),
                new NtsRadioCatalogProvider(),
                new LautFmCatalogProvider()
        );
    }

    @NotNull
    public static StationCatalogManager getShared(@NotNull File appCacheDir) {
        StationCatalogManager instance = sharedInstance;
        if (instance == null) {
            synchronized (StationCatalogManager.class) {
                instance = sharedInstance;
                if (instance == null) {
                    File dir = new File(appCacheDir, "station_catalogs");
                    instance = new StationCatalogManager(
                            defaultProviders(),
                            new CatalogCacheStore(dir),
                            CatalogCacheStore.DEFAULT_TTL_MS);
                    sharedInstance = instance;
                }
            }
        }
        return instance;
    }

    /**
     * Loads all providers (using fresh local cache when available, or fetching
     * in parallel when stale or {@code forceRefresh} is true).
     */
    @NotNull
    public CatalogReport loadAll(@NotNull OkHttpClient httpClient, boolean forceRefresh) {
        final long now = System.currentTimeMillis();
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(4, Math.max(1, providers.size())));
        List<Future<ProviderResult>> futures = new ArrayList<>();
        try {
            for (final StationCatalogProvider provider : providers) {
                futures.add(pool.submit(new Callable<ProviderResult>() {
                    @Override
                    public ProviderResult call() {
                        return loadProvider(provider, httpClient, forceRefresh, now);
                    }
                }));
            }

            List<NetworkCollection> collections = new ArrayList<>();
            List<CatalogStation> rawAll = new ArrayList<>();
            List<ProviderSnapshot> snapshots = new ArrayList<>();

            for (int i = 0; i < futures.size(); i++) {
                StationCatalogProvider provider = providers.get(i);
                ProviderResult res;
                try {
                    res = futures.get(i).get(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    res = new ProviderResult(
                            Collections.<CatalogStation>emptyList(),
                            new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                                    0, false, false, safeMessage(e)));
                }
                synchronized (this) {
                    if (!res.stations.isEmpty()) {
                        memoryCache.put(provider.getId(), res.stations);
                    }
                    lastSnapshots.put(provider.getId(), res.snapshot);
                }
                snapshots.add(res.snapshot);
                rawAll.addAll(res.stations);
                collections.addAll(provider.buildCollections(res.stations));
            }

            CatalogDeduplicator.DedupeResult<CatalogStation> deduped =
                    CatalogDeduplicator.deduplicateCatalog(rawAll);
            return new CatalogReport(collections, deduped.items, snapshots,
                    deduped.totalInput, deduped.duplicatesRemoved);
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Searches across all cached catalogs (refreshing stale ones if needed)
     * plus optional live remote search providers (such as laut.fm), returning
     * deduplicated results ranked by relevance.
     */
    @NotNull
    public List<CatalogStation> search(@NotNull OkHttpClient httpClient,
                                       @NotNull CatalogSearchQuery query,
                                       boolean allowRemoteRefresh) {
        if (query.isEmpty()) {
            return Collections.emptyList();
        }
        List<CatalogStation> pool = new ArrayList<>();
        if (allowRemoteRefresh) {
            CatalogReport report = loadAll(httpClient, false);
            pool.addAll(report.allStations);
            // Query remote-searchable providers (e.g. laut.fm) without blocking on failures.
            for (StationCatalogProvider provider : providers) {
                try {
                    List<CatalogStation> remoteHits = provider.searchRemote(httpClient, query);
                    if (!remoteHits.isEmpty()) {
                        pool.addAll(remoteHits);
                    }
                } catch (Exception ignored) {
                    // Graceful degradation: ignore unavailable remote search provider.
                }
            }
        } else {
            pool.addAll(readCachedStationsOnly());
        }

        CatalogDeduplicator.DedupeResult<CatalogStation> deduped =
                CatalogDeduplicator.deduplicateCatalog(pool);
        return rankMatches(deduped.items, query);
    }

    /** Fast local-only read of all currently cached stations (zero network I/O). */
    @NotNull
    public List<CatalogStation> readCachedStationsOnly() {
        List<CatalogStation> all = new ArrayList<>();
        for (StationCatalogProvider provider : providers) {
            List<CatalogStation> mem;
            synchronized (this) {
                mem = memoryCache.get(provider.getId());
            }
            if (mem != null) {
                all.addAll(mem);
            } else {
                CatalogCacheStore.CachedCatalog disk = cacheStore.read(provider.getId());
                if (disk != null && !disk.stations.isEmpty()) {
                    synchronized (this) {
                        memoryCache.put(provider.getId(), disk.stations);
                    }
                    all.addAll(disk.stations);
                }
            }
        }
        return CatalogDeduplicator.deduplicateCatalog(all).items;
    }

    @NotNull
    public static List<CatalogStation> rankMatches(@NotNull List<CatalogStation> candidates,
                                                   @NotNull CatalogSearchQuery query) {
        final List<ScoredStation> scored = new ArrayList<>();
        for (CatalogStation station : candidates) {
            int score = query.matchScore(station);
            if (score > 0) {
                scored.add(new ScoredStation(station, score));
            }
        }
        Collections.sort(scored, new Comparator<ScoredStation>() {
            @Override
            public int compare(ScoredStation a, ScoredStation b) {
                int cmp = Integer.compare(b.score, a.score);
                if (cmp != 0) return cmp;
                return a.station.name.compareToIgnoreCase(b.station.name);
            }
        });
        int max = Math.min(query.limit, scored.size());
        List<CatalogStation> out = new ArrayList<>(max);
        for (int i = 0; i < max; i++) {
            out.add(scored.get(i).station);
        }
        return out;
    }

    @NotNull
    private ProviderResult loadProvider(@NotNull StationCatalogProvider provider,
                                        @NotNull OkHttpClient httpClient,
                                        boolean forceRefresh,
                                        long now) {
        CatalogCacheStore.CachedCatalog cached = cacheStore.read(provider.getId());
        if (!forceRefresh && cached != null && !cached.stations.isEmpty() && cached.isFresh(now, ttlMs)) {
            return new ProviderResult(
                    cached.stations,
                    new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                            cached.stations.size(), true, true, ""));
        }

        try {
            List<CatalogStation> fetched = provider.fetchCatalog(httpClient);
            if (!fetched.isEmpty()) {
                cacheStore.write(provider.getId(), now, fetched);
                return new ProviderResult(
                        fetched,
                        new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                                fetched.size(), false, true, ""));
            }
            // Empty remote result: fall back to stale cache if present.
            if (cached != null && !cached.stations.isEmpty()) {
                return new ProviderResult(
                        cached.stations,
                        new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                                cached.stations.size(), true, false, "Empty remote catalog; using cache"));
            }
            return new ProviderResult(
                    Collections.<CatalogStation>emptyList(),
                    new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                            0, false, false, "Empty remote catalog"));
        } catch (Exception e) {
            if (cached != null && !cached.stations.isEmpty()) {
                return new ProviderResult(
                        cached.stations,
                        new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                                cached.stations.size(), true, false, safeMessage(e)));
            }
            return new ProviderResult(
                    Collections.<CatalogStation>emptyList(),
                    new ProviderSnapshot(provider.getId(), provider.getDisplayName(),
                            0, false, false, safeMessage(e)));
        }
    }

    @NotNull
    private static String safeMessage(@Nullable Throwable t) {
        if (t == null) return "Unknown error";
        String msg = t.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? t.getClass().getSimpleName() : msg.trim();
    }

    private static final class ProviderResult {
        final List<CatalogStation> stations;
        final ProviderSnapshot snapshot;

        ProviderResult(List<CatalogStation> stations, ProviderSnapshot snapshot) {
            this.stations = stations;
            this.snapshot = snapshot;
        }
    }

    private static final class ScoredStation {
        final CatalogStation station;
        final int score;

        ScoredStation(CatalogStation station, int score) {
            this.station = station;
            this.score = score;
        }
    }
}
