/*
 * Ported from RadioDroid (radiodroid-modern) station/live/metadata/custom/CustomMetadataClient.java.
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Desktop adaptation: Android annotation imports, storage and network glue are
 * provided by the desktop core; the pure logic is kept verbatim where possible.
 */
package net.programmierecke.radiodroid2.station.live.metadata.custom;

import java.io.IOException;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class CustomMetadataClient {
    private static final long MAX_BYTES = 256 * 1024;
    public enum Error { NETWORK, HTTP, FORMAT, SIZE, CONTENT_TYPE }
    public interface Result {
        void receive(CustomMetadataParser.Track track, Error error);
    }

    private CustomMetadataClient() {}

    public static HttpUrl url(String address) {
        HttpUrl url = HttpUrl.parse(address);
        return url != null && url.username().isEmpty() && url.password().isEmpty() ? url : null;
    }

    public static Call fetch(OkHttpClient client, StationMetadataConfig config, Result result) {
        HttpUrl endpoint = url(config.url);
        if (endpoint == null) throw new IllegalArgumentException("Invalid metadata URL");
        Call call = client.newCall(new Request.Builder().url(endpoint)
                .header("Cache-Control", "no-cache").build());
        call.enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException failure) {
                if (!call.isCanceled()) result.receive(null, Error.NETWORK);
            }

            @Override public void onResponse(Call call, Response response) {
                CustomMetadataParser.Track track = null;
                Error error = null;
                try (Response closeable = response) {
                    ResponseBody body = closeable.body();
                    if (!closeable.isSuccessful() || body == null) {
                        error = Error.HTTP;
                    } else if (body.source().request(MAX_BYTES + 1)) {
                        error = Error.SIZE;
                    } else {
                        try {
                            String type = body.contentType() == null ? null
                                    : body.contentType().toString();
                            track = CustomMetadataParser.parse(body.string(), config, type);
                        } catch (Exception invalid) {
                            String message = invalid.getMessage();
                            error = message != null && message.contains("content type")
                                    ? Error.CONTENT_TYPE : Error.FORMAT;
                        }
                    }
                } catch (IOException unavailable) {
                    error = Error.NETWORK;
                }
                if (!call.isCanceled()) result.receive(track, error);
            }
        });
        return call;
    }
}
