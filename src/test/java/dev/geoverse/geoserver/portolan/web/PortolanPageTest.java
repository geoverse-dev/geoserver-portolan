package dev.geoverse.geoserver.portolan.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.geoverse.geoserver.portolan.PortolanAssetView;
import dev.geoverse.geoserver.portolan.PortolanBrowserDocument;
import dev.geoverse.geoserver.portolan.PortolanDocumentKind;
import dev.geoverse.geoserver.portolan.PortolanDocumentMetadata;
import dev.geoverse.geoserver.portolan.PortolanGeoParquetStore;
import dev.geoverse.geoserver.portolan.PortolanNavigationLink;
import dev.geoverse.geoserver.portolan.PortolanPlanAction;
import dev.geoverse.geoserver.portolan.PortolanProvisionResult;
import dev.geoverse.geoserver.portolan.PortolanPublicationEntry;
import dev.geoverse.geoserver.portolan.PortolanPublicationPlan;
import dev.geoverse.geoserver.portolan.PortolanRegistryFacade;
import dev.geoverse.geoserver.portolan.PortolanResourceFormat;
import dev.geoverse.geoserver.portolan.PortolanStoreReadiness;
import dev.geoverse.geoserver.portolan.PortolanStyleReadiness;
import dev.geoverse.geoserver.portolan.PortolanStyleResult;
import dev.geoverse.geoserver.portolan.PortolanStyleResultStatus;
import dev.geoverse.portolan.RegistryCatalogEntry;
import java.net.URI;
import java.util.List;
import org.apache.wicket.util.tester.FormTester;
import org.geoserver.web.ComponentAuthorizer;
import org.geoserver.web.GeoServerWicketTestSupport;
import org.geoserver.web.UnauthorizedPage;
import org.junit.Test;

public class PortolanPageTest extends GeoServerWicketTestSupport {
    @Test
    public void rejectsAnAuthenticatedUserWithoutAdministratorRole() {
        login("reader", "reader", "ROLE_READER");

        tester.startPage(PortolanPage.class);

        tester.assertRenderedPage(UnauthorizedPage.class);
    }

    @Test
    public void rendersEmptyAndPopulatedRegistry() {
        assertEquals("No registry catalogs found.", PortolanPage.renderRegistry(List.of()));

        String rendered = PortolanPage.renderRegistry(List.of(
                new RegistryCatalogEntry("demo", "https://example.test/catalog.json", "Demo catalog", "valid")));

        assertTrue(rendered.contains("demo | valid | Demo catalog"));
        assertTrue(rendered.contains("https://example.test/catalog.json"));
    }

    @Test
    public void rendersPlanActionsAssetsAndReasons() {
        PortolanPublicationPlan plan = new PortolanPublicationPlan(
                "demo",
                "https://example.test/catalog.json",
                "target",
                List.of(
                        entry(
                                "roads",
                                PortolanPlanAction.CREATE,
                                null,
                                URI.create("https://example.test/roads.parquet")),
                        entry("tiles", PortolanPlanAction.UNSUPPORTED, "PMTiles unavailable", null)));

        String rendered = PortolanPage.renderPlan(plan);

        assertTrue(rendered.contains("Catalog: demo"));
        assertTrue(rendered.contains("Workspace: target"));
        assertTrue(rendered.contains("Creatable: 1"));
        assertTrue(rendered.contains("Action: CREATE"));
        assertTrue(rendered.contains("Reason: PMTiles unavailable"));
        assertTrue(rendered.contains("Asset: null"));
    }

    @Test
    public void rendersProvisionResult() {
        String rendered = PortolanPage.renderResult(new PortolanProvisionResult(
                "target",
                2,
                1,
                1,
                List.of("roads: created", "tiles: skipped"),
                List.of(new PortolanStyleResult(
                        "roads",
                        "roads",
                        "demo__roads__default",
                        PortolanStyleResultStatus.IMPORTED,
                        "style imported and assigned"))));

        assertTrue(rendered.contains("Workspace: target"));
        assertTrue(rendered.contains("Created: 2"));
        assertTrue(rendered.contains("Skipped: 1"));
        assertTrue(rendered.contains("Failed: 1"));
        assertTrue(rendered.contains("roads: created\ntiles: skipped"));
        assertTrue(rendered.contains("Default style results:"));
        assertTrue(rendered.contains("roads / roads: IMPORTED (demo__roads__default)"));
    }

    @Test
    public void rendersCompactBrowserMetadataWithoutDatasetPreview() {
        String rendered = PortolanPage.renderMetadata(new PortolanBrowserDocument(
                URI.create("https://example.test/collection.json"),
                PortolanDocumentKind.COLLECTION,
                "roads",
                "Roads",
                "Road network",
                List.of(),
                new PortolanDocumentMetadata(
                        "ODbL-1.0",
                        List.of("Provider A"),
                        List.of("roads"),
                        List.of(-1d, -2d, 3d, 4d),
                        "2020-01-01T00:00:00Z",
                        "2026-01-01T00:00:00Z",
                        URI.create("https://example.test/thumb.png"),
                        List.of(),
                        "{}")));

        assertTrue(rendered.contains("License: ODbL-1.0"));
        assertTrue(rendered.contains("Providers: Provider A"));
        assertTrue(rendered.contains("BBOX: [-1.0, -2.0, 3.0, 4.0]"));
        assertTrue(rendered.contains("Assets: 0"));
    }

    @Test
    public void showsTheCurrentSelectionAndItsAssetsInTheSelectedTab() {
        login();
        TestPage page = new TestPage(
                mock(PortolanRegistryFacade.class),
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of));
        page.show(new PortolanBrowserDocument(
                URI.create("https://example.test/roads/collection.json"),
                PortolanDocumentKind.COLLECTION,
                "roads",
                "Road network",
                "A federated road collection",
                List.of(),
                new PortolanDocumentMetadata(
                        "ODbL-1.0",
                        List.of("Provider A"),
                        List.of("roads"),
                        List.of(-1d, -2d, 3d, 4d),
                        null,
                        null,
                        null,
                        List.of(new PortolanAssetView(
                                "data",
                                URI.create("https://example.test/roads.parquet"),
                                "application/vnd.apache.parquet",
                                List.of("data"),
                                "Road data",
                                "GeoParquet representation")),
                        "{}")));

        tester.startPage(page);

        tester.assertModelValue("form:selectedCatalogTitle", "Road network");
        tester.assertModelValue("form:selectedCatalogKind", "COLLECTION");
        tester.assertModelValue("form:selectedCatalogUrl", "https://example.test/roads/collection.json");
        tester.assertVisible("form:selectedAssetsPanel");
        tester.assertModelValue("form:selectedAssetsPanel:selectedAssets:0:assetTitle", "Road data");
        tester.assertModelValue("form:selectedAssetsPanel:selectedAssets:0:assetRoles", "data");
    }

    @Test
    public void rendersExtendedCollectionMetadataAndProviderDetails() {
        login();
        TestPage page = new TestPage(
                mock(PortolanRegistryFacade.class),
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of));
        page.show(
                new PortolanBrowserDocument(
                        URI.create("https://example.test/roads/collection.json"),
                        PortolanDocumentKind.COLLECTION,
                        "roads",
                        "Road network",
                        "A federated road collection",
                        List.of(),
                        new PortolanDocumentMetadata(
                                "ODbL-1.0",
                                List.of("Fallback provider"),
                                List.of("roads"),
                                List.of(-1d, -2d, 3d, 4d),
                                null,
                                null,
                                null,
                                List.of(new PortolanAssetView(
                                        "data",
                                        URI.create("https://example.test/roads.parquet"),
                                        "application/vnd.apache.parquet",
                                        List.of("data"),
                                        "Road data",
                                        "GeoParquet representation")),
                                """
                        {
                          "data_version":"2026-11",
                          "attribution":"Example attribution",
                          "updated":"2026-11-19T00:00:00Z",
                          "checked":"2026-11-20T00:00:00Z",
                          "providers":[{"name":"Provider A","roles":["producer","licensor"],
                            "description":"Produces the dataset","url":"https://provider.example"}],
                          "partition:file_count":48,
                          "partition:scheme":"hive",
                          "partition:strategy":"attribute",
                          "partition:keys":[{"name":"country","type":"string"}],
                          "partition:glob":"country=*/roads.parquet",
                          "table:row_count":2375406,
                          "table:primary_geometry":"Shape",
                          "table:columns":[{"name":"Shape","type":"GEOMETRY","description":"Road geometry"}],
                          "links":[
                            {"rel":"self","href":"collection.json"},
                            {"rel":"about","href":"README.md","title":"Dataset README"},
                            {"rel":"alternate","title":"Missing href"}
                          ]
                        }
                        """)));

        tester.startPage(page);

        tester.assertVisible("form:collectionMetadata");
        tester.assertModelValue("form:collectionMetadata:providers:0:providerName", "Provider A");
        tester.assertModelValue("form:collectionMetadata:providers:0:providerRoles", "producer, licensor");
        tester.assertModelValue("form:collectionMetadata:providers:0:providerDescription", "Produces the dataset");
        tester.assertModelValue("form:collectionMetadata:metadataAttribution", "Example attribution");
        tester.assertModelValue("form:collectionMetadata:metadataVersion", "2026-11");
        tester.assertModelValue("form:collectionMetadata:assetCount", "1");
        tester.assertModelValue("form:collectionMetadata:importableAssetCount", "1");
        tester.assertModelValue("form:collectionMetadata:fileCount", "48");
        tester.assertModelValue("form:collectionMetadata:rowCount", "2375406");
        tester.assertModelValue("form:collectionMetadata:primaryGeometry", "Shape");
        tester.assertModelValue("form:collectionMetadata:partitionKeys", "country (string)");
        tester.assertModelValue("form:collectionMetadata:columns:0:columnName", "Shape");
        tester.assertModelValue("form:collectionMetadata:columns:0:columnType", "GEOMETRY");
        tester.assertVisible("form:resourceSection");
        tester.assertModelValue("form:resourceSection:resourceCount", "1");
        tester.assertModelValue("form:resourceSection:resources:0:resourceRelation", "about");
    }

    @Test
    public void hidesCollectionSpecificMetadataForCatalogDocuments() {
        login();
        TestPage page = new TestPage(
                mock(PortolanRegistryFacade.class),
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of));
        page.show(new PortolanBrowserDocument(
                URI.create("https://example.test/catalog.json"),
                PortolanDocumentKind.CATALOG,
                "root",
                "Root catalog",
                "Catalog navigation",
                List.of(),
                new PortolanDocumentMetadata(
                        null, List.of(), List.of(), List.of(), null, null, null, List.of(), "{}")));

        tester.startPage(page);

        tester.assertInvisible("form:collectionMetadata");
    }

    @Test
    public void offersImportForANestedCatalogAndPlansAllItsCollections() {
        URI catalog = URI.create("https://example.test/nl/catalog.json");
        URI parquet = URI.create("https://example.test/nl/roads.parquet");
        PortolanRegistryFacade facade = mock(PortolanRegistryFacade.class);
        when(facade.planDocument(any(), anyString(), anyBoolean()))
                .thenReturn(new PortolanPublicationPlan(
                        "nl",
                        catalog.toString(),
                        "target",
                        List.of(entry("roads", PortolanPlanAction.CREATE, null, parquet))));
        login();
        TestPage page = new TestPage(
                facade,
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of));
        page.show(new PortolanBrowserDocument(
                catalog,
                PortolanDocumentKind.CATALOG,
                "nl",
                "Portolan NL",
                "Nested catalogs",
                List.of(new PortolanNavigationLink(
                        "child",
                        URI.create("https://example.test/nl/roads/catalog.json"),
                        "Roads",
                        "application/json")),
                new PortolanDocumentMetadata(
                        null, List.of(), List.of(), List.of(), null, null, null, List.of(), "{}")));
        page.setImportAssets(List.of(new PortolanAssetView(
                "data", parquet, "application/x-parquet", List.of("data"), "Road data", null, "roads", "Roads")));
        tester.startPage(page);

        tester.assertVisible("form:importAction");
        tester.assertEnabled("form:planCurrent");
        FormTester form = tester.newFormTester("form");
        form.select("workspace", 0);
        form.submit("planCurrent");
        assertTrue(tester.getComponentFromLastRenderedPage("form:output")
                .getDefaultModelObjectAsString()
                .contains(parquet.toString()));
    }

    @Test
    public void plansOnlySelectedImportableAssets() {
        URI parquet = URI.create("https://example.test/roads.parquet");
        URI thumbnail = URI.create("https://example.test/roads.png");
        PortolanRegistryFacade facade = mock(PortolanRegistryFacade.class);
        when(facade.planDocument(any(), anyString(), anyBoolean()))
                .thenReturn(new PortolanPublicationPlan(
                        "roads",
                        "https://example.test/collection.json",
                        "target",
                        List.of(
                                entry("roads", PortolanPlanAction.CREATE, null, parquet),
                                entry("thumbnail", PortolanPlanAction.CREATE, null, thumbnail))));
        login();
        TestPage page = new TestPage(
                facade,
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of));
        page.show(new PortolanBrowserDocument(
                URI.create("https://example.test/collection.json"),
                PortolanDocumentKind.COLLECTION,
                "roads",
                "Road network",
                "Road data",
                List.of(),
                new PortolanDocumentMetadata(
                        null,
                        List.of(),
                        List.of(),
                        List.of(),
                        null,
                        null,
                        null,
                        List.of(
                                new PortolanAssetView(
                                        "data",
                                        parquet,
                                        "application/vnd.apache.parquet",
                                        List.of("data"),
                                        "Data",
                                        null),
                                new PortolanAssetView(
                                        "thumbnail", thumbnail, "image/png", List.of("thumbnail"), "Preview", null)),
                        "{}")));
        tester.startPage(page);

        tester.assertEnabled("form:selectedAssetsPanel:selectedAssets:0:assetSelected");
        tester.assertDisabled("form:selectedAssetsPanel:selectedAssets:1:assetSelected");
        FormTester form = tester.newFormTester("form");
        form.select("workspace", 0);
        form.submit("planCurrent");

        String rendered = tester.getComponentFromLastRenderedPage("form:output").getDefaultModelObjectAsString();
        assertTrue(rendered.contains(parquet.toString()));
        assertTrue(!rendered.contains(thumbnail.toString()));
    }

    @Test
    public void rendersStoreReadinessAndInstallationInstructions() {
        PortolanStoreReadiness readiness = new PortolanStoreReadiness(
                name -> !"PMTiles".equals(name), className -> true, PortolanGeoParquetStore.classic());

        String rendered = PortolanPage.renderReadiness(readiness);

        assertTrue(rendered.contains("Portolan store readiness: INCOMPLETE"));
        assertTrue(rendered.contains("GeoParquet: AVAILABLE"));
        assertTrue(rendered.contains("PMTiles: MISSING"));
        assertTrue(rendered.contains("Install gs-pmtiles-store."));
        assertEquals("portolan-readiness-warning", PortolanPage.readinessCssClass(readiness));
        assertEquals("!", PortolanPage.readinessSymbol(readiness));
        assertTrue(PortolanPage.publicationReadiness(readiness).contains("Preview remains available"));
    }

    @Test
    public void rendersCompleteStoreReadinessAsSuccessful() {
        PortolanStoreReadiness readiness = new PortolanStoreReadiness(name -> true, className -> true);

        assertEquals("portolan-readiness-complete", PortolanPage.readinessCssClass(readiness));
        assertEquals("✓", PortolanPage.readinessSymbol(readiness));
        assertTrue(PortolanPage.publicationReadiness(readiness).contains("required stores are available"));
    }

    @Test
    public void classifiesOnlyGeoServerImportableAssetFormats() {
        assertEquals("parquet", PortolanPage.importableFormat(asset("data.parquet", null)));
        assertEquals("cog", PortolanPage.importableFormat(asset("ortho.tif", "image/tiff; application=geotiff")));
        assertEquals("pmtiles", PortolanPage.importableFormat(asset("map.pmtiles", null)));
        assertEquals("other", PortolanPage.importableFormat(asset("thumbnail.png", "image/png")));
    }

    private static PortolanAssetView asset(String file, String mediaType) {
        return new PortolanAssetView(
                file, URI.create("https://example.test/" + file), mediaType, List.of("data"), file, null);
    }

    @Test
    public void pageRequiresAuthenticationAndExecutesRegistryActions() {
        PortolanRegistryFacade facade = mock(PortolanRegistryFacade.class);
        when(facade.listCatalogs(anyString()))
                .thenReturn(List.of(
                        new RegistryCatalogEntry("demo", "https://example.test/catalog.json", "Demo", "valid")));
        when(facade.planRegistryCatalog(anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(new PortolanPublicationPlan(
                        "demo",
                        "https://example.test/catalog.json",
                        "target",
                        List.of(entry(
                                "roads",
                                PortolanPlanAction.CREATE,
                                null,
                                URI.create("https://example.test/roads.parquet")))));
        when(facade.provision(any(PortolanPublicationPlan.class)))
                .thenReturn(new PortolanProvisionResult("target", 1, 0, List.of("created")));
        login();
        TestPage page = new TestPage(
                facade,
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of));
        assertEquals(ComponentAuthorizer.ADMIN, page.authorizer());
        tester.startPage(page);
        tester.assertInvisible("form:exportMessage");
        tester.assertEnabled("form:plan");
        tester.assertDisabled("form:provision");
        tester.assertDisabled("form:importDefaultStyles");
        assertTrue(tester.getComponentFromLastRenderedPage("form:styleReadiness")
                .getDefaultModelObjectAsString()
                .contains("MISSING"));
        assertTrue(tester.getComponentFromLastRenderedPage("form:readinessCard:readiness")
                .getDefaultModelObjectAsString()
                .contains("Portolan store readiness: COMPLETE"));
        FormTester form = tester.newFormTester("form");
        form.setValue("registryUrl", "https://example.test/registry.json");
        form.setValue("catalogId", "demo");
        form.select("workspace", 0);
        form.submit("load");
        tester.assertModelValue("form:output", "demo | valid | Demo\nhttps://example.test/catalog.json");

        form = tester.newFormTester("form");
        form.submit("plan");
        tester.assertEnabled("form:provision");
        assertTrue(tester.getComponentFromLastRenderedPage("form:output")
                .getDefaultModelObjectAsString()
                .contains("Action: CREATE"));

        form = tester.newFormTester("form");
        form.submit("provision");
        assertTrue(tester.getComponentFromLastRenderedPage("form:output")
                .getDefaultModelObjectAsString()
                .contains("Created: 1"));
    }

    @Test
    public void disablesProvisionWhenTheSelectedCatalogNeedsAMissingStore() {
        PortolanRegistryFacade facade = mock(PortolanRegistryFacade.class);
        PortolanPublicationPlan blocked = new PortolanPublicationPlan(
                "demo",
                "https://example.test/catalog.json",
                "target",
                List.of(entry(
                        "tiles",
                        PortolanPlanAction.UNSUPPORTED,
                        "PMTiles store extension is not installed. Install gs-pmtiles-store.",
                        URI.create("https://example.test/tiles.pmtiles"))));
        when(facade.planRegistryCatalog(anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(blocked);
        login();
        tester.startPage(new TestPage(
                facade,
                new PortolanStoreReadiness(name -> !"PMTiles".equals(name), className -> true),
                new PortolanStyleReadiness(List::of)));

        FormTester form = tester.newFormTester("form");
        form.setValue("registryUrl", "https://example.test/registry.json");
        form.setValue("catalogId", "demo");
        form.select("workspace", 0);
        form.submit("plan");

        tester.assertDisabled("form:provision");
        String output = tester.getComponentFromLastRenderedPage("form:output").getDefaultModelObjectAsString();
        assertTrue(output.contains("Provisioning: BLOCKED"));
        assertTrue(output.contains("Install gs-pmtiles-store."));
        verify(facade, never()).provision(any(PortolanPublicationPlan.class));
    }

    @Test
    public void rechecksThePlanBeforeProvisioning() {
        PortolanRegistryFacade facade = mock(PortolanRegistryFacade.class);
        PortolanPublicationPlan ready = new PortolanPublicationPlan(
                "demo",
                "https://example.test/catalog.json",
                "target",
                List.of(entry(
                        "roads", PortolanPlanAction.CREATE, null, URI.create("https://example.test/roads.parquet"))));
        PortolanPublicationPlan blocked = new PortolanPublicationPlan(
                "demo",
                "https://example.test/catalog.json",
                "target",
                List.of(entry(
                        "roads",
                        PortolanPlanAction.UNSUPPORTED,
                        "GeoParquet store extension is not installed. Install gs-geoparquet.",
                        URI.create("https://example.test/roads.parquet"))));
        when(facade.planRegistryCatalog(anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(ready, blocked);
        login();
        tester.startPage(new TestPage(
                facade,
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(List::of)));

        FormTester form = tester.newFormTester("form");
        form.setValue("registryUrl", "https://example.test/registry.json");
        form.setValue("catalogId", "demo");
        form.select("workspace", 0);
        form.submit("plan");
        tester.assertEnabled("form:provision");

        form = tester.newFormTester("form");
        form.submit("provision");

        tester.assertDisabled("form:provision");
        assertTrue(tester.getComponentFromLastRenderedPage("form:output")
                .getDefaultModelObjectAsString()
                .contains("Provisioning: BLOCKED"));
        verify(facade, never()).provision(any(PortolanPublicationPlan.class));
    }

    @Test
    public void enablesOptionalStyleImportWhenMbStyleIsAvailable() {
        PortolanRegistryFacade facade = mock(PortolanRegistryFacade.class);
        PortolanPublicationPlan plan = new PortolanPublicationPlan(
                "demo",
                "https://example.test/catalog.json",
                "target",
                List.of(entry(
                        "roads", PortolanPlanAction.CREATE, null, URI.create("https://example.test/roads.parquet"))),
                true);
        when(facade.planRegistryCatalog(anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(plan);
        login();
        tester.startPage(new TestPage(
                facade,
                new PortolanStoreReadiness(name -> true, className -> true),
                new PortolanStyleReadiness(() -> List.of(mbStyleHandler()))));

        tester.assertEnabled("form:importDefaultStyles");
        FormTester form = tester.newFormTester("form");
        form.setValue("registryUrl", "https://example.test/registry.json");
        form.setValue("catalogId", "demo");
        form.select("workspace", 0);
        form.setValue("importDefaultStyles", true);
        form.submit("plan");

        verify(facade).planRegistryCatalog("https://example.test/registry.json", "demo", "target", true);
        assertTrue(tester.getComponentFromLastRenderedPage("form:styleReadiness")
                .getDefaultModelObjectAsString()
                .contains("AVAILABLE"));
    }

    private static org.geoserver.catalog.StyleHandler mbStyleHandler() {
        org.geoserver.catalog.StyleHandler handler = mock(org.geoserver.catalog.StyleHandler.class);
        when(handler.getFormat()).thenReturn("mbstyle");
        return handler;
    }

    private static PortolanPublicationEntry entry(String id, PortolanPlanAction action, String reason, URI href) {
        return new PortolanPublicationEntry(id, id, id, PortolanResourceFormat.GEOPARQUET, href, null, action, reason);
    }

    private static final class TestPage extends PortolanPage {
        private final PortolanRegistryFacade facade;

        private TestPage(
                PortolanRegistryFacade facade,
                PortolanStoreReadiness readiness,
                PortolanStyleReadiness styleReadiness) {
            super(readiness, styleReadiness);
            this.facade = facade;
        }

        @Override
        protected PortolanRegistryFacade facade() {
            return facade;
        }

        @Override
        protected List<String> workspaceNames() {
            return List.of("target");
        }

        private ComponentAuthorizer authorizer() {
            return getPageAuthorizer();
        }
    }
}
