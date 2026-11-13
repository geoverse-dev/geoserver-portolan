package io.multivers.geoserver.portolan;

import java.net.URI;
import java.util.List;

/** Framework-neutral view of one document in a Portolan/STAC hierarchy. */
public record PortolanBrowserDocument(
        URI href,
        PortolanDocumentKind kind,
        String id,
        String title,
        String description,
        List<PortolanNavigationLink> children) {

    public PortolanBrowserDocument {
        children = List.copyOf(children);
    }
}
