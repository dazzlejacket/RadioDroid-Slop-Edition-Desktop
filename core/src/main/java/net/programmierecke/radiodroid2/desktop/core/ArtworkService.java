package net.programmierecke.radiodroid2.desktop.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Downloads station favicons and album artwork into a local cache directory
 * with automatic LRU disk-size capping (default 200 MB) and orphaned temp-file
 * cleanup. URLs are hashed for file names and never written to logs.
 */
public final class ArtworkService {
    private static final long MAX_ITEM_BYTES = 6L * 1024 * 1024;
    public static final long DEFAULT_MAX_CACHE_BYTES = 200L * 1024 * 1024;

    private final OkHttpClient client;
    private final File cacheDir;
    private final long maxCacheBytes;
    private final Object pruneLock = new Object();

    public ArtworkService(OkHttpClient baseClient, File cacheDir) {
        this(baseClient, cacheDir, DEFAULT_MAX_CACHE_BYTES);
    }

    public ArtworkService(OkHttpClient baseClient, File cacheDir, long maxCacheBytes) {
        this.client = baseClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
        this.cacheDir = cacheDir;
        this.maxCacheBytes = Math.max(1024L, maxCacheBytes);
        //noinspection ResultOfMethodCallIgnored
        cacheDir.mkdirs();
        cleanupOrphanedParts();
        enforceCap();
    }

    public long getMaxCacheBytes() {
        return maxCacheBytes;
    }

    public String getCachedPath(String urlString) {
        if (urlString == null || urlString.trim().isEmpty()) return null;
        HttpUrl url = HttpUrl.parse(urlString.trim());
        if (url == null || (!"https".equalsIgnoreCase(url.scheme())
                && !"http".equalsIgnoreCase(url.scheme()))) {
            return null;
        }
        File target = new File(cacheDir, sha256(url.toString()) + ".img");
        if (target.isFile() && target.length() > 0) {
            // Touch mtime so LRU eviction keeps frequently viewed station/album art.
            //noinspection ResultOfMethodCallIgnored
            target.setLastModified(System.currentTimeMillis());
            return target.getAbsolutePath();
        }
        return null;
    }

    public long getCacheSizeBytes() {
        long total = 0L;
        File[] files = cacheDir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile()) total += f.length();
            }
        }
        return total;
    }

    public long clearCache() {
        synchronized (pruneLock) {
            long freed = 0L;
            File[] files = cacheDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile()) {
                        long len = f.length();
                        if (f.delete()) freed += len;
                    }
                }
            }
            return freed;
        }
    }

    /**
     * Evicts least-recently-used cached images whenever total disk usage
     * exceeds {@link #maxCacheBytes}. Returns the number of bytes freed.
     */
    public long enforceCap() {
        synchronized (pruneLock) {
            File[] all = cacheDir.listFiles();
            if (all == null || all.length == 0) {
                return 0L;
            }
            List<File> images = new ArrayList<>();
            long total = 0L;
            for (File f : all) {
                if (!f.isFile()) continue;
                if (f.getName().endsWith(".part")) {
                    continue;
                }
                images.add(f);
                total += f.length();
            }
            if (total <= maxCacheBytes) {
                return 0L;
            }
            File[] sorted = images.toArray(new File[0]);
            Arrays.sort(sorted, Comparator.comparingLong(File::lastModified));
            long freed = 0L;
            for (File f : sorted) {
                if (total <= maxCacheBytes) break;
                long len = f.length();
                if (f.delete()) {
                    total -= len;
                    freed += len;
                }
            }
            return freed;
        }
    }

    private void cleanupOrphanedParts() {
        File[] files = cacheDir.listFiles();
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - 60_000L;
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".part") && f.lastModified() < cutoff) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    public String fetchToCache(String urlString) {
        if (urlString == null || urlString.trim().isEmpty()) return null;
        HttpUrl url = HttpUrl.parse(urlString.trim());
        if (url == null || (!"https".equalsIgnoreCase(url.scheme())
                && !"http".equalsIgnoreCase(url.scheme()))) {
            return null;
        }
        File target = new File(cacheDir, sha256(url.toString()) + ".img");
        if (target.isFile() && target.length() > 0) {
            //noinspection ResultOfMethodCallIgnored
            target.setLastModified(System.currentTimeMillis());
            return target.getAbsolutePath();
        }
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "RadioDroidDesktop/1.0")
                .header("Accept", "image/*,*/*;q=0.5")
                .get()
                .build();
        File temp = new File(cacheDir, target.getName() + ".part");
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            ResponseBody body = response.body();
            String type = response.header("Content-Type", "");
            if (type != null && type.toLowerCase().startsWith("text/html")) return null;
            if (body.contentLength() > MAX_ITEM_BYTES) return null;
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[16 * 1024];
                long total = 0;
                int n;
                while ((n = in.read(buffer)) >= 0) {
                    total += n;
                    if (total > MAX_ITEM_BYTES) {
                        out.close();
                        //noinspection ResultOfMethodCallIgnored
                        temp.delete();
                        return null;
                    }
                    out.write(buffer, 0, n);
                }
            }
            if (temp.length() == 0) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                return null;
            }
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            if (!temp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                return null;
            }
            //noinspection ResultOfMethodCallIgnored
            target.setLastModified(System.currentTimeMillis());
            enforceCap();
            return target.getAbsolutePath();
        } catch (Exception ignored) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return null;
        }
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
