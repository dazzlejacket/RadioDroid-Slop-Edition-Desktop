package net.programmierecke.radiodroid2.desktop.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import net.programmierecke.radiodroid2.station.live.metadata.IcyMetadataParser;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Reads live SHOUTcast / Icecast ICY metadata from a stream URL.
 *
 * <p>This is independent of the audio decoder: VLCJ/libVLC plays the audio and
 * this small reader opens a second request with {@code Icy-MetaData: 1},
 * skips the audio bytes announced by {@code icy-metaint}, and decodes only
 * the metadata blocks with RadioDroid's ported {@link IcyMetadataParser}.</p>
 *
 * <p>No total call timeout is applied to the stream request (the RadioVentana
 * failure mode), and stop() cancels the active call. No stream URL is put in
 * any error text.</p>
 */
public final class IcyMetadataReader {

    public interface Listener {
        void onConnected();

        void onStreamInfo(String icyName, String icyBitrate);

        void onStreamTitle(String streamTitle, String streamUrl);

        void onEnded();

        void onError(String message);
    }

    private final OkHttpClient client;
    private volatile boolean running;
    private volatile Call activeCall;
    private Thread worker;
    private long generation;

    public IcyMetadataReader() {
        this(new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .build());
    }

    public IcyMetadataReader(OkHttpClient client) {
        this.client = client;
    }

    public synchronized void start(String streamUrl, Listener listener) {
        // Starting the next stream must never wait for the previous socket to
        // close: on the desktop that wait would sit directly inside the click
        // that changed the station.
        stopWorker(false);
        running = true;
        final long myGeneration = ++generation;
        worker = new Thread(() -> runReader(streamUrl, listener, myGeneration),
                "radiodroid-icy-metadata");
        worker.setDaemon(true);
        worker.start();
    }

    /** Stops the reader and waits briefly for its socket thread during shutdown. */
    public synchronized void stop() {
        stopWorker(true);
    }

    /**
     * Stops the reader without waiting for the network thread. The generation
     * check inside the reader already prevents stale callbacks, so interactive
     * playback changes use this form instead of paying up to hundreds of
     * milliseconds for a stuck socket on the UI thread.
     */
    public synchronized void stopAsync() {
        stopWorker(false);
    }

    private void stopWorker(boolean waitForWorker) {
        running = false;
        generation++;
        Call call = activeCall;
        activeCall = null;
        if (call != null) {
            try {
                call.cancel();
            } catch (Exception ignored) {
            }
        }
        Thread thread = worker;
        worker = null;
        if (thread != null) {
            thread.interrupt();
            if (waitForWorker) {
                try {
                    thread.join(800);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private boolean isCurrent(long myGeneration) {
        return running && generation == myGeneration;
    }

    private void runReader(String streamUrl, Listener listener, long myGeneration) {
        Response response = null;
        Call call = null;
        try {
            Request request = new Request.Builder()
                    .url(streamUrl)
                    .header("Icy-MetaData", "1")
                    .header("Accept", "*/*")
                    .header("User-Agent", "RadioDroidDesktop/1.0")
                    .get()
                    .build();
            call = client.newCall(request);
            if (!isCurrent(myGeneration)) return;
            activeCall = call;
            response = call.execute();
            if (!isCurrent(myGeneration)) return;
            if (!response.isSuccessful()) {
                safeError(listener, myGeneration, "Song information is unavailable for this stream");
                return;
            }
            ResponseBody body = response.body();
            if (body == null) {
                safeEnded(listener, myGeneration);
                return;
            }
            listener.onConnected();
            String icyName = header(response, "icy-name");
            String icyBr = header(response, "icy-br");
            if (!icyName.isEmpty() || !icyBr.isEmpty()) {
                listener.onStreamInfo(icyName, icyBr);
            }

            int metaint = parseInt(header(response, "icy-metaint"));
            if (metaint <= 0 || metaint > 16 * 1024 * 1024) {
                // No ICY in-band metadata. Some streams still start with an
                // ID3v2 tag, which is read (bounded) for a first title.
                readInitialId3(body.byteStream(), listener, myGeneration);
                safeEnded(listener, myGeneration);
                return;
            }

            InputStream input = body.byteStream();
            String lastTitle = "";
            String lastUrl = "";
            byte[] metadata = new byte[4080];
            while (isCurrent(myGeneration)) {
                if (!skipFully(input, metaint)) break;
                int lengthByte = input.read();
                if (lengthByte < 0) break;
                int metadataLength = lengthByte * 16;
                if (metadataLength == 0) continue;
                if (metadataLength > metadata.length) metadataLength = metadata.length;
                if (!readFully(input, metadata, metadataLength)) break;
                Map<String, String> values = IcyMetadataParser.parse(
                        Arrays.copyOf(metadata, metadataLength), null);
                String title = IcyMetadataParser.streamTitle(values);
                String metaUrl = values.containsKey(IcyMetadataParser.KEY_STREAM_URL)
                        ? values.get(IcyMetadataParser.KEY_STREAM_URL) : "";
                if (!title.isEmpty() && !title.equals(lastTitle)) {
                    lastTitle = title;
                    lastUrl = metaUrl != null ? metaUrl : "";
                    if (isCurrent(myGeneration)) {
                        listener.onStreamTitle(title, lastUrl);
                    }
                }
            }
            if (isCurrent(myGeneration)) safeEnded(listener, myGeneration);
        } catch (IOException failure) {
            if (isCurrent(myGeneration)) {
                safeError(listener, myGeneration, "Stream metadata connection was interrupted");
            }
        } catch (Exception failure) {
            if (isCurrent(myGeneration)) {
                safeError(listener, myGeneration, "Stream metadata could not be read");
            }
        } finally {
            if (activeCall == call) activeCall = null;
            if (response != null) {
                try {
                    response.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void readInitialId3(InputStream input, Listener listener, long myGeneration) throws IOException {
        byte[] header = new byte[3];
        int read = 0;
        while (read < 3) {
            int n = input.read(header, read, 3 - read);
            if (n < 0) return;
            read += n;
        }
        if (!isCurrent(myGeneration) || !net.programmierecke.radiodroid2.station.live.metadata
                .Id3MetadataParser.isId3Header(header)) {
            return;
        }
        byte[] rest = new byte[7];
        if (!readFully(input, rest, 7)) return;
        byte[] fullHeader = new byte[10];
        System.arraycopy(header, 0, fullHeader, 0, 3);
        System.arraycopy(rest, 0, fullHeader, 3, 7);
        int size = ((fullHeader[6] & 0x7f) << 21) | ((fullHeader[7] & 0x7f) << 14)
                | ((fullHeader[8] & 0x7f) << 7) | (fullHeader[9] & 0x7f);
        if (size < 0 || size > 512 * 1024) return;
        byte[] tag = new byte[10 + size];
        System.arraycopy(fullHeader, 0, tag, 0, 10);
        if (!readFully(input, tag, 10, size)) return;
        Map<String, String> tags = net.programmierecke.radiodroid2.station.live.metadata
                .Id3MetadataParser.parse(tag);
        String artist = tags.getOrDefault("artist", "");
        String title = tags.getOrDefault("title", "");
        if (!title.isEmpty() && isCurrent(myGeneration)) {
            String combined = artist.isEmpty() ? title : artist + " - " + title;
            listener.onStreamTitle(combined, "");
        }
    }

    private static String header(Response response, String name) {
        String value = response.header(name);
        return value == null ? "" : value.trim();
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (Exception invalid) {
            return 0;
        }
    }

    private static boolean skipFully(InputStream input, int count) throws IOException {
        int remaining = count;
        byte[] buffer = new byte[8192];
        while (remaining > 0) {
            int want = Math.min(buffer.length, remaining);
            int n = input.read(buffer, 0, want);
            if (n < 0) return false;
            remaining -= n;
        }
        return true;
    }

    private static boolean readFully(InputStream input, byte[] buffer, int length) throws IOException {
        return readFully(input, buffer, 0, length);
    }

    private static boolean readFully(InputStream input, byte[] buffer, int offset, int length) throws IOException {
        int position = offset;
        int end = offset + length;
        while (position < end) {
            int n = input.read(buffer, position, end - position);
            if (n < 0) return false;
            position += n;
        }
        return true;
    }

    private void safeEnded(Listener listener, long myGeneration) {
        if (isCurrent(myGeneration)) {
            try {
                listener.onEnded();
            } catch (Exception ignored) {
            }
        }
    }

    private void safeError(Listener listener, long myGeneration, String message) {
        if (isCurrent(myGeneration)) {
            try {
                listener.onError(message);
            } catch (Exception ignored) {
            }
        }
    }
}
