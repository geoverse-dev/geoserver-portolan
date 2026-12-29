package dev.geoverse.geoserver.portolan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.geoserver.catalog.Catalog;
import org.geoserver.catalog.CoverageInfo;
import org.geoserver.catalog.FeatureTypeInfo;
import org.geoserver.catalog.LayerInfo;
import org.geoserver.catalog.MetadataMap;
import org.geoserver.catalog.NamespaceInfo;
import org.geoserver.catalog.ResourceInfo;
import org.geoserver.catalog.WorkspaceInfo;
import org.geotools.geometry.jts.ReferencedEnvelope;
import org.junit.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public class PortolanCatalogExporterTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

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
    public void exportsWfsOnlyForVectorLayersInMixedWorkspace() throws Exception {
        LayerInfo roads = layer("public", "roads", "https://data.example/roads.parquet");
        LayerInfo imagery = layer(
                "public",
                "imagery",
                "https://data.example/imagery.tif",
                new ReferencedEnvelope(-10, 10, -5, 5, null),
                mock(CoverageInfo.class));
        Catalog catalog = catalog("public", roads, imagery);

        Map<String, String> files = unzip(new PortolanCatalogExporter(catalog)
                .export(request(PortolanExportMode.STAC, true))
                .content());

        JsonNode vector = JSON.readTree(files.get("public/roads/collection.json"));
        assertTrue(vector.path("assets").has("wfs"));
        assertTrue(vector.at("/assets/wfs/href").asText().contains("request=GetFeature"));
        assertTrue(files.get("public/roads/collection.json").contains("GeoServer WFS"));

        JsonNode raster = JSON.readTree(files.get("public/imagery/collection.json"));
        assertFalse(raster.path("assets").has("wfs"));
        assertFalse(files.get("public/imagery/collection.json").contains("/wfs"));
        assertTrue(raster.at("/assets/wms/href").asText().contains("request=GetMap"));
        assertEquals("https://data.example/imagery.tif", raster.at("/assets/source/href").asText());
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
        assertTrue(collection.contains("\"thumbnail\""));
        assertTrue(collection.contains("request=GetMap"));
        assertTrue(collection.contains("request=GetCapabilities"));
        assertTrue(files.get("public/roads/README.md").contains("License: CC-BY-4.0"));
        assertTrue(files.get("public/roads/README.md").contains("Source:"));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    public void strictExportClampsFloatingPointNoiseAtWgs84Limits() throws Exception {
        Catalog catalog = catalog(
                "public",
                layer(
                        "public",
                        "world",
                        "https://data.example/world.parquet",
                        new ReferencedEnvelope(
                                -180.00000000000003, 180.00000000000003, -90.00000000000001, 90.00000000000001, null)));

        String collection = unzip(new PortolanCatalogExporter(catalog)
                        .export(request(PortolanExportMode.PORTOLAN_0_3_0, true))
                        .content())
                .get("public/world/collection.json");

        JsonNode bbox = JSON.readTree(collection).at("/extent/spatial/bbox/0");
        assertEquals(-180.0, bbox.get(0).asDouble(), 0.0);
        assertEquals(-90.0, bbox.get(1).asDouble(), 0.0);
        assertEquals(180.0, bbox.get(2).asDouble(), 0.0);
        assertEquals(90.0, bbox.get(3).asDouble(), 0.0);
    }

    @Test
    public void strictExportRejectsPmtilesWithoutPrimaryDataAndStyle() {
        Catalog catalog = catalog("public", layer("public", "tiles", "https://data.example/tiles.pmtiles"));

        IllegalArgumentException failure =
                assertThrows(IllegalArgumentException.class, () -> new PortolanCatalogExporter(catalog)
                        .export(request(PortolanExportMode.PORTOLAN_0_3_0, true)));

        assertTrue(failure.getMessage().contains("public:tiles"));
        assertTrue(failure.getMessage().contains("PMTiles"));
        assertTrue(failure.getMessage().contains("GeoParquet"));
        assertTrue(failure.getMessage().contains("STAC"));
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

    @Test
    public void neverExportsPrivateHttpsOrSignedSourceLocations() throws Exception {
        for (String source : List.of(
                "https://127.0.0.1/private/roads.parquet",
                "https://localhost/private/roads.parquet",
                "https://storage.example/roads.parquet?X-Amz-Signature=secret")) {
            Catalog catalog = catalog("public", layer("public", "roads", source));
            PortolanExportRequest request = request(PortolanExportMode.STAC, true);

            PortolanExportResult result = new PortolanCatalogExporter(catalog).export(request);
            String collection = unzip(result.content()).get("public/roads/collection.json");

            assertFalse(collection.contains(source));
            assertTrue(result.warnings().stream().anyMatch(value -> value.contains("roads")));
        }
    }

    @Test
    public void rejectsUnsafePublicGeoServerUrls() {
        for (String base : List.of(
                "https://user:secret@geo.example/geoserver/",
                "https://geo.example/geoserver/?token=secret",
                "https://geo.example/geoserver/#private")) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new PortolanExportRequest(
                            List.of("public"), URI.create(base), PortolanExportMode.STAC, true, true, false, "", ""));
        }
    }

    @Test
    public void flexibleStacContainsOneStructuralLinkPerChild() throws Exception {
        Catalog catalog = catalog("public", layer("public", "roads", null));

        Map<String, String> files = unzip(new PortolanCatalogExporter(catalog)
                .export(request(PortolanExportMode.STAC, false))
                .content());

        assertEquals(1, linkCount(files.get("catalog.json"), "child", "public/catalog.json"));
        assertEquals(1, linkCount(files.get("public/catalog.json"), "child", "roads/collection.json"));
    }

    @Test
    public void rejectsOutputPathsThatCollideAfterSanitizingNames() {
        Catalog catalog = catalog("public", layer("public", "roads east", null), layer("public", "roads-east", null));

        IllegalArgumentException failure =
                assertThrows(IllegalArgumentException.class, () -> new PortolanCatalogExporter(catalog)
                        .export(request(PortolanExportMode.STAC, false)));

        assertTrue(failure.getMessage().contains("duplicate"));
    }

    @Test
    public void rejectsExportsBeyondConfiguredLimits() {
        List<String> workspaces = IntStream.range(0, PortolanExportRequest.MAX_WORKSPACES + 1)
                .mapToObj(index -> "workspace-" + index)
                .toList();
        assertThrows(
                IllegalArgumentException.class,
                () -> new PortolanExportRequest(
                        workspaces,
                        URI.create("https://geo.example/geoserver/"),
                        PortolanExportMode.STAC,
                        true,
                        true,
                        false,
                        "",
                        ""));
    }

    @Test
    public void rejectsWorkspacesBeyondTheConfiguredLayerLimit() {
        Catalog catalog = catalog("public", layer("public", "roads", null), layer("public", "buildings", null));

        IllegalArgumentException failure =
                assertThrows(IllegalArgumentException.class, () -> new PortolanCatalogExporter(catalog, 1, 1024 * 1024)
                        .export(request(PortolanExportMode.STAC, false)));

        assertTrue(failure.getMessage().contains("layer limit"));
    }

    @Test
    public void rejectsACompressedCatalogBeyondTheConfiguredByteLimit() {
        Catalog catalog = catalog("public", layer("public", "roads", null));

        IllegalStateException failure =
                assertThrows(IllegalStateException.class, () -> new PortolanCatalogExporter(catalog, 10, 100)
                        .export(request(PortolanExportMode.STAC, false)));

        assertTrue(failure.getMessage().contains("ZIP"));
        assertTrue(failure.getCause().getMessage().contains("configured limit"));
    }

    private static PortolanExportRequest request(PortolanExportMode mode, boolean includeSources) {
        return new PortolanExportRequest(
                List.of("public"),
                URI.create("https://geo.example/geoserver/"),
                mode,
                true,
                true,
                includeSources,
                mode == PortolanExportMode.PORTOLAN_0_3_0 ? "Example producer" : "",
                mode == PortolanExportMode.PORTOLAN_0_3_0 ? "CC-BY-4.0" : "");
    }

    private static long linkCount(String document, String relation, String href) throws Exception {
        JsonNode links = JSON.readTree(document).path("links");
        long count = 0;
        for (JsonNode link : links) {
            if (relation.equals(link.path("rel").asText())
                    && href.equals(link.path("href").asText())) {
                count++;
            }
        }
        return count;
    }

    private static Catalog catalog(String workspaceName, LayerInfo... layers) {
        WorkspaceInfo workspace = mock(WorkspaceInfo.class);
        when(workspace.getName()).thenReturn(workspaceName);
        Catalog catalog = mock(Catalog.class);
        when(catalog.getWorkspaceByName(workspaceName)).thenReturn(workspace);
        when(catalog.getLayers()).thenReturn(List.of(layers));
        return catalog;
    }

    private static LayerInfo layer(String workspace, String name, String asset) {
        return layer(workspace, name, asset, new ReferencedEnvelope(-10, 10, -5, 5, null));
    }

    private static LayerInfo layer(String workspace, String name, String asset, ReferencedEnvelope bounds) {
        return layer(workspace, name, asset, bounds, mock(FeatureTypeInfo.class));
    }

    private static LayerInfo layer(
            String workspace, String name, String asset, ReferencedEnvelope bounds, ResourceInfo resource) {
        NamespaceInfo namespace = mock(NamespaceInfo.class);
        when(namespace.getPrefix()).thenReturn(workspace);
        when(resource.getName()).thenReturn(name);
        when(resource.getTitle()).thenReturn("Road network");
        when(resource.getAbstract()).thenReturn("Published roads");
        when(resource.getNamespace()).thenReturn(namespace);
        when(resource.getLatLonBoundingBox()).thenReturn(bounds);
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
