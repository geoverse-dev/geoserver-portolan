package io.multivers.geoserver.portolan.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PortolanThumbnailFetcherTest {
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        System.setProperty("GEOSERVER_PORTOLAN_ALLOW_PRIVATE_NETWORKS", "true");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/image", exchange -> respond(exchange, 200, "image/png; charset=binary", "png"));
        server.createContext("/text", exchange -> respond(exchange, 200, "text/plain", "not an image"));
        server.createContext("/missing", exchange -> respond(exchange, 404, "text/plain", "missing"));
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        System.clearProperty("GEOSERVER_PORTOLAN_ALLOW_PRIVATE_NETWORKS");
    }

    @Test
    void returnsDataUriForSupportedSmallImage() {
        assertEquals("data:image/png;base64,cG5n", PortolanThumbnailFetcher.fetch(uri("/image")));
    }

    @Test
    void rejectsMissingUnsupportedAndInvalidSources() {
        assertNull(PortolanThumbnailFetcher.fetch(null));
        assertNull(PortolanThumbnailFetcher.fetch(uri("/text")));
        assertNull(PortolanThumbnailFetcher.fetch(uri("/missing")));
        assertNull(PortolanThumbnailFetcher.fetch(URI.create("file:///tmp/image.png")));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
