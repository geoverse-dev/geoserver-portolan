package io.multivers.geoserver.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.portolan.RegistryCatalogEntry;
import com.sun.net.httpserver.HttpServer;

class PortolanDiscoveryServiceTest {
    @TempDir
    Path directory;

    @Test
    void adaptsRegistryAndDirectCatalogSourcesToTheSameDocumentModel() throws Exception {
        byte[] catalog = "{\"type\":\"Catalog\",\"id\":\"direct\",\"title\":\"Direct catalog\",\"links\":[]}".getBytes();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/catalog.json", exchange -> {
            exchange.sendResponseHeaders(200, catalog.length);
            try (var output = exchange.getResponseBody()) {
                output.write(catalog);
            }
        });
        server.start();
        PortolanSourceRepository sources = new PortolanSourceRepository(directory);
        sources.add(new PortolanCatalogSource(
                "direct",
                "Direct",
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/catalog.json"),
                PortolanSourceType.CATALOG,
                true,
                false,
                null,
                null,
                null));
        PortolanDiscoveryService discovery = new PortolanDiscoveryService(
                sources,
                new PortolanCatalogBrowser(),
                url -> List.of(new RegistryCatalogEntry(
                        "demo", "https://example.test/catalog.json", "Demo catalog", "valid")));

        try {
            PortolanBrowserDocument registry = discovery.openSource("portolan-registry");
            PortolanBrowserDocument direct = discovery.openSource("direct");

            assertEquals("Demo catalog", registry.children().get(0).title());
            assertEquals("Direct catalog", direct.title());
            assertEquals(direct, discovery.openSource("direct"));
            assertEquals("Direct catalog", discovery.refresh(direct.href()).title());
            assertEquals(3, discovery.sources().size());
            assertEquals(1, discovery.search(registry, "demo").size());
            assertEquals(0, discovery.search(registry, "missing").size());
            assertEquals(registry.children(), discovery.search(registry, ""));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsUnknownAndDisabledSources() {
        PortolanSourceRepository sources = new PortolanSourceRepository(directory);
        sources.setEnabled("geomermaids", false);
        PortolanDiscoveryService discovery = new PortolanDiscoveryService(
                sources, new PortolanCatalogBrowser(), url -> List.of());

        assertThrows(IllegalArgumentException.class, () -> discovery.openSource("missing"));
        assertThrows(IllegalStateException.class, () -> discovery.openSource("geomermaids"));
    }
}
