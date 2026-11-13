package io.multivers.geoserver.portolan;

import java.net.URI;
import java.util.List;

/** Human-oriented metadata extracted from a STAC document. */
public record PortolanDocumentMetadata(
        String license,
        List<String> providers,
        List<String> keywords,
        List<Double> bbox,
        String temporalStart,
        String temporalEnd,
        URI thumbnail,
        List<PortolanAssetView> assets,
        String rawJson) {
    public PortolanDocumentMetadata {
        providers = List.copyOf(providers);
        keywords = List.copyOf(keywords);
        bbox = List.copyOf(bbox);
        assets = List.copyOf(assets);
    }
}
