package net.programmierecke.radiodroid2.discovery.catalog;

import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Shared bounded HTTP helper for catalog discovery providers.
 * Always reuses the app's shared OkHttpClient (per AGENTS.md).
 */
final class CatalogHttp {

    static final int DEFAULT_TIMEOUT_SECONDS = 15;
    static final int MAX_CATALOG_BYTES = 8 * 1024 * 1024; // 8 MB (YouRadio all-stations is ~3.5 MB)

    private CatalogHttp() {
    }

    @NotNull
    static String get(@NotNull OkHttpClient httpClient,
                      @NotNull String url,
                      int maxBytes) throws IOException {
        OkHttpClient bounded = httpClient.newBuilder()
                .connectTimeout(DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/html;q=0.9, */*;q=0.1")
                .header("User-Agent", "RadioDroid/1.0")
                .build();
        Call call = bounded.newCall(request);
        try (Response response = call.execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                throw new IOException("HTTP " + response.code() + " for " + url);
            }
            long declared = body.contentLength();
            if (declared > maxBytes) {
                throw new IOException("Catalog response too large (" + declared + " bytes)");
            }
            try (InputStream in = body.byteStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int read;
                int total = 0;
                while ((read = in.read(buf)) != -1) {
                    total += read;
                    if (total > maxBytes) {
                        throw new IOException("Catalog response exceeded " + maxBytes + " bytes");
                    }
                    out.write(buf, 0, read);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }
}
