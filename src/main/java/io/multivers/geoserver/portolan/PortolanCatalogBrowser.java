package io.multivers.geoserver.portolan;

import java.net.URI;
import java.util.Set;
import org.portolan.PortolanCatalog;
import org.portolan.StacReaderBackend;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Loads one Portolan/STAC document at a time for hierarchical browsing. */
public final class PortolanCatalogBrowser {
    private static final Set<String> NAVIGABLE_RELATIONS = Set.of("child", "item");

    /** Uses portolan-java's lightweight backend, without requiring Parquetry in GeoServer. */
    public PortolanBrowserDocument open(URI source) {
        PortolanCatalog document = PortolanCatalog.open(source, StacReaderBackend.LIGHTWEIGHT);
        ObjectNode data = document.data();
        return new PortolanBrowserDocument(
                document.href(),
                kind(text(data, "type")),
                document.id(),
                fallback(text(data, "title"), document.id()),
                text(data, "description"),
                document.links().stream()
                        .filter(link -> NAVIGABLE_RELATIONS.contains(link.rel()))
                        .map(link -> new PortolanNavigationLink(
                                link.rel(), link.href(), fallback(link.title(), filename(link.href())), link.mediaType()))
                        .toList());
    }

    private static PortolanDocumentKind kind(String type) {
        if ("Catalog".equals(type)) return PortolanDocumentKind.CATALOG;
        if ("Collection".equals(type)) return PortolanDocumentKind.COLLECTION;
        if ("Feature".equals(type)) return PortolanDocumentKind.ITEM;
        return PortolanDocumentKind.UNKNOWN;
    }

    private static String text(ObjectNode data, String field) {
        JsonNode value = data.get(field);
        return value == null || !value.isString() ? null : value.stringValue();
    }

    private static String fallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String filename(URI href) {
        String path = href.getPath();
        if (path == null || path.isBlank()) return href.toString();
        int separator = path.lastIndexOf('/');
        return separator < 0 ? path : path.substring(separator + 1);
    }
}
