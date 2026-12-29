package dev.geoverse.geoserver.portolan;

import dev.geoverse.portolan.PortolanAuthoring;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.geoserver.catalog.Catalog;
import org.geoserver.catalog.FeatureTypeInfo;
import org.geoserver.catalog.LayerInfo;
import org.geoserver.catalog.ResourceInfo;
import org.geoserver.catalog.WorkspaceInfo;
import org.geotools.geometry.jts.ReferencedEnvelope;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Builds a static catalog from selected GeoServer workspaces. */
public final class PortolanCatalogExporter {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String README =
            """
            # GeoServer catalog export

            GeoServer generated this static catalog from selected workspaces.
            Service URLs refer to the public GeoServer endpoint configured during export.
            """;
    private static final String AGENTS =
            """
            # Catalog guidance

            Read catalog.json first. Follow child links to workspaces and collections.
            Treat WMS and WFS URLs as service access. Do not infer original storage credentials.
            """;
    private static final String VALIDATION =
            """
            # Validate this export

            Run `uvx rashid check --no-data . --json` after extracting the ZIP.

            A strict export must report `passed: true` when its remote assets meet the selected checks.
            For a STAC export, inspect `validator.passes` for `structural`.
            Rashid still runs Portolan metadata rules, so its overall result can be false for valid STAC.
            """;

    private final Catalog catalog;
    private final int maxLayers;
    private final int maxZipBytes;

    public PortolanCatalogExporter(Catalog catalog) {
        this(
                catalog,
                positiveIntegerProperty("GEOSERVER_PORTOLAN_EXPORT_MAX_LAYERS", 10_000),
                positiveIntegerProperty("GEOSERVER_PORTOLAN_EXPORT_MAX_ZIP_BYTES", 64 * 1024 * 1024));
    }

    PortolanCatalogExporter(Catalog catalog, int maxLayers, int maxZipBytes) {
        this.catalog = catalog;
        this.maxLayers = maxLayers;
        this.maxZipBytes = maxZipBytes;
    }

    public PortolanExportResult export(PortolanExportRequest request) {
        List<String> warnings = new ArrayList<>();
        List<PortolanAuthoring.ManagedDocument> documents = new ArrayList<>();
        List<PortolanAuthoring.Documentation> documentation = new ArrayList<>();
        documents.add(new PortolanAuthoring.ManagedDocument(
                "catalog.json",
                catalog("geoserver", "GeoServer catalog", "Selected GeoServer workspaces."),
                null,
                null));
        documentation.addAll(documentation("catalog.json", ""));

        Set<String> selected = new LinkedHashSet<>(request.workspaces());
        for (String workspaceName : selected) {
            WorkspaceInfo workspace = catalog.getWorkspaceByName(workspaceName);
            if (workspace == null) {
                throw new IllegalArgumentException("Workspace does not exist: " + workspaceName);
            }
            String workspaceKey = safeSegment(workspaceName) + "/catalog.json";
            documents.add(new PortolanAuthoring.ManagedDocument(
                    workspaceKey,
                    catalog(workspaceName, workspaceName, "Published layers in the " + workspaceName + " workspace."),
                    "catalog.json",
                    "child"));
            documentation.addAll(documentation(workspaceKey, safeSegment(workspaceName) + "/"));
            for (LayerInfo layer : layers(workspaceName)) {
                PortolanAuthoring.ManagedDocument entry =
                        collection(request, workspaceKey, workspaceName, layer, warnings);
                documents.add(entry);
                String prefix = entry.key().substring(0, entry.key().lastIndexOf('/') + 1);
                documentation.addAll(
                        documentation(entry.key(), prefix, collectionReadme(request, workspaceName, layer)));
            }
        }

        requireUniqueKeys(documents, documentation);

        Map<String, byte[]> files;
        if (request.mode() == PortolanExportMode.PORTOLAN_0_3_0) {
            PortolanAuthoring.CatalogGraph graph =
                    new PortolanAuthoring.CatalogGraph("0.3.0", documents, documentation);
            files = operations(new PortolanAuthoring.Planner().plan(graph));
        } else {
            files = flexibleFiles(documents, documentation);
        }
        files.put("VALIDATION.md", VALIDATION.getBytes(StandardCharsets.UTF_8));
        return new PortolanExportResult(zip(files, maxZipBytes), warnings);
    }

    private PortolanAuthoring.ManagedDocument collection(
            PortolanExportRequest request, String parent, String workspace, LayerInfo layer, List<String> warnings) {
        ResourceInfo resource = layer.getResource();
        String name = resource.getName();
        ObjectNode collection = JSON.createObjectNode();
        collection.put("type", "Collection");
        collection.put("stac_version", "1.1.0");
        collection.put("id", safeSegment(workspace + "-" + name).toLowerCase(Locale.ROOT));
        collection.put("title", present(resource.getTitle(), name));
        collection.put("description", present(resource.getAbstract(), "GeoServer layer " + workspace + ":" + name));
        collection.put("license", request.mode() == PortolanExportMode.PORTOLAN_0_3_0 ? request.license() : "other");
        if (request.mode() == PortolanExportMode.PORTOLAN_0_3_0) {
            ObjectNode provider = JSON.createObjectNode();
            provider.put("name", request.producer());
            provider.put("url", request.publicBaseUrl().toString());
            provider.set("roles", JSON.createArrayNode().add("producer").add("host"));
            collection.set("providers", JSON.createArrayNode().add(provider));
        }
        collection.set("extent", extent(resource.getLatLonBoundingBox()));
        collection.set("links", serviceLinks(request, workspace, resource));
        ObjectNode assets = JSON.createObjectNode();
        if (request.mode() == PortolanExportMode.STAC
                && request.includeWfs()
                && resource instanceof FeatureTypeInfo) {
            assets.set(
                    "wfs",
                    describedAsset(
                            wfs(request.publicBaseUrl(), workspace, name),
                            "application/geo+json",
                            "GeoServer WFS",
                            "Features served by GeoServer.",
                            "data"));
        }
        if (request.mode() == PortolanExportMode.STAC && request.includeWms()) {
            assets.set(
                    "wms",
                    describedAsset(
                            wms(request.publicBaseUrl(), workspace, name, resource.getLatLonBoundingBox()),
                            "image/png",
                            "GeoServer WMS",
                            "Rendered map served by GeoServer.",
                            "visual"));
        }
        String source = source(resource);
        if (request.includePublicSources() && source != null) {
            if (publicUri(source)) {
                if (request.mode() == PortolanExportMode.PORTOLAN_0_3_0 && isPmtiles(source)) {
                    throw new IllegalArgumentException("Layer " + workspace + ":" + name
                            + " exposes PMTiles without its primary GeoParquet data and MapLibre style. "
                            + "A strict Portolan 0.3.0 export cannot infer those resources. "
                            + "Publish the primary data metadata or use the STAC export contract.");
                }
                assets.set(
                        "source",
                        describedAsset(
                                source,
                                mediaType(source),
                                "Published source",
                                "Public source registered by GeoServer.",
                                "data",
                                "source"));
            } else {
                warnings.add(workspace + ":" + name + " source was omitted because it is not a public HTTPS URL.");
            }
        }
        if (request.mode() == PortolanExportMode.PORTOLAN_0_3_0
                && (!request.includePublicSources() || source == null || !publicUri(source))) {
            throw new IllegalArgumentException(
                    "Layer " + workspace + ":" + name + " has no public Portolan-compatible source asset.");
        }
        if (request.mode() == PortolanExportMode.PORTOLAN_0_3_0) {
            if (!request.includeWms()) {
                throw new IllegalArgumentException("Layer " + workspace + ":" + name
                        + " requires WMS in a strict Portolan 0.3.0 export so GeoServer can provide "
                        + "the required thumbnail. Enable Include WMS or use the STAC export contract.");
            }
            assets.set(
                    "thumbnail",
                    describedAsset(
                            wms(request.publicBaseUrl(), workspace, name, resource.getLatLonBoundingBox()),
                            "image/png",
                            "Default map preview",
                            "Thumbnail rendered by GeoServer with the layer's default style.",
                            "thumbnail"));
        }
        collection.set("assets", assets);
        String key = safeSegment(workspace) + "/" + safeSegment(name) + "/collection.json";
        return new PortolanAuthoring.ManagedDocument(key, collection, parent, "child");
    }

    private List<LayerInfo> layers(String workspace) {
        List<LayerInfo> selected = catalog.getLayers().stream()
                .filter(LayerInfo::enabled)
                .filter(layer ->
                        layer.getResource() != null && layer.getResource().getNamespace() != null)
                .filter(layer ->
                        workspace.equals(layer.getResource().getNamespace().getPrefix()))
                .sorted((left, right) -> left.getResource()
                        .getName()
                        .compareTo(right.getResource().getName()))
                .toList();
        if (selected.size() > maxLayers) {
            throw new IllegalArgumentException(
                    "Workspace " + workspace + " exceeds the layer limit of " + maxLayers + ".");
        }
        return selected;
    }

    private static ObjectNode catalog(String id, String title, String description) {
        ObjectNode value = JSON.createObjectNode();
        value.put("type", "Catalog");
        value.put("stac_version", "1.1.0");
        value.put("id", id);
        value.put("title", title);
        value.put("description", description);
        value.set("links", JSON.createArrayNode());
        if ("geoserver".equals(id)) {
            addLink(value, "root", "catalog.json", "application/json", title);
        }
        return value;
    }

    private static ObjectNode extent(ReferencedEnvelope bounds) {
        double minX = bounds == null || bounds.isEmpty() ? -180 : clamp(bounds.getMinX(), -180, 180);
        double minY = bounds == null || bounds.isEmpty() ? -90 : clamp(bounds.getMinY(), -90, 90);
        double maxX = bounds == null || bounds.isEmpty() ? 180 : clamp(bounds.getMaxX(), -180, 180);
        double maxY = bounds == null || bounds.isEmpty() ? 90 : clamp(bounds.getMaxY(), -90, 90);
        ObjectNode extent = JSON.createObjectNode();
        ObjectNode spatial = JSON.createObjectNode();
        ArrayNode boxes = JSON.createArrayNode();
        boxes.add(JSON.createArrayNode().add(minX).add(minY).add(maxX).add(maxY));
        spatial.set("bbox", boxes);
        ObjectNode temporal = JSON.createObjectNode();
        temporal.set(
                "interval",
                JSON.createArrayNode().add(JSON.createArrayNode().addNull().addNull()));
        extent.set("spatial", spatial);
        extent.set("temporal", temporal);
        return extent;
    }

    private static ArrayNode serviceLinks(
            PortolanExportRequest request, String workspace, ResourceInfo resource) {
        ArrayNode links = JSON.createArrayNode();
        if (request.includeWfs() && resource instanceof FeatureTypeInfo) {
            links.add(link(
                    "service",
                    endpoint(request.publicBaseUrl(), workspace, "wfs")
                            + "?service=WFS&version=2.0.0&request=GetCapabilities",
                    "application/xml",
                    "GeoServer WFS"));
        }
        if (request.includeWms()) {
            links.add(link(
                    "service",
                    endpoint(request.publicBaseUrl(), workspace, "wms")
                            + "?service=WMS&version=1.3.0&request=GetCapabilities",
                    "application/xml",
                    "GeoServer WMS"));
        }
        return links;
    }

    private static ObjectNode link(String rel, String href, String type, String title) {
        ObjectNode value = JSON.createObjectNode();
        value.put("rel", rel);
        value.put("href", href);
        value.put("type", type);
        value.put("title", title);
        return value;
    }

    private static ObjectNode asset(String href, String type, String... roles) {
        ObjectNode value = JSON.createObjectNode();
        value.put("href", href);
        value.put("type", type);
        ArrayNode roleValues = JSON.createArrayNode();
        for (String role : roles) {
            roleValues.add(role);
        }
        value.set("roles", roleValues);
        return value;
    }

    private static ObjectNode describedAsset(
            String href, String type, String title, String description, String... roles) {
        ObjectNode value = asset(href, type, roles);
        value.put("title", title);
        value.put("description", description);
        return value;
    }

    private static String wfs(URI base, String workspace, String layer) {
        return endpoint(base, workspace, "wfs") + "?service=WFS&version=2.0.0&request=GetFeature&typeNames="
                + encode(workspace + ":" + layer) + "&outputFormat=application%2Fjson";
    }

    private static String wms(URI base, String workspace, String layer, ReferencedEnvelope bounds) {
        double minX = bounds == null || bounds.isEmpty() ? -180 : bounds.getMinX();
        double minY = bounds == null || bounds.isEmpty() ? -90 : bounds.getMinY();
        double maxX = bounds == null || bounds.isEmpty() ? 180 : bounds.getMaxX();
        double maxY = bounds == null || bounds.isEmpty() ? 90 : bounds.getMaxY();
        return endpoint(base, workspace, "wms") + "?service=WMS&version=1.1.1&request=GetMap&layers="
                + encode(workspace + ":" + layer) + "&styles=&srs=EPSG%3A4326&bbox="
                + minX + "," + minY + "," + maxX + "," + maxY
                + "&width=1024&height=512&format=image%2Fpng&transparent=true";
    }

    private static String endpoint(URI base, String workspace, String service) {
        String root = base.toString().replaceAll("/+$", "");
        return root + "/" + encode(workspace) + "/" + service;
    }

    private static List<PortolanAuthoring.Documentation> documentation(String owner, String prefix) {
        return documentation(owner, prefix, README);
    }

    private static List<PortolanAuthoring.Documentation> documentation(String owner, String prefix, String readme) {
        return List.of(
                new PortolanAuthoring.Documentation(owner, prefix + "README.md", "describedby", readme, null),
                new PortolanAuthoring.Documentation(owner, prefix + "AGENTS.md", "agents", AGENTS, null));
    }

    private static String collectionReadme(PortolanExportRequest request, String workspace, LayerInfo layer) {
        ResourceInfo resource = layer.getResource();
        String name = resource.getName();
        String source = source(resource);
        String provenance =
                source != null && publicUri(source) ? source : endpoint(request.publicBaseUrl(), workspace, "wms");
        String producer = request.producer() == null || request.producer().isBlank() ? "GeoServer" : request.producer();
        String license = request.license() == null || request.license().isBlank() ? "other" : request.license();
        return "# " + present(resource.getTitle(), name) + "\n\n"
                + present(resource.getAbstract(), "GeoServer layer " + workspace + ":" + name) + "\n\n"
                + "Producer: " + producer + "\n\n"
                + "License: " + license + "\n\n"
                + "Source: " + provenance + "\n";
    }

    private static boolean isPmtiles(String href) {
        try {
            String path = URI.create(href).getPath();
            return path != null && path.toLowerCase(Locale.ROOT).endsWith(".pmtiles");
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static Map<String, byte[]> operations(PortolanAuthoring.WritePlan plan) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (PortolanAuthoring.Operation operation : plan.operations()) {
            if (!"put".equals(operation.kind())) {
                throw new IllegalStateException("A new export must not contain delete operations.");
            }
            files.put(operation.key(), operation.content());
        }
        return files;
    }

    private static Map<String, byte[]> flexibleFiles(
            List<PortolanAuthoring.ManagedDocument> documents, List<PortolanAuthoring.Documentation> documentation) {
        Map<String, PortolanAuthoring.ManagedDocument> indexed = new LinkedHashMap<>();
        documents.forEach(value -> indexed.put(value.key(), value));
        for (PortolanAuthoring.ManagedDocument value : documents) {
            ObjectNode document = value.document();
            document.set("links", document.path("links").deepCopy());
            if (value.parentKey() != null) {
                addLink(document, "root", relative(value.key(), "catalog.json"), "application/json", null);
                addLink(document, "parent", relative(value.key(), value.parentKey()), "application/json", null);
                addLink(
                        indexed.get(value.parentKey()).document(),
                        value.relation(),
                        relative(value.parentKey(), value.key()),
                        "application/json",
                        present(
                                value.document().path("title").stringValue(),
                                value.document().path("id").stringValue()));
            }
            addLink(
                    document,
                    "self",
                    value.key().substring(value.key().lastIndexOf('/') + 1),
                    "application/json",
                    null);
        }
        for (PortolanAuthoring.Documentation value : documentation) {
            addLink(
                    indexed.get(value.ownerKey()).document(),
                    value.relation(),
                    relative(value.ownerKey(), value.key()),
                    value.mediaType(),
                    null);
        }
        Map<String, byte[]> files = new LinkedHashMap<>();
        documents.forEach(value -> files.put(value.key(), PortolanAuthoring.serialize(value.document())));
        documentation.forEach(value -> files.put(value.key(), value.content().getBytes(StandardCharsets.UTF_8)));
        return files;
    }

    private static void addLink(ObjectNode owner, String rel, String href, String type, String title) {
        ArrayNode links = owner.withArray("links");
        links.add(link(rel, href, type, title == null ? rel : title));
    }

    private static String relative(String owner, String target) {
        java.nio.file.Path parent = java.nio.file.Path.of(owner).getParent();
        return (parent == null ? java.nio.file.Path.of(target) : parent.relativize(java.nio.file.Path.of(target)))
                .toString()
                .replace('\\', '/');
    }

    private static byte[] zip(Map<String, byte[]> files, int maxZipBytes) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip =
                    new ZipOutputStream(new LimitedOutputStream(bytes, maxZipBytes), StandardCharsets.UTF_8)) {
                for (Map.Entry<String, byte[]> file : files.entrySet()) {
                    zip.putNextEntry(new ZipEntry(file.getKey()));
                    zip.write(file.getValue());
                    zip.closeEntry();
                }
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create the catalog ZIP.", exception);
        }
    }

    private static String source(ResourceInfo resource) {
        Object value = resource.getMetadata().get(PortolanProvisioner.METADATA_ASSET);
        return value instanceof String text && !text.isBlank() ? text : null;
    }

    private static boolean publicUri(String value) {
        return PortolanExportUriPolicy.isPublicSource(value);
    }

    private static String mediaType(String href) {
        String path = URI.create(href).getPath().toLowerCase(Locale.ROOT);
        if (path.endsWith(".parquet")) return "application/vnd.apache.parquet";
        if (path.endsWith(".pmtiles")) return "application/vnd.pmtiles";
        if (path.endsWith(".tif") || path.endsWith(".tiff")) return "image/tiff; application=geotiff";
        if (path.endsWith(".gpkg")) return "application/geopackage+sqlite3";
        return "application/octet-stream";
    }

    private static String safeSegment(String value) {
        String result = value == null ? "" : value.replaceAll("[^A-Za-z0-9_.-]", "-");
        if (result.isBlank() || result.equals(".") || result.equals("..")) {
            throw new IllegalArgumentException("Name cannot be represented safely in the ZIP: " + value);
        }
        return result;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String present(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void requireUniqueKeys(
            List<PortolanAuthoring.ManagedDocument> documents, List<PortolanAuthoring.Documentation> documentation) {
        Set<String> keys = new LinkedHashSet<>();
        documents.forEach(value -> {
            if (!keys.add(value.key())) {
                throw new IllegalArgumentException("The export contains a duplicate output path: " + value.key());
            }
        });
        documentation.forEach(value -> {
            if (!keys.add(value.key())) {
                throw new IllegalArgumentException("The export contains a duplicate output path: " + value.key());
            }
        });
    }

    private static int positiveIntegerProperty(String name, int fallback) {
        int value = Integer.getInteger(name, fallback);
        return value > 0 ? value : fallback;
    }

    private static final class LimitedOutputStream extends OutputStream {
        private final OutputStream delegate;
        private final long limit;
        private long written;

        private LimitedOutputStream(OutputStream delegate, long limit) {
            this.delegate = delegate;
            this.limit = limit;
        }

        @Override
        public void write(int value) throws IOException {
            requireCapacity(1);
            delegate.write(value);
            written++;
        }

        @Override
        public void write(byte[] values, int offset, int length) throws IOException {
            requireCapacity(length);
            delegate.write(values, offset, length);
            written += length;
        }

        private void requireCapacity(int additional) throws IOException {
            if (written + additional > limit) {
                throw new IOException("The catalog ZIP exceeds the configured limit of " + limit + " bytes.");
            }
        }
    }
}
