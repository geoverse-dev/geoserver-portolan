package dev.geoverse.geoserver.portolan;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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

public class PortolanCatalogExporterTest {
    @Test
    public void exportsSelectedWorkspacesAsFlexibleStacWithWfsAndWms() throws Exception {
        Catalog catalog = catalog("public", layer("public", "roads", null));
        PortolanExportRequest request = new PortolanExportRequest(
                List.of("public"),
                URI.create("https://geo.example/geoserver/"),
                PortolanExportMode.STAC,
                true,
                true,
                true,
                "",
                "");

        PortolanExportResult result = new PortolanCatalogExporter(catalog).export(request);
        Map<String, String> files = unzip(result.content());

        assertTrue(files.keySet()
                .containsAll(List.of(
                        "catalog.json",
                        "README.md",
                        "AGENTS.md",
                        "public/catalog.json",
                        "public/roads/collection.json")));
        String collection = files.get("public/roads/collection.json");
        assertTrue(collection.contains("\"stac_version\":\"1.1.0\""));
        assertTrue(collection.contains("request=GetFeature"));
        assertTrue(collection.contains("request=GetMap"));
        assertFalse(collection.contains("schemas.portolan-sdi.org"));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    public void strictExportDelegatesWritingAndIncludesOnlyPublicPortolanSources() throws Exception {
        ResourceInfo roads =
                layer("public", "roads", "https://data.example/roads.parquet").getResource();
        LayerInfo roadsLayer = mock(LayerInfo.class);
        when(roadsLayer.getResource()).thenReturn(roads);
        when(roadsLayer.enabled()).thenReturn(true);
        Catalog catalog = catalog("public", roadsLayer);
        PortolanExportRequest request = new PortolanExportRequest(
                List.of("public"),
                URI.create("https://geo.example/geoserver/"),
                PortolanExportMode.PORTOLAN_0_3_0,
                true,
                true,
                true,
                "Example producer",
                "CC-BY-4.0");

        PortolanExportResult result = new PortolanCatalogExporter(catalog).export(request);
        Map<String, String> files = unzip(result.content());

        assertTrue(files.get("catalog.json").contains("https://schemas.portolan-sdi.org/portolan/v0.3.0/schema.json"));
        String collection = files.get("public/roads/collection.json");
        assertTrue(collection.contains("https://data.example/roads.parquet"));
        assertTrue(collection.contains("application/vnd.apache.parquet"));
        assertTrue(collection.contains("request=GetCapabilities"));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    public void rejectsStrictExportWhenALayerHasNoPortolanAsset() {
        Catalog catalog = catalog("public", layer("public", "roads", null));
        PortolanExportRequest request = new PortolanExportRequest(
                List.of("public"),
                URI.create("https://geo.example/geoserver/"),
                PortolanExportMode.PORTOLAN_0_3_0,
                true,
                true,
                true,
                "Example producer",
                "CC-BY-4.0");

        try {
            new PortolanCatalogExporter(catalog).export(request);
        } catch (IllegalArgumentException exception) {
            assertTrue(exception.getMessage().contains("roads"));
            return;
        }
        throw new AssertionError("Expected strict export to reject a layer without a Portolan asset");
    }

    @Test
    public void neverExportsPrivateOrLocalSourceLocations() throws Exception {
        Catalog catalog = catalog("public", layer("public", "roads", "file:///srv/private/roads.parquet"));
        PortolanExportRequest request = new PortolanExportRequest(
                List.of("public"),
                URI.create("https://geo.example/geoserver/"),
                PortolanExportMode.STAC,
                false,
                false,
                true,
                "",
                "");

        PortolanExportResult result = new PortolanCatalogExporter(catalog).export(request);
        String collection = unzip(result.content()).get("public/roads/collection.json");

        assertFalse(collection.contains("file:///"));
        assertTrue(result.warnings().stream().anyMatch(value -> value.contains("roads")));
    }

    private static Catalog catalog(String workspaceName, LayerInfo layer) {
        WorkspaceInfo workspace = mock(WorkspaceInfo.class);
        when(workspace.getName()).thenReturn(workspaceName);
        Catalog catalog = mock(Catalog.class);
        when(catalog.getWorkspaceByName(workspaceName)).thenReturn(workspace);
        when(catalog.getLayers()).thenReturn(List.of(layer));
        return catalog;
    }

    private static LayerInfo layer(String workspace, String name, String asset) {
        NamespaceInfo namespace = mock(NamespaceInfo.class);
        when(namespace.getPrefix()).thenReturn(workspace);
        ResourceInfo resource = mock(ResourceInfo.class);
        when(resource.getName()).thenReturn(name);
        when(resource.getTitle()).thenReturn("Road network");
        when(resource.getAbstract()).thenReturn("Published roads");
        when(resource.getNamespace()).thenReturn(namespace);
        when(resource.getLatLonBoundingBox()).thenReturn(new ReferencedEnvelope(-10, 10, -5, 5, null));
        MetadataMap metadata = new MetadataMap();
        if (asset != null) {
            metadata.put(PortolanProvisioner.METADATA_ASSET, asset);
        }
        when(resource.getMetadata()).thenReturn(metadata);
        LayerInfo layer = mock(LayerInfo.class);
        when(layer.getResource()).thenReturn(resource);
        when(layer.enabled()).thenReturn(true);
        return layer;
    }

    private static Map<String, String> unzip(byte[] content) throws Exception {
        java.util.LinkedHashMap<String, String> files = new java.util.LinkedHashMap<>();
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                assertNotNull(entry.getName());
                files.put(entry.getName(), new String(input.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }
}
