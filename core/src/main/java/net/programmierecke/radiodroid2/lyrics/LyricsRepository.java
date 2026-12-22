/*
 * Ported from RadioDroid (radiodroid-modern) lyrics/LyricsRepository.java
 * (itself from xueshi86/RadioDroid, GPL-3.0).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: the provider chain of the desktop holds the LRCLIB
 * provider (the only provider RadioDroid ships); the cache rule (bounded,
 * oldest evicted, a broken provider never stops the chain) is unchanged.
 */
package net.programmierecke.radiodroid2.lyrics;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The lyrics lookup of the app: the providers in order, with a small cache.
 */
public final class LyricsRepository {

    private static final int MAX_CACHE_ENTRIES = 64;

    private final LrclibProvider[] providers;
    private final Map<String, LyricsResult> cache =
            new LinkedHashMap<String, LyricsResult>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, LyricsResult> eldest) {
                    return size() > MAX_CACHE_ENTRIES;
                }
            };

    public LyricsRepository(@NotNull LrclibProvider... providers) {
        this.providers = providers == null ? new LrclibProvider[0] : providers;
    }

    /** The default repository: the LRCLIB provider, as RadioDroid ships it. */
    public static LyricsRepository defaultRepository(@NotNull okhttp3.OkHttpClient client) {
        return new LyricsRepository(new LrclibProvider(client, null));
    }

    /**
     * Looks up the lyrics of one track. Returns null when no provider found
     * the exact track; a provider that fails never stops the chain.
     */
    @Nullable
    public LyricsResult fetch(@NotNull String artist, @NotNull String track,
                              @Nullable Integer durationSeconds) {
        String key = artist + "|" + track + "|" + (durationSeconds == null ? "" : durationSeconds);
        synchronized (cache) {
            LyricsResult cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
        }
        for (LrclibProvider provider : providers) {
            if (provider == null) {
                continue;
            }
            try {
                LyricsResult result = provider.fetch(artist, track, durationSeconds);
                if (result != null) {
                    synchronized (cache) {
                        cache.put(key, result);
                    }
                    return result;
                }
            } catch (IOException unavailable) {
                // A provider that cannot be reached must not stop the chain.
            }
        }
        return null;
    }
}
