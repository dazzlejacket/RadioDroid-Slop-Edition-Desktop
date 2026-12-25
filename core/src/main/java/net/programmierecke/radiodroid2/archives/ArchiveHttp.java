package net.programmierecke.radiodroid2.archives;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The small, bounded HTTP read shared by the archive connectors.
 *
 * <p>The connectors differ in what a page means, not in how a page is read:
 * one GET, a small ceiling on the answer, UTF-8 text, and a listener-facing
 * failure rather than a raw network exception. That one decision lives here.</p>
 */
public final class ArchiveHttp {

    private ArchiveHttp() {
    }

    /** The outcome of one request. */
    public static final class Outcome<T> {
        public final boolean successful;
        public final T value;
        public final String errorMessage;

        private Outcome(boolean successful, T value, String errorMessage) {
            this.successful = successful;
            this.value = value;
            this.errorMessage = errorMessage;
        }
    }

    public interface BodyReader<T> {
        Outcome<T> read(String body);
    }

    public static <T> Outcome<T> ok(T value) {
        return new Outcome<>(true, value, null);
    }

    public static <T> Outcome<T> failure(String message) {
        return new Outcome<>(false, null, message);
    }

    /** One GET of UTF-8 text, bounded so a broken answer cannot fill memory. */
    public static <T> Outcome<T> getText(OkHttpClient httpClient, String address,
                                         Map<String, String> headers, long maxBytes,
                                         BodyReader<T> reader) {
        Request.Builder request = new Request.Builder()
                .url(address)
                .header("User-Agent", "RadioDroid/0.87 (archives; https://github.com/morckx/RadioDroid)");
        if (headers != null) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                if (header.getKey() != null && header.getValue() != null) {
                    request.header(header.getKey(), header.getValue());
                }
            }
        }
        try (Response response = httpClient.newCall(request.build()).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                return failure("The archive could not be reached.");
            }
            byte[] bytes = readCapped(body.byteStream(), maxBytes);
            if (bytes == null) {
                return failure("The answer of the archive was too large.");
            }
            return reader.read(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException e) {
            return failure("The archive could not be reached.");
        }
    }

    /** Reads a stream up to a bound; {@code null} when the stream is larger. */
    private static byte[] readCapped(InputStream input, long maxBytes) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        long total = 0L;
        int read;
        while ((read = input.read(buffer)) > 0) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            bytes.write(buffer, 0, read);
        }
        return bytes.toByteArray();
    }
}
