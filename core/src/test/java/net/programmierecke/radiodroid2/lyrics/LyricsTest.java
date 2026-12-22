/*
 * Ported from RadioDroid (radiodroid-modern) lyrics package
 * (LyricsMatcher / LrclibProvider / LyricsResult, from xueshi86/RadioDroid,
 * GPL-3.0). Desktop tests of the pure rules.
 */
package net.programmierecke.radiodroid2.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

class LyricsTest {

    private HttpServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private static String body(HttpServer server) {
        return "{\"trackName\":\"Song\",\"artistName\":\"Artist\",\"albumName\":\"Album\"," +
                "\"duration\":180,\"instrumental\":false," +
                "\"plainLyrics\":\"Line one\\nLine two\",\"syncedLyrics\":\"[00:01.00] Line one\\n[00:05.50] Line two\"}";
    }

    @Test
    void matcherNormalizesCasePunctuationAndStationNoise() {
        assertTrue(LyricsMatcher.artistMatches("The Beatles", "the beatles"));
        assertTrue(LyricsMatcher.artistMatches("Artist", "Artist feat. Someone"));
        assertFalse(LyricsMatcher.artistMatches("Artist", "Another Artist"));
        // A feat. entry answers a plain request, not the other way around.
        assertFalse(LyricsMatcher.artistMatches("Artist feat. Someone", "Artist"));

        assertTrue(LyricsMatcher.titleMatches("Song", "Song (Remastered 2011)"));
        assertTrue(LyricsMatcher.titleMatches("Song - Radio Edit", "song"));
        assertTrue(LyricsMatcher.titleMatches("Song (Live)", "Song"));
        // A year that belongs to the title stays.
        assertTrue(LyricsMatcher.titleMatches("1979", "1979"));
        assertFalse(LyricsMatcher.titleMatches("Song", "Different Song"));
        assertFalse(LyricsMatcher.titleMatches("", "Song"));

        assertEquals("song remastered 2011", LyricsMatcher.normalize("Song, Remastered 2011!"));
    }

    @Test
    void resultPrefersPlainLyricsAndStripsTimeCodesWhenOnlySyncedExist() {
        LyricsResult plain = new LyricsResult("A", "T", null,
                "Line one\nLine two", null, false, "lrclib");
        assertEquals("Line one\nLine two", plain.displayText());

        LyricsResult syncedOnly = new LyricsResult("A", "T", null,
                null, "[00:01.00] Line one\n\n[00:05.50] Line two", false, "lrclib");
        assertEquals("Line one\nLine two", syncedOnly.displayText());

        LyricsResult instrumental = new LyricsResult("A", "T", null,
                null, null, true, "lrclib");
        assertEquals("", instrumental.displayText());
        assertEquals("Line one\nLine two",
                LyricsResult.stripTimeCodes("[00:01.00] Line one\n[00:05.50] Line two"));
    }

    @Test
    void providerAsksLrclibAndAcceptsOnlyExactMatches() throws Exception {
        String port = String.valueOf(server.getAddress().getPort());
        server.createContext("/api/get", (exchange) -> {
            String query = exchange.getRequestURI().getQuery();
            byte[] bytes;
            if (query.contains("track_name=Song") && query.contains("artist_name=Artist")) {
                bytes = body(server).getBytes(StandardCharsets.UTF_8);
            } else {
                bytes = "{\"status\":404,\"message\":\"Not Found\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(404, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
                return;
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/api/search", (exchange) -> {
            String list = "[" + body(server) + "," +
                    "{\"trackName\":\"Song\",\"artistName\":\"Other Artist\",\"plainLyrics\":\"wrong\"}]";
            byte[] bytes = list.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        LrclibProvider provider = new LrclibProvider(new OkHttpClient(),
                "http://127.0.0.1:" + port);
        LyricsResult found = provider.fetch("Artist", "Song", 180);
        assertNotNull(found);
        assertEquals("Artist", found.artist);
        assertEquals("Song", found.track);
        assertEquals("Line one\nLine two", found.displayText());
        // The wrong-artist candidate of the search is never accepted, and an
        // unknown track stays without lyrics.
        assertNull(provider.fetch("Nobody", "Unknown Song", null));
    }

    @Test
    void repositoryCachesTheAnswerOfAProvider() throws Exception {
        java.util.concurrent.atomic.AtomicInteger gets = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/api/get", (exchange) -> {
            gets.incrementAndGet();
            byte[] bytes = body(server).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        LrclibProvider local = new LrclibProvider(new OkHttpClient(),
                "http://127.0.0.1:" + server.getAddress().getPort());
        LyricsRepository repository = new LyricsRepository(local);

        LyricsResult first = repository.fetch("Artist", "Song", 180);
        assertNotNull(first);
        assertEquals(1, gets.get());
        LyricsResult second = repository.fetch("Artist", "Song", 180);
        assertNotNull(second);
        assertEquals(1, gets.get(), "the second lookup must come from the cache");
        assertEquals(first.displayText(), second.displayText());
    }

    @Test
    void providerSurvivesUnreachableBase() {
        LrclibProvider provider = new LrclibProvider(new OkHttpClient(),
                "http://127.0.0.1:1");
        try {
            assertNull(provider.fetch("A", "B", null));
        } catch (IOException unreachable) {
            // Throwing for an unreachable provider is also acceptable.
        }
    }
}
