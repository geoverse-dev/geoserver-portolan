package dev.geoverse.geoserver.portolan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.geoverse.portolan.PortolanCatalog;
import dev.geoverse.portolan.StacReaderBackend;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.geoserver.catalog.Catalog;
import org.geoserver.catalog.LayerInfo;
import org.geoserver.catalog.MetadataMap;
import org.geoserver.catalog.NamespaceInfo;
import org.geoserver.catalog.ResourceInfo;
import org.geoserver.catalog.WorkspaceInfo;
import org.geotools.geometry.jts.ReferencedEnvelope;
import org.junit.Test;

/** Produces deterministic catalog ZIPs and verifies that the Java SDK can reopen them. */
public class PortolanCatalogExportAcceptanceTest {
    @Test
    public void writesReopenableStrictAndStacCatalogs() throws Exception {
        Path output = outputDirectory();
        Catalog catalog = catalog();

        Path strict = write(
                output.resolve("strict"),
                new PortolanCatalogExporter(catalog).export(request(PortolanExportMode.PORTOLAN_0_3_0)));
        Path stac = write(
                output.resolve("stac"), new PortolanCatalogExporter(catalog).export(request(PortolanExportMode.STAC)));

        assertCatalog(strict, true);
        assertCatalog(stac, false);
    }

    private static PortolanExportRequest request(PortolanExportMode mode) {
        boolean strict = mode == PortolanExportMode.PORTOLAN_0_3_0;
        return new PortolanExportRequest(
                List.of("public"),
                URI.create("https://geo.example/geoserver/"),
                mode,
                true,
                true,
                true,
                strict ? "Example producer" : "",
                strict ? "CC-BY-4.0" : "");
    }

    private static Path write(Path directory, PortolanExportResult result) throws IOException {
        Files.createDirectories(directory);
        Files.write(directory.resolve("catalog.zip"), result.content());
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(result.content()))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                Path target = directory.resolve(entry.getName()).normalize();
                if (!target.startsWith(directory)) {
                    throw new IllegalStateException("ZIP entry escapes its output directory: " + entry.getName());
                }
                Files.createDirectories(target.getParent());
                Files.copy(input, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return directory;
    }

    private static void assertCatalog(Path directory, boolean strict) throws IOException {
        PortolanCatalog root = PortolanCatalog.open(directory.resolve("catalog.json"), StacReaderBackend.LIGHTWEIGHT);
        assertEquals("geoserver", root.id());
        assertEquals(1, root.collections().size());
        String collection = Files.readString(directory.resolve("public/roads/collection.json"));
        assertTrue(collection.contains("https://data.example/roads.parquet"));
        assertEquals(strict, collection.contains("schemas.portolan-sdi.org/portolan/v0.3.0/schema.json"));
    }

    private static Path outputDirectory() throws IOException {
        String configured = System.getProperty("portolan.export.output");
        if (configured == null || configured.isBlank()) {
            return Files.createTempDirectory("portolan-export-acceptance-");
        }
        Path output = Path.of(configured).toAbsolutePath().normalize();
        Files.createDirectories(output);
        return output;
    }

    private static Catalog catalog() {
        WorkspaceInfo workspace = mock(WorkspaceInfo.class);
        when(workspace.getName()).thenReturn("public");
        Catalog catalog = mock(Catalog.class);
        LayerInfo layer = layer();
        when(catalog.getWorkspaceByName("public")).thenReturn(workspace);
        when(catalog.getLayers()).thenReturn(List.of(layer));
        return catalog;
    }

    private static LayerInfo layer() {
        NamespaceInfo namespace = mock(NamespaceInfo.class);
        when(namespace.getPrefix()).thenReturn("public");
        ResourceInfo resource = mock(ResourceInfo.class);
        when(resource.getName()).thenReturn("roads");
        when(resource.getTitle()).thenReturn("Road network");
        when(resource.getAbstract()).thenReturn("Published roads");
        when(resource.getNamespace()).thenReturn(namespace);
        when(resource.getLatLonBoundingBox()).thenReturn(new ReferencedEnvelope(-10, 10, -5, 5, null));
        MetadataMap metadata = new MetadataMap();
        metadata.put(PortolanProvisioner.METADATA_ASSET, "https://data.example/roads.parquet");
        when(resource.getMetadata()).thenReturn(metadata);
        LayerInfo layer = mock(LayerInfo.class);
        when(layer.getResource()).thenReturn(resource);
        when(layer.enabled()).thenReturn(true);
        return layer;
    }
}
