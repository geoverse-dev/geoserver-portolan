package dev.geoverse.geoserver.portolan;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.geoserver.catalog.Catalog;
import dev.geoverse.portolan.PortolanRegistry;
import dev.geoverse.portolan.RegistryCatalogEntry;

/** Registry workflow used by the GeoServer Web UI. */
public final class PortolanRegistryFacade {
    private final PortolanPlanner planner;
    private final Function<PortolanPublicationPlan, PortolanProvisionResult> provision;
    private final RegistryAccess registry;
    private final PortolanStylePlanAnalyzer stylePlans;

    public PortolanRegistryFacade(Catalog catalog) {
        this(catalog, new PortolanStoreReadiness());
    }

    public PortolanRegistryFacade(Catalog catalog, PortolanStoreReadiness readiness) {
        this(
                new PortolanPlanner(catalog, readiness),
                new PortolanProvisioner(catalog, readiness.geoParquetStore())::provision,
                new PortolanJavaRegistryAccess());
    }

    PortolanRegistryFacade(
            PortolanPlanner planner,
            Function<PortolanPublicationPlan, PortolanProvisionResult> provision,
            RegistryAccess registry) {
        this.planner = planner;
        this.provision = provision;
        this.registry = registry;
        this.stylePlans = new PortolanStylePlanAnalyzer();
    }

    public List<RegistryCatalogEntry> listCatalogs(String registryUrl) {
        return registry.load(registryUrlOrDefault(registryUrl), null, null);
    }

    public PortolanPublicationPlan planRegistryCatalog(String registryUrl, String catalogId, String workspaceName) {
        return planRegistryCatalog(registryUrl, catalogId, workspaceName, false);
    }

    public PortolanPublicationPlan planRegistryCatalog(
            String registryUrl, String catalogId, String workspaceName, boolean importDefaultStyles) {
        Path localCatalog = download(registryUrl, catalogId);
        return stylePlans.analyze(planner.plan(localCatalog, workspaceName, importDefaultStyles));
    }

    public PortolanProvisionResult provisionRegistryCatalog(
            String registryUrl, String catalogId, String workspaceName) {
        return provisionRegistryCatalog(registryUrl, catalogId, workspaceName, false);
    }

    public PortolanProvisionResult provisionRegistryCatalog(
            String registryUrl, String catalogId, String workspaceName, boolean importDefaultStyles) {
        PortolanPublicationPlan plan = planRegistryCatalog(registryUrl, catalogId, workspaceName, importDefaultStyles);
        return provision.apply(plan);
    }

    public PortolanProvisionResult provision(PortolanPublicationPlan plan) {
        return provision.apply(plan);
    }

    /** Plans either a full catalog or one directly selected collection. */
    public PortolanPublicationPlan planDocument(URI documentUri, String workspaceName, boolean importDefaultStyles) {
        PortolanBrowserDocument document = new PortolanCatalogBrowser().open(documentUri);
        if (document.kind() == PortolanDocumentKind.CATALOG) {
            return stylePlans.analyze(planner.plan(documentUri, workspaceName, importDefaultStyles));
        }
        if (document.kind() != PortolanDocumentKind.COLLECTION) {
            throw new IllegalArgumentException("Only STAC catalogs and collections can be planned");
        }
        Path wrapper = null;
        try {
            wrapper = Files.createTempFile("portolan-selected-collection-", ".json");
            String href = documentUri.toASCIIString().replace("\\", "\\\\").replace("\"", "\\\"");
            String collectionId = document.id().replace("\\", "\\\\").replace("\"", "\\\"");
            Files.writeString(
                    wrapper,
                    "{\"type\":\"Catalog\",\"id\":\""
                            + collectionId
                            + "\",\"links\":[{\"rel\":\"child\",\"href\":\""
                            + href
                            + "\"}]}");
            return stylePlans.analyze(planner.plan(wrapper, workspaceName, importDefaultStyles));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot plan selected Portolan collection " + documentUri, e);
        } finally {
            if (wrapper != null) {
                try {
                    Files.deleteIfExists(wrapper);
                } catch (Exception ignored) {
                    // Temporary cleanup is best effort.
                }
            }
        }
    }

    private Path download(String registryUrl, String catalogId) {
        try {
            List<RegistryCatalogEntry> entries = registry.load(registryUrlOrDefault(registryUrl), Set.of(catalogId), 1);
            if (entries.isEmpty()) {
                throw new IllegalArgumentException("Catalog not found in registry: " + catalogId);
            }
            Path cacheDir = Files.createTempDirectory("geoserver-portolan-");
            return registry.download(entries.get(0).url(), cacheDir);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load Portolan catalog " + catalogId, e);
        }
    }

    private String registryUrlOrDefault(String registryUrl) {
        return registryUrl == null || registryUrl.isBlank() ? PortolanRegistry.DEFAULT_REGISTRY_URL : registryUrl;
    }

    interface RegistryAccess {
        List<RegistryCatalogEntry> load(String registryUrl, Set<String> catalogIds, Integer limit);

        Path download(String catalogUrl, Path outputDirectory);
    }

    private static final class PortolanJavaRegistryAccess implements RegistryAccess {
        @Override
        public List<RegistryCatalogEntry> load(String registryUrl, Set<String> catalogIds, Integer limit) {
            return PortolanRegistry.loadRegistryEntries(registryUrl, null, catalogIds, false, limit);
        }

        @Override
        public Path download(String catalogUrl, Path outputDirectory) {
            return PortolanRegistry.downloadRegistryCatalog(catalogUrl, outputDirectory, null);
        }
    }
}
