package dev.geoverse.geoserver.portolan;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import dev.geoverse.portolan.PortolanAsset;
import dev.geoverse.portolan.PortolanCatalog;
import dev.geoverse.portolan.StacReaderBackend;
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
                        .map(link -> navigationLink(document.href(), link))
                        .toList(),
                metadata(document, data));
    }

    /** Loads assets from every collection below a catalog, only when the import view requests them. */
    public List<PortolanAssetView> importAssets(URI source) {
        PortolanCatalog document = PortolanCatalog.open(source, StacReaderBackend.LIGHTWEIGHT);
        ObjectNode data = document.data();
        if (kind(text(data, "type")) == PortolanDocumentKind.COLLECTION) {
            String title = fallback(text(data, "title"), document.id());
            return document.assets().stream()
                    .map(asset -> asset(asset, document.id(), title))
                    .toList();
        }
        return document.collections().stream()
                .flatMap(collection -> collection.assets().stream()
                        .map(asset -> asset(asset, collection.id(), fallback(collection.title(), collection.id()))))
                .toList();
    }

    private PortolanNavigationLink navigationLink(URI parent, dev.geoverse.portolan.PortolanLink link) {
        PortolanDocumentKind kind = linkedKind(link);
        URI thumbnail = null;
        if (kind == PortolanDocumentKind.COLLECTION && sameOrigin(parent, link.href())) {
            try {
                thumbnail = open(link.href()).metadata().thumbnail();
            } catch (RuntimeException ignored) {
                // A child preview is optional and must not make its parent unusable.
            }
        }
        return new PortolanNavigationLink(
                link.rel(),
                link.href(),
                fallback(link.title(), filename(link.href())),
                link.mediaType(),
                kind,
                thumbnail);
    }

    private static PortolanDocumentKind linkedKind(dev.geoverse.portolan.PortolanLink link) {
        String declared = text(link.raw(), "portolan_registry:kind");
        if (declared != null) {
            PortolanDocumentKind kind = kind(declared);
            if (kind != PortolanDocumentKind.UNKNOWN) return kind;
        }
        String path = link.href().getPath();
        if (path != null) {
            String normalized = path.toLowerCase();
            if (normalized.endsWith("/collection.json") || normalized.endsWith("/collection")) {
                return PortolanDocumentKind.COLLECTION;
            }
            if (normalized.endsWith("/catalog.json") || normalized.endsWith("/catalog")) {
                return PortolanDocumentKind.CATALOG;
            }
        }
        return "item".equals(link.rel()) ? PortolanDocumentKind.ITEM : PortolanDocumentKind.UNKNOWN;
    }

    private static boolean sameOrigin(URI parent, URI child) {
        if (parent == null || child == null) return false;
        if ("file".equalsIgnoreCase(parent.getScheme()) && "file".equalsIgnoreCase(child.getScheme())) return true;
        return parent.getScheme() != null
                && parent.getScheme().equalsIgnoreCase(child.getScheme())
                && parent.getHost() != null
                && parent.getHost().equalsIgnoreCase(child.getHost())
                && effectivePort(parent) == effectivePort(child);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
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

    private static PortolanDocumentMetadata metadata(PortolanCatalog document, ObjectNode data) {
        List<String> providers = new ArrayList<>();
        JsonNode providerNodes = data.get("providers");
        if (providerNodes != null && providerNodes.isArray()) {
            providerNodes.forEach(provider -> {
                JsonNode name = provider.get("name");
                if (name != null && name.isString()) providers.add(name.stringValue());
            });
        }
        List<String> keywords = strings(data.get("keywords"));
        List<Double> bbox = numbers(data.at("/extent/spatial/bbox/0"));
        if (bbox.isEmpty()) bbox = numbers(data.get("bbox"));
        String start = temporal(data, 0);
        String end = temporal(data, 1);
        String collectionId = kind(text(data, "type")) == PortolanDocumentKind.COLLECTION ? document.id() : null;
        String collectionTitle = collectionId == null ? null : fallback(text(data, "title"), document.id());
        List<PortolanAssetView> assets = document.assets().stream()
                .map(asset -> asset(asset, collectionId, collectionTitle))
                .toList();
        URI thumbnail = assets.stream()
                .filter(asset -> asset.roles().contains("thumbnail"))
                .map(PortolanAssetView::href)
                .findFirst()
                .orElseGet(() -> document.links().stream()
                        .filter(link -> "preview".equals(link.rel()) || "thumbnail".equals(link.rel()))
                        .map(link -> link.href())
                        .findFirst()
                        .orElse(null));
        return new PortolanDocumentMetadata(
                text(data, "license"), providers, keywords, bbox, start, end, thumbnail, assets, data.toPrettyString());
    }

    private static PortolanAssetView asset(PortolanAsset asset, String collectionId, String collectionTitle) {
        return new PortolanAssetView(
                asset.key(),
                asset.href(),
                asset.mediaType(),
                asset.roles(),
                asset.title(),
                asset.description(),
                collectionId,
                collectionTitle);
    }

    private static List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(value -> {
                if (value.isString()) values.add(value.stringValue());
            });
        }
        return values;
    }

    private static List<Double> numbers(JsonNode node) {
        List<Double> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(value -> {
                if (value.isNumber()) values.add(value.doubleValue());
            });
        }
        return values;
    }

    private static String temporal(ObjectNode data, int index) {
        JsonNode value = data.at("/extent/temporal/interval/0/" + index);
        return value != null && value.isString() ? value.stringValue() : null;
    }
}
