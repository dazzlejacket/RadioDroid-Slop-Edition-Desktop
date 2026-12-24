package net.programmierecke.radiodroid2.desktop.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Downloads station favicons and album artwork into a local cache directory.
 * URLs are hashed for file names and are never written to application logs.
 */
public final class ArtworkService {
    private static final long MAX_BYTES = 6L * 1024 * 1024;

    private final OkHttpClient client;
    private final File cacheDir;

    public ArtworkService(OkHttpClient baseClient, File cacheDir) {
        this.client = baseClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
        this.cacheDir = cacheDir;
        //noinspection ResultOfMethodCallIgnored
        cacheDir.mkdirs();
    }

    public String getCachedPath(String urlString) {
        if (urlString == null || urlString.trim().isEmpty()) return null;
        HttpUrl url = HttpUrl.parse(urlString.trim());
        if (url == null || (!"https".equalsIgnoreCase(url.scheme())
                && !"http".equalsIgnoreCase(url.scheme()))) {
            return null;
        }
        File target = new File(cacheDir, sha256(url.toString()) + ".img");
        return target.isFile() && target.length() > 0 ? target.getAbsolutePath() : null;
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

    public String fetchToCache(String urlString) {
        if (urlString == null || urlString.trim().isEmpty()) return null;
        HttpUrl url = HttpUrl.parse(urlString.trim());
        if (url == null || (!"https".equalsIgnoreCase(url.scheme())
                && !"http".equalsIgnoreCase(url.scheme()))) {
            return null;
        }
        File target = new File(cacheDir, sha256(url.toString()) + ".img");
        if (target.isFile() && target.length() > 0) {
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
            if (body.contentLength() > MAX_BYTES) return null;
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[16 * 1024];
                long total = 0;
                int n;
                while ((n = in.read(buffer)) >= 0) {
                    total += n;
                    if (total > MAX_BYTES) {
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
            return target.getAbsolutePath();
        } catch (Exception failure) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return null;
        }
    }

    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception unavailable) {
            return Integer.toHexString(text.hashCode());
        }
    }
}
