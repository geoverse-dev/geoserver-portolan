package io.multivers.geoserver.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortolanStylePlanAnalyzerTest {
    private static final URI STYLE = URI.create("https://example.test/styles/default.json");
    private static final URI PMTILES = URI.create("https://example.test/bestuurlijke_gebieden.pmtiles");
    private static final String MUNICIPAL_STYLE =
            """
            {"version":8,
             "sources":{"admin":{"type":"vector","url":"pmtiles://../bestuurlijke_gebieden.pmtiles"}},
             "layers":[{"id":"municipalities","type":"fill","source":"admin","source-layer":"gemeenten"}]}
            """;

    @Test
    void marksClearlyUnrelatedCollectionAssetsBeforeProvisioning() {
        PortolanPublicationPlan analyzed = new PortolanStylePlanAnalyzer(uri -> MUNICIPAL_STYLE)
                .analyze(new PortolanPublicationPlan(
                        "kadaster",
                        "https://example.test/catalog.json",
                        "nl",
                        List.of(
                                entry("gemeentegebied", PortolanResourceFormat.GEOPARQUET),
                                entry("provinciegebied", PortolanResourceFormat.GEOPARQUET),
                                entry("bestuurlijke_gebieden", PortolanResourceFormat.PMTILES)),
                        true));

        assertEquals(
                PortolanStylePlanAction.SKIPPED_UNSUPPORTED,
                analyzed.entries().get(0).defaultStyle().action());
        assertTrue(analyzed.entries().get(0).defaultStyle().reason().contains("source-layer gemeenten"));
        assertEquals(
                PortolanStylePlanAction.SKIPPED_UNSUPPORTED,
                analyzed.entries().get(1).defaultStyle().action());
        assertEquals(
                PortolanStylePlanAction.IMPORT,
                analyzed.entries().get(2).defaultStyle().action());
    }

    private static PortolanPublicationEntry entry(String asset, PortolanResourceFormat format) {
        URI href = format == PortolanResourceFormat.PMTILES
                ? PMTILES
                : URI.create("https://example.test/" + asset + ".parquet");
        return new PortolanPublicationEntry(
                "bestuurlijke_gebieden",
                "bestuurlijke_gebieden__" + asset,
                "bestuurlijke_gebieden__" + asset,
                format,
                href,
                null,
                PortolanPlanAction.CREATE,
                null,
                new PortolanDefaultStyle(
                        PortolanStylePlanAction.IMPORT,
                        "styles/default",
                        STYLE,
                        "application/vnd.mapbox.style+json",
                        List.of("style"),
                        "style",
                        null));
    }
}
