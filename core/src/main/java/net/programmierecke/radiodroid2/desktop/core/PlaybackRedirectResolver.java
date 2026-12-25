package net.programmierecke.radiodroid2.desktop.core;

import java.io.IOException;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Resolves the redirect chain of a finite recording before libVLC opens it.
 * VLC follows fewer redirects than the podcast tracking chains of public
 * radio; OkHttp follows the chain once here and hands the real audio address
 * to the player. No address is invented: the result is the final request URL
 * the server itself led to.
 */
public final class PlaybackRedirectResolver {
    private PlaybackRedirectResolver() {
    }

    /** The final address of a recording, after the redirects the server publishes. */
    public static String resolve(OkHttpClient client, String address) throws IOException {
        Request request = new Request.Builder()
                .url(address)
                .header("Range", "bytes=0-0")
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code());
            }
            return response.request().url().toString();
        }
    }
}
