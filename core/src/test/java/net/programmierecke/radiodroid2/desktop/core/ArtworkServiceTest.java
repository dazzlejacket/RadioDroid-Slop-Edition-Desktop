package net.programmierecke.radiodroid2.desktop.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Path;

import okhttp3.OkHttpClient;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArtworkServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void cachesArtworkAndRejectsHtmlErrorPages() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] image = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        server.createContext("/cover.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, image.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(image);
            }
        });
        server.createContext("/error", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            byte[] html = "<html>blocked</html>".getBytes();
            exchange.sendResponseHeaders(200, html.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(html);
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            File cache = tempDir.resolve("artwork").toFile();
            ArtworkService service = new ArtworkService(new OkHttpClient(), cache);
            String path = service.fetchToCache("http://127.0.0.1:" + port + "/cover.png");
            assertNotNull(path);
            File cached = new File(path);
            assertTrue(cached.isFile());
            assertEquals(image.length, cached.length());
            // A second call returns the cached file without another download
            // (still valid even if the server is later stopped).
            assertEquals(path, service.fetchToCache("http://127.0.0.1:" + port + "/cover.png"));
            assertNull(service.fetchToCache("http://127.0.0.1:" + port + "/error"));
            assertNull(service.fetchToCache("file:///C:/secret.png"));
            assertNull(service.fetchToCache(""));
        } finally {
            server.stop(0);
        }
    }
}
