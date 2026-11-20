package io.multivers.geoserver.portolan;

import java.io.Serializable;
import java.net.URI;
import java.util.List;

/** Compact asset metadata for discovery; it never reads the referenced dataset. */
public record PortolanAssetView(
        String key,
        URI href,
        String mediaType,
        List<String> roles,
        String title,
        String description,
        String collectionId,
        String collectionTitle)
        implements Serializable {
    public PortolanAssetView(
            String key, URI href, String mediaType, List<String> roles, String title, String description) {
        this(key, href, mediaType, roles, title, description, null, null);
    }

    public PortolanAssetView {
        roles = List.copyOf(roles);
    }
}
