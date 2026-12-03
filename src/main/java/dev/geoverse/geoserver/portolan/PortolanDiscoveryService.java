package dev.geoverse.geoserver.portolan;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import dev.geoverse.portolan.PortolanRegistry;
import dev.geoverse.portolan.RegistryCatalogEntry;

/** Common discovery API for registry exports and direct Portolan/STAC catalogs. */
public final class PortolanDiscoveryService {
    private final PortolanSourceRepository sources;
    private final PortolanCatalogBrowser browser;
    private final RegistryLoader registries;
    private final PortolanRemoteAccessPolicy accessPolicy;
    private final Map<URI, CachedDocument> cache = new ConcurrentHashMap<>();
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    public PortolanDiscoveryService(PortolanSourceRepository sources) {
        this(
                sources,
                new PortolanCatalogBrowser(),
                PortolanDiscoveryService::loadRegistry,
                new PortolanRemoteAccessPolicy(Boolean.getBoolean("GEOSERVER_PORTOLAN_ALLOW_PRIVATE_NETWORKS")));
    }

    PortolanDiscoveryService(
            PortolanSourceRepository sources, PortolanCatalogBrowser browser, RegistryLoader registries) {
        this(sources, browser, registries, new PortolanRemoteAccessPolicy(true));
    }

    PortolanDiscoveryService(
            PortolanSourceRepository sources,
            PortolanCatalogBrowser browser,
            RegistryLoader registries,
            PortolanRemoteAccessPolicy accessPolicy) {
        this.sources = sources;
        this.browser = browser;
        this.registries = registries;
        this.accessPolicy = accessPolicy;
    }

    public List<PortolanCatalogSource> sources() {
        return sources.list();
    }

    /** Expands a selected catalog into the assets declared by all descendant collections. */
    public List<PortolanAssetView> importAssets(URI document) {
        accessPolicy.validate(document);
        return browser.importAssets(document);
    }

    public PortolanBrowserDocument openSource(String sourceId) {
        PortolanCatalogSource source = source(sourceId);
        if (!source.enabled()) throw new IllegalStateException("Portolan source is disabled: " + sourceId);
        if (source.type() == PortolanSourceType.CATALOG) return open(source.url());
        accessPolicy.validate(source.url());
        List<PortolanNavigationLink> children = registries.load(source.url().toString()).stream()
                .map(entry -> new PortolanNavigationLink(
                        "child", URI.create(entry.url()), fallback(entry.title(), entry.id()), "application/json"))
                .toList();
        return new PortolanBrowserDocument(
                source.url(),
                PortolanDocumentKind.CATALOG,
                source.id(),
                source.name(),
                "Catalogs published by " + source.name(),
                children,
                emptyMetadata());
    }

    public PortolanBrowserDocument open(URI document) {
        accessPolicy.validate(document);
        CachedDocument cached = cache.get(document);
        if (cached != null && cached.loadedAt().plus(CACHE_TTL).isAfter(Instant.now())) return cached.document();
        PortolanBrowserDocument loaded = browser.open(document);
        cache.put(document, new CachedDocument(loaded, Instant.now()));
        return loaded;
    }

    public PortolanBrowserDocument refresh(URI document) {
        cache.remove(document);
        return open(document);
    }

    public List<PortolanNavigationLink> search(PortolanBrowserDocument document, String query) {
        if (query == null || query.isBlank()) return document.children();
        String expected = query.toLowerCase(Locale.ROOT);
        return document.children().stream()
                .filter(link -> link.title() != null
                        && link.title().toLowerCase(Locale.ROOT).contains(expected))
                .toList();
    }

    private PortolanCatalogSource source(String id) {
        return sources.list().stream()
                .filter(source -> source.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown Portolan source: " + id));
    }

    private static List<RegistryCatalogEntry> loadRegistry(String url) {
        return PortolanRegistry.loadRegistryEntries(url, null, null, false, null);
    }

    private static String fallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static PortolanDocumentMetadata emptyMetadata() {
        return new PortolanDocumentMetadata(null, List.of(), List.of(), List.of(), null, null, null, List.of(), "{}");
    }

    @FunctionalInterface
    interface RegistryLoader {
        List<RegistryCatalogEntry> load(String url);
    }

    private record CachedDocument(PortolanBrowserDocument document, Instant loadedAt) {}
}
