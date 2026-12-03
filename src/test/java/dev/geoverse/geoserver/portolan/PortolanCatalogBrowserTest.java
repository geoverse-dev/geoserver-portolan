package dev.geoverse.geoserver.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortolanCatalogBrowserTest {
    @TempDir
    Path directory;

    @Test
    void navigatesCatalogAndCollectionDocumentsWithoutFlatteningTheHierarchy() throws Exception {
        Path nested = Files.createDirectories(directory.resolve("nested"));
        Files.writeString(
                directory.resolve("catalog.json"),
                """
                {"type":"Catalog", "id":"root", "title":"Available catalogs",
                 "description":"Federated Portolan sources", "links":[
                   {"rel":"self", "href":"catalog.json"},
                   {"rel":"child", "href":"nested/catalog.json", "title":"Geomermaids", "type":"application/json"}
                 ]}
                """);
        Files.writeString(
                nested.resolve("catalog.json"),
                """
                {"type":"Catalog", "id":"geomermaids", "links":[
                  {"rel":"child", "href":"collection.json"}
                ]}
                """);
        Files.writeString(
                nested.resolve("collection.json"),
                """
                {"type":"Collection", "id":"land-cover", "title":"Land cover",
                 "description":"A compact collection description", "license":"CC-BY-4.0",
                 "keywords":["land", "cover"], "providers":[{"name":"Example provider"}],
                 "extent":{"spatial":{"bbox":[[-180,-90,180,90]]},"temporal":{"interval":[[null,null]]}},
                 "links":[], "assets":{"thumbnail":{"href":"thumb.png","roles":["thumbnail"],"type":"image/png"}}}
                """);

        PortolanCatalogBrowser browser = new PortolanCatalogBrowser();
        PortolanBrowserDocument root =
                browser.open(directory.resolve("catalog.json").toUri());

        assertEquals(PortolanDocumentKind.CATALOG, root.kind());
        assertEquals("Available catalogs", root.title());
        assertEquals("Federated Portolan sources", root.description());
        assertEquals(1, root.children().size());
        assertEquals("Geomermaids", root.children().get(0).title());
        assertEquals("child", root.children().get(0).relation());
        assertEquals(PortolanDocumentKind.CATALOG, root.children().get(0).kind());
        assertNull(root.children().get(0).thumbnail());

        PortolanBrowserDocument catalog = browser.open(root.children().get(0).href());
        assertEquals("geomermaids", catalog.title());
        assertEquals("collection.json", catalog.children().get(0).title());
        assertEquals(PortolanDocumentKind.COLLECTION, catalog.children().get(0).kind());
        assertEquals(
                nested.resolve("thumb.png").toUri(), catalog.children().get(0).thumbnail());

        PortolanBrowserDocument collection =
                browser.open(catalog.children().get(0).href());
        assertEquals(PortolanDocumentKind.COLLECTION, collection.kind());
        assertEquals("land-cover", collection.id());
        assertEquals("Land cover", collection.title());
        assertEquals("A compact collection description", collection.description());
        assertEquals(0, collection.children().size());
        assertEquals("CC-BY-4.0", collection.metadata().license());
        assertEquals(List.of("Example provider"), collection.metadata().providers());
        assertEquals(List.of("land", "cover"), collection.metadata().keywords());
        assertEquals(List.of(-180d, -90d, 180d, 90d), collection.metadata().bbox());
        assertEquals(nested.resolve("thumb.png").toUri(), collection.metadata().thumbnail());
        assertEquals(1, collection.metadata().assets().size());

        List<PortolanAssetView> importAssets =
                browser.importAssets(nested.resolve("catalog.json").toUri());
        assertEquals(1, importAssets.size());
        assertEquals("land-cover", importAssets.get(0).collectionId());
        assertEquals("Land cover", importAssets.get(0).collectionTitle());
    }

    @Test
    void usesRegistryKindHintsAndDoesNotDereferenceCrossOriginCollections() throws Exception {
        Files.writeString(
                directory.resolve("catalog.json"),
                """
                {"type":"Catalog", "id":"registry", "links":[
                  {"rel":"child", "href":"https://example.test/remote/collection.json",
                   "title":"Remote data", "portolan_registry:kind":"collection"},
                  {"rel":"item", "href":"item.json", "title":"Local item"}
                ]}
                """);

        PortolanBrowserDocument root = new PortolanCatalogBrowser()
                .open(directory.resolve("catalog.json").toUri());

        assertEquals(PortolanDocumentKind.COLLECTION, root.children().get(0).kind());
        assertNull(root.children().get(0).thumbnail());
        assertEquals(PortolanDocumentKind.ITEM, root.children().get(1).kind());
    }

    @Test
    void identifiesItemsUnknownDocumentsAndLinksWithoutTitles() throws Exception {
        Files.writeString(
                directory.resolve("item.json"),
                """
                {"type":"Feature", "id":"feature-1", "links":[{"rel":"item", "href":"next.json"}]}
                """);
        Files.writeString(directory.resolve("unknown.json"), "{\"id\":\"other\",\"links\":[]}");

        PortolanCatalogBrowser browser = new PortolanCatalogBrowser();
        PortolanBrowserDocument feature =
                browser.open(directory.resolve("item.json").toUri());
        PortolanBrowserDocument unknown =
                browser.open(directory.resolve("unknown.json").toUri());

        assertEquals(PortolanDocumentKind.ITEM, feature.kind());
        assertEquals("feature-1", feature.title());
        assertEquals("next.json", feature.children().get(0).title());
        assertNull(feature.description());
        assertEquals(PortolanDocumentKind.UNKNOWN, unknown.kind());
    }
}
