package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * File-backed JSON cache for station discovery providers.
 *
 * <p>Stores each provider's catalog in its own atomic cache file with a
 * {@code fetchedAtMs} timestamp so stale catalogs can be refreshed periodically
 * while still serving cached stations immediately (and offline/on provider
 * outage).</p>
 */
public final class CatalogCacheStore {

    public static final long DEFAULT_TTL_MS = 24L * 60L * 60L * 1000L;

    public static final class CachedCatalog {
        @NotNull public final String providerId;
        public final long fetchedAtMs;
        @NotNull public final List<CatalogStation> stations;

        public CachedCatalog(@NotNull String providerId,
                             long fetchedAtMs,
                             @NotNull List<CatalogStation> stations) {
            this.providerId = providerId;
            this.fetchedAtMs = fetchedAtMs;
            this.stations = Collections.unmodifiableList(stations);
        }

        public boolean isFresh(long nowMs, long ttlMs) {
            return fetchedAtMs > 0 && nowMs >= fetchedAtMs && (nowMs - fetchedAtMs) < ttlMs;
        }
    }

    private final File cacheDir;

    public CatalogCacheStore(@NotNull File cacheDir) {
        this.cacheDir = cacheDir;
    }

    @Nullable
    public CachedCatalog read(@NotNull String providerId) {
        File file = fileFor(providerId);
        if (!file.isFile()) {
            return null;
        }
        try {
            String raw = readUtf8(file);
            JSONObject root = new JSONObject(raw);
            long fetchedAt = root.optLong("fetchedAtMs", 0L);
            JSONArray arr = root.optJSONArray("stations");
            if (arr == null) {
                return null;
            }
            List<CatalogStation> list = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                CatalogStation station = CatalogStation.fromJson(arr.optJSONObject(i));
                if (station != null) {
                    list.add(station);
                }
            }
            return new CachedCatalog(providerId, fetchedAt, list);
        } catch (Exception ignored) {
            return null;
        }
    }

    public boolean write(@NotNull String providerId,
                         long fetchedAtMs,
                         @NotNull List<CatalogStation> stations) {
        try {
            if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                return false;
            }
            JSONObject root = new JSONObject();
            root.put("version", 1);
            root.put("providerId", providerId);
            root.put("fetchedAtMs", fetchedAtMs);
            JSONArray arr = new JSONArray();
            for (CatalogStation station : stations) {
                if (station != null) {
                    arr.put(station.toJson());
                }
            }
            root.put("stations", arr);

            File target = fileFor(providerId);
            File tmp = new File(cacheDir, safeName(providerId) + ".json.tmp");
            byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
                out.flush();
            }
            if (target.exists() && !target.delete()) {
                // Fall back to direct overwrite if rename fails on Windows.
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(bytes);
                    out.flush();
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return true;
            }
            return tmp.renameTo(target);
        } catch (Exception ignored) {
            return false;
        }
    }

    @NotNull
    private File fileFor(@NotNull String providerId) {
        return new File(cacheDir, safeName(providerId) + ".json");
    }

    @NotNull
    private static String safeName(@NotNull String providerId) {
        return providerId.replaceAll("[^A-Za-z0-9_\\-]", "_");
    }

    @NotNull
    private static String readUtf8(@NotNull File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
