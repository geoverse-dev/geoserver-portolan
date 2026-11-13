package io.multivers.geoserver.portolan;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

/** Atomic data-directory persistence for built-in and administrator-defined sources. */
public final class PortolanSourceRepository {
    public static final String PORTOLAN_REGISTRY_URL =
            "https://raw.githubusercontent.com/portolan-sdi/portolan-registry/refs/heads/main/exports/catalogs.json";
    public static final String GEOMERMAIDS_URL = "https://catalog.geomermaids.com/catalog.json";

    private static final Pattern VALID_ID = Pattern.compile("[a-z0-9][a-z0-9._-]*");
    private static final List<PortolanCatalogSource> DEFAULTS = List.of(
            source(
                    "portolan-registry",
                    "Portolan Registry",
                    PORTOLAN_REGISTRY_URL,
                    PortolanSourceType.REGISTRY,
                    true),
            source("geomermaids", "Geomermaids catalogs", GEOMERMAIDS_URL, PortolanSourceType.CATALOG, true));

    private final Path configuration;

    public PortolanSourceRepository(Path dataDirectory) {
        this.configuration = dataDirectory.resolve("portolan").resolve("sources.properties");
    }

    public synchronized List<PortolanCatalogSource> list() {
        Properties properties = load();
        Map<String, PortolanCatalogSource> sources = new LinkedHashMap<>();
        for (PortolanCatalogSource source : DEFAULTS) {
            sources.put(source.id(), read(properties, source.id(), source));
        }
        for (String id : properties.getProperty("custom.ids", "").split(",")) {
            if (!id.isBlank()) {
                sources.put(id, read(properties, id, null));
            }
        }
        return sources.values().stream()
                .sorted(Comparator.comparing(PortolanCatalogSource::builtIn).reversed()
                        .thenComparing(PortolanCatalogSource::name))
                .toList();
    }

    public synchronized void add(PortolanCatalogSource source) {
        PortolanCatalogSource valid = validate(source, false);
        if (find(valid.id()) != null) {
            throw new IllegalArgumentException("Duplicate Portolan source id: " + valid.id());
        }
        Properties properties = load();
        List<String> ids = customIds(properties);
        ids.add(valid.id());
        properties.setProperty("custom.ids", String.join(",", ids));
        write(properties, valid);
        store(properties);
    }

    public synchronized void update(PortolanCatalogSource source) {
        PortolanCatalogSource existing = find(source.id());
        if (existing == null) {
            throw new IllegalArgumentException("Unknown Portolan source id: " + source.id());
        }
        PortolanCatalogSource valid = validate(source, existing.builtIn());
        if (existing.builtIn()) {
            valid = new PortolanCatalogSource(
                    existing.id(),
                    existing.name(),
                    existing.url(),
                    existing.type(),
                    valid.enabled(),
                    true,
                    valid.lastChecked(),
                    valid.status(),
                    valid.message());
        }
        Properties properties = load();
        write(properties, valid);
        store(properties);
    }

    public synchronized void setEnabled(String id, boolean enabled) {
        PortolanCatalogSource source = find(id);
        if (source == null) {
            throw new IllegalArgumentException("Unknown Portolan source id: " + id);
        }
        update(source.withEnabled(enabled));
    }

    public synchronized void delete(String id) {
        PortolanCatalogSource source = find(id);
        if (source == null) return;
        if (source.builtIn()) {
            setEnabled(id, false);
            return;
        }
        Properties properties = load();
        List<String> ids = customIds(properties);
        ids.remove(id);
        properties.setProperty("custom.ids", String.join(",", ids));
        remove(properties, id);
        store(properties);
    }

    private PortolanCatalogSource find(String id) {
        return list().stream().filter(source -> source.id().equals(id)).findFirst().orElse(null);
    }

    private Properties load() {
        Properties properties = new Properties();
        if (!Files.isRegularFile(configuration)) return properties;
        try (InputStream input = Files.newInputStream(configuration)) {
            properties.load(input);
            return properties;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read Portolan sources from " + configuration, e);
        }
    }

    private void store(Properties properties) {
        try {
            Files.createDirectories(configuration.getParent());
            Path temporary = Files.createTempFile(configuration.getParent(), "sources-", ".tmp");
            try {
                try (OutputStream output = Files.newOutputStream(temporary)) {
                    properties.store(output, "GeoServer Portolan catalog sources");
                }
                try {
                    Files.move(
                            temporary,
                            configuration,
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, configuration, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot persist Portolan sources to " + configuration, e);
        }
    }

    private static PortolanCatalogSource read(
            Properties properties, String id, PortolanCatalogSource defaultSource) {
        String prefix = "source." + id + ".";
        boolean builtIn = defaultSource != null;
        String name = properties.getProperty(prefix + "name", builtIn ? defaultSource.name() : id);
        String url = properties.getProperty(prefix + "url", builtIn ? defaultSource.url().toString() : "");
        PortolanSourceType type = PortolanSourceType.valueOf(
                properties.getProperty(prefix + "type", builtIn ? defaultSource.type().name() : "CATALOG"));
        boolean enabled = Boolean.parseBoolean(
                properties.getProperty(prefix + "enabled", builtIn ? Boolean.toString(defaultSource.enabled()) : "true"));
        return new PortolanCatalogSource(
                id,
                name,
                URI.create(url),
                type,
                enabled,
                builtIn,
                instant(properties.getProperty(prefix + "lastChecked")),
                blankToNull(properties.getProperty(prefix + "status")),
                blankToNull(properties.getProperty(prefix + "message")));
    }

    private static void write(Properties properties, PortolanCatalogSource source) {
        String prefix = "source." + source.id() + ".";
        properties.setProperty(prefix + "name", source.name());
        properties.setProperty(prefix + "url", source.url().toString());
        properties.setProperty(prefix + "type", source.type().name());
        properties.setProperty(prefix + "enabled", Boolean.toString(source.enabled()));
        set(properties, prefix + "lastChecked", source.lastChecked() == null ? null : source.lastChecked().toString());
        set(properties, prefix + "status", source.status());
        set(properties, prefix + "message", source.message());
    }

    private static void remove(Properties properties, String id) {
        String prefix = "source." + id + ".";
        new ArrayList<>(properties.stringPropertyNames()).stream()
                .filter(key -> key.startsWith(prefix))
                .forEach(properties::remove);
    }

    private static void set(Properties properties, String key, String value) {
        if (value == null || value.isBlank()) properties.remove(key);
        else properties.setProperty(key, value);
    }

    private static List<String> customIds(Properties properties) {
        List<String> ids = new ArrayList<>();
        for (String id : properties.getProperty("custom.ids", "").split(",")) {
            if (!id.isBlank()) ids.add(id);
        }
        return ids;
    }

    private static PortolanCatalogSource validate(PortolanCatalogSource source, boolean builtIn) {
        if (source == null) throw new IllegalArgumentException("Portolan source is required");
        if (source.id() == null || !VALID_ID.matcher(source.id()).matches()) {
            throw new IllegalArgumentException("Invalid Portolan source id: " + source.id());
        }
        if (source.name() == null || source.name().isBlank()) {
            throw new IllegalArgumentException("Portolan source name is required");
        }
        if (source.url() == null
                || source.url().getHost() == null
                || !("http".equalsIgnoreCase(source.url().getScheme())
                        || "https".equalsIgnoreCase(source.url().getScheme()))) {
            throw new IllegalArgumentException("Portolan source URL must use HTTP or HTTPS");
        }
        if (source.type() == null) throw new IllegalArgumentException("Portolan source type is required");
        return new PortolanCatalogSource(
                source.id(),
                source.name().trim(),
                source.url(),
                source.type(),
                source.enabled(),
                builtIn,
                source.lastChecked(),
                source.status(),
                source.message());
    }

    private static Instant instant(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static PortolanCatalogSource source(
            String id, String name, String url, PortolanSourceType type, boolean builtIn) {
        return new PortolanCatalogSource(id, name, URI.create(url), type, true, builtIn, null, null, null);
    }
}
