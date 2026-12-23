/*
 * Ported from RadioDroid (radiodroid-modern)
 * station/live/metadata/srm/SrmProvider.java (SRM phase, 2026-12).
 * Upstream project: https://github.com/morckx/RadioDroid (GPL-3.0).
 * Signature request contract adapted from Chocolate Egg Cream and
 * ShazamIO 0.9.0. Desktop adaptation: no Android dependency; the same
 * endpoint, headers, response bounds and validation rules.
 */
package net.programmierecke.radiodroid2.station.live.metadata.srm;

import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import org.json.JSONArray;
import org.json.JSONObject;

/** Sends one fingerprint window to the Shazam catalogue and validates the answer. */
public final class SrmProvider {
    private final OkHttpClient client;
    private volatile Call inFlight;
    private volatile boolean cancelled;
    public long retryAfterMs;

    public SrmProvider(OkHttpClient client) {
        this.client = client;
    }

    /**
     * Why the last answer was not accepted — "", "ok" or one of
     * "no-track", "no-matches", "match-count", "offset", "skew". The
     * diagnostic tells a signature that the catalogue does not know from
     * one that the answer of the service rejects for another reason.
     */
    public volatile String lastReject = "";

    public void cancel() {
        cancelled = true;
        Call call = inFlight;
        if (call != null) call.cancel();
    }

    /**
     * Recognizes one window. Returns null when the window is silent, when the
     * catalogue has no answer, or when the answer does not validate.
     *
     * @throws Exception when the provider is unreachable or refuses the request
     */
    public SrmConfirmation.Match recognize(SrmPcmTap.Window window) throws Exception {
        String signature;
        try {
            long power = 0;
            for (short sample : window.pcm) power += (long) sample * sample;
            if (cancelled || power / window.pcm.length < 65_536) return null;
            signature = SongRecSignature.fromPcm16Mono(window.pcm, window.rate);
        } finally {
            Arrays.fill(window.pcm, (short) 0);
        }
        JSONObject body = new JSONObject().put("signature", new JSONObject()
                .put("samplems", SrmPcmTap.SECONDS * 1000).put("uri", signature))
                .put("timestamp", System.currentTimeMillis()).put("timezone", "UTC")
                .put("context", new JSONObject()).put("geolocation", new JSONObject());
        String url = "https://amp.shazam.com/discovery/v5/en-US/GB/iphone/-/tag/"
                + UUID.randomUUID() + "/" + UUID.randomUUID()
                + "?sync=true&webv3=true&sampling=true&shazamapiversion=v3&hubv5minorversion=v5.1";
        Call call = client.newCall(new Request.Builder().url(url)
                .header("X-Shazam-Platform", "IPHONE").header("X-Shazam-AppVersion", "14.1.0")
                .header("Accept-Language", "en-US")
                .post(RequestBody.create(body.toString(), MediaType.get("application/json"))).build());
        inFlight = call;
        if (cancelled) call.cancel();
        try (Response response = call.execute()) {
            ResponseBody payload = response.body();
            if (!response.isSuccessful() || payload == null) {
                String retry = response.header("Retry-After");
                if (retry != null && retry.matches("[0-9]{1,6}")) {
                    retryAfterMs = Math.min(3600, Long.parseLong(retry)) * 1000;
                }
                throw new IOException("SRM provider unavailable");
            }
            if (payload.source().request(512 * 1024 + 1)) throw new IOException("SRM response too large");
            return parseRecorded(new JSONObject(payload.string()));
        } finally {
            inFlight = null;
        }
    }

    /** Parses the answer and keeps why it was not accepted, for the log. */
    private SrmConfirmation.Match parseRecorded(JSONObject response) {
        String[] reason = new String[1];
        SrmConfirmation.Match match = parse(response, reason);
        lastReject = reason[0] == null ? "" : reason[0];
        return match;
    }

    /** Parses one answer of the service; the reason goes into reason[0]. */
    static SrmConfirmation.Match parse(JSONObject response) {
        return parse(response, new String[1]);
    }

    static SrmConfirmation.Match parse(JSONObject response, String[] reason) {
        JSONObject track = response.optJSONObject("track");
        JSONArray matches = response.optJSONArray("matches");
        if (track == null) {
            reason[0] = "no-track";
            return null;
        }
        if (matches == null) {
            reason[0] = "no-matches";
            return null;
        }
        if (matches.length() != 1) {
            reason[0] = "match-count:" + matches.length();
            return null;
        }
        JSONObject match = matches.optJSONObject(0);
        if (match == null) {
            reason[0] = "no-match";
            return null;
        }
        String id = track.optString("key", "").trim();
        String artist = track.optString("subtitle", "").trim();
        String title = track.optString("title", "").trim();
        double offset = match.optDouble("offset", Double.NaN);
        if (id.isEmpty() || artist.isEmpty() || title.isEmpty()) {
            reason[0] = "empty-field";
            return null;
        }
        if (offset < 0 || Double.isNaN(offset) || Double.isInfinite(offset)) {
            reason[0] = "offset";
            return null;
        }
        if (Math.abs(match.optDouble("timeskew", 0)) > 0.05
                || Math.abs(match.optDouble("frequencyskew", 0)) > 0.05) {
            reason[0] = "skew:" + match.optDouble("timeskew", 0) + "/"
                    + match.optDouble("frequencyskew", 0);
            return null;
        }
        reason[0] = "ok";
        return new SrmConfirmation.Match(id, artist, title, offset);
    }
}
