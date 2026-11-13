package io.multivers.geoserver.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortolanCatalogBrowserTest {
    @TempDir
    Path directory;

    @Test
    void navigatesCatalogAndCollectionDocumentsWithoutFlatteningTheHierarchy() throws Exception {
        Path nested = Files.createDirectories(directory.resolve("nested"));
        Files.writeString(directory.resolve("catalog.json"), """
                {"type":"Catalog", "id":"root", "title":"Available catalogs",
                 "description":"Federated Portolan sources", "links":[
                   {"rel":"self", "href":"catalog.json"},
                   {"rel":"child", "href":"nested/catalog.json", "title":"Geomermaids", "type":"application/json"}
                 ]}
                """);
        Files.writeString(nested.resolve("catalog.json"), """
                {"type":"Catalog", "id":"geomermaids", "links":[
                  {"rel":"child", "href":"collection.json"}
                ]}
                """);
        Files.writeString(nested.resolve("collection.json"), """
                {"type":"Collection", "id":"land-cover", "title":"Land cover",
                 "description":"A compact collection description",
                 "extent":{"spatial":{"bbox":[[-180,-90,180,90]]},"temporal":{"interval":[[null,null]]}},
                 "links":[]}
                """);

        PortolanCatalogBrowser browser = new PortolanCatalogBrowser();
        PortolanBrowserDocument root = browser.open(directory.resolve("catalog.json").toUri());

        assertEquals(PortolanDocumentKind.CATALOG, root.kind());
        assertEquals("Available catalogs", root.title());
        assertEquals("Federated Portolan sources", root.description());
        assertEquals(1, root.children().size());
        assertEquals("Geomermaids", root.children().get(0).title());
        assertEquals("child", root.children().get(0).relation());

        PortolanBrowserDocument catalog = browser.open(root.children().get(0).href());
        assertEquals("geomermaids", catalog.title());
        assertEquals("collection.json", catalog.children().get(0).title());

        PortolanBrowserDocument collection = browser.open(catalog.children().get(0).href());
        assertEquals(PortolanDocumentKind.COLLECTION, collection.kind());
        assertEquals("land-cover", collection.id());
        assertEquals("Land cover", collection.title());
        assertEquals("A compact collection description", collection.description());
        assertEquals(0, collection.children().size());
    }

    @Test
    void identifiesItemsUnknownDocumentsAndLinksWithoutTitles() throws Exception {
        Files.writeString(directory.resolve("item.json"), """
                {"type":"Feature", "id":"feature-1", "links":[{"rel":"item", "href":"next.json"}]}
                """);
        Files.writeString(directory.resolve("unknown.json"), "{\"id\":\"other\",\"links\":[]}");

        PortolanCatalogBrowser browser = new PortolanCatalogBrowser();
        PortolanBrowserDocument feature = browser.open(directory.resolve("item.json").toUri());
        PortolanBrowserDocument unknown = browser.open(directory.resolve("unknown.json").toUri());

        assertEquals(PortolanDocumentKind.ITEM, feature.kind());
        assertEquals("feature-1", feature.title());
        assertEquals("next.json", feature.children().get(0).title());
        assertNull(feature.description());
        assertEquals(PortolanDocumentKind.UNKNOWN, unknown.kind());
    }
}
