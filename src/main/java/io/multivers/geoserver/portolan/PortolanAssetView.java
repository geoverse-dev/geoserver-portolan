package io.multivers.geoserver.portolan;

import java.net.URI;
import java.util.List;

/** Compact asset metadata for discovery; it never reads the referenced dataset. */
public record PortolanAssetView(
        String key, URI href, String mediaType, List<String> roles, String title, String description) {
    public PortolanAssetView {
        roles = List.copyOf(roles);
    }
}
