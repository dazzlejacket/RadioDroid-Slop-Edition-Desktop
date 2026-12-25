package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;

import org.junit.jupiter.api.Test;

class PlaybackRedirectResolverTest {
    @Test
    void followsAPodcastTrackingChainToTheFinalAudioAddress() throws Exception {
        AtomicInteger redirects = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        for (int i = 1; i <= 7; i++) {
            final int step = i;
            server.createContext("/r" + i, exchange -> {
                redirects.incrementAndGet();
                String location = step == 7 ? "/final.mp3?token=real" : "/r" + (step + 1);
                exchange.getResponseHeaders().add("Location", location);
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            });
        }
        server.createContext("/final.mp3", exchange -> {
            byte[] body = new byte[]{1};
            exchange.getResponseHeaders().add("Content-Type", "audio/mpeg");
            exchange.sendResponseHeaders(206, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String start = "http://127.0.0.1:" + server.getAddress().getPort() + "/r1";
            String resolved = PlaybackRedirectResolver.resolve(new OkHttpClient(), start);
            assertTrue(resolved.endsWith("/final.mp3?token=real"));
            assertEquals(7, redirects.get());
        } finally {
            server.stop(0);
        }
    }
}
