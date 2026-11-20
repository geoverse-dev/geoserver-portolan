package io.multivers.geoserver.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.geoserver.platform.resource.FileSystemResourceStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortolanSourceRepositoryTest {
    @TempDir
    Path dataDirectory;

    @Test
    void cleanRepositoryContainsTheTwoEnabledBuiltInSources() {
        List<PortolanCatalogSource> sources = new PortolanSourceRepository(dataDirectory).list();

        assertEquals(
                List.of("geomermaids", "portolan-registry"),
                sources.stream().map(PortolanCatalogSource::id).toList());
        assertTrue(sources.stream().allMatch(PortolanCatalogSource::enabled));
        assertTrue(sources.stream().allMatch(PortolanCatalogSource::builtIn));
        assertEquals(
                URI.create(PortolanSourceRepository.GEOMERMAIDS_URL),
                sources.stream()
                        .filter(source -> source.id().equals("geomermaids"))
                        .findFirst()
                        .orElseThrow()
                        .url());
    }

    @Test
    void customSourcesSurviveARepositoryRestartAndCanBeEditedAndDeleted() {
        PortolanSourceRepository repository =
                new PortolanSourceRepository(new FileSystemResourceStore(dataDirectory.toFile()));
        Instant checked = Instant.parse("2026-11-13T12:00:00Z");
        repository.add(new PortolanCatalogSource(
                "local-test",
                "Local test",
                URI.create("https://example.test/catalog.json"),
                PortolanSourceType.CATALOG,
                true,
                false,
                checked,
                "AVAILABLE",
                "Catalog loaded"));

        PortolanSourceRepository restarted = new PortolanSourceRepository(dataDirectory);
        PortolanCatalogSource loaded = restarted.list().stream()
                .filter(source -> source.id().equals("local-test"))
                .findFirst()
                .orElseThrow();
        assertEquals("Local test", loaded.name());
        assertEquals(checked, loaded.lastChecked());
        assertEquals("AVAILABLE", loaded.status());

        restarted.update(new PortolanCatalogSource(
                "local-test",
                "Edited",
                URI.create("http://catalog.example.test/root.json"),
                PortolanSourceType.REGISTRY,
                false,
                false,
                null,
                null,
                null));
        PortolanCatalogSource edited = restarted.list().stream()
                .filter(source -> source.id().equals("local-test"))
                .findFirst()
                .orElseThrow();
        assertEquals("Edited", edited.name());
        assertEquals(PortolanSourceType.REGISTRY, edited.type());
        assertFalse(edited.enabled());

        restarted.delete("local-test");
        assertFalse(restarted.list().stream().anyMatch(source -> source.id().equals("local-test")));
        assertTrue(Files.isRegularFile(dataDirectory.resolve("portolan/sources.properties")));
    }

    @Test
    void rejectsAMissingResourceStore() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PortolanSourceRepository((org.geoserver.platform.resource.ResourceStore) null));
    }

    @Test
    void builtInSourcesCanBeDisabledButNotRemovedOrRepointed() {
        PortolanSourceRepository repository = new PortolanSourceRepository(dataDirectory);
        PortolanCatalogSource builtIn = repository.list().stream()
                .filter(source -> source.id().equals("geomermaids"))
                .findFirst()
                .orElseThrow();

        repository.update(new PortolanCatalogSource(
                builtIn.id(),
                "Changed name",
                URI.create("https://evil.example.test/catalog.json"),
                PortolanSourceType.REGISTRY,
                false,
                false,
                Instant.parse("2026-11-13T13:00:00Z"),
                "ERROR",
                "Unavailable"));
        repository.delete("geomermaids");

        PortolanCatalogSource persisted = new PortolanSourceRepository(dataDirectory)
                .list().stream()
                        .filter(source -> source.id().equals("geomermaids"))
                        .findFirst()
                        .orElseThrow();
        assertEquals("Geomermaids catalogs", persisted.name());
        assertEquals(URI.create(PortolanSourceRepository.GEOMERMAIDS_URL), persisted.url());
        assertEquals(PortolanSourceType.CATALOG, persisted.type());
        assertFalse(persisted.enabled());
        assertTrue(persisted.builtIn());
        assertEquals("ERROR", persisted.status());
    }

    @Test
    void validatesDuplicateIdsRequiredFieldsAndHttpUrls() {
        PortolanSourceRepository repository = new PortolanSourceRepository(dataDirectory);
        PortolanCatalogSource valid = source("custom", "https://example.test/catalog.json");
        repository.add(valid);

        assertThrows(IllegalArgumentException.class, () -> repository.add(valid));
        assertThrows(IllegalArgumentException.class, () -> repository.add(source("Bad ID", "https://example.test")));
        assertThrows(
                IllegalArgumentException.class, () -> repository.add(source("ftp", "ftp://example.test/catalog.json")));
        assertThrows(
                IllegalArgumentException.class,
                () -> repository.add(new PortolanCatalogSource(
                        "blank",
                        " ",
                        URI.create("https://example.test"),
                        PortolanSourceType.CATALOG,
                        true,
                        false,
                        null,
                        null,
                        null)));
        assertThrows(
                IllegalArgumentException.class, () -> repository.update(source("missing", "https://example.test")));
        assertThrows(IllegalArgumentException.class, () -> repository.setEnabled("missing", true));
    }

    @Test
    void disablingCustomSourcePersistsAndDeletingUnknownSourceIsHarmless() {
        PortolanSourceRepository repository = new PortolanSourceRepository(dataDirectory);
        repository.add(source("custom", "https://example.test/catalog.json"));
        repository.setEnabled("custom", false);
        repository.delete("unknown");

        assertFalse(new PortolanSourceRepository(dataDirectory)
                .list().stream()
                        .filter(source -> source.id().equals("custom"))
                        .findFirst()
                        .orElseThrow()
                        .enabled());
    }

    private static PortolanCatalogSource source(String id, String url) {
        return new PortolanCatalogSource(
                id, id, URI.create(url), PortolanSourceType.CATALOG, true, false, null, null, null);
    }
}
