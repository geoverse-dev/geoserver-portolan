package dev.geoverse.geoserver.portolan;

import java.io.Serializable;
import java.net.URI;

/** A navigable STAC relationship rendered as a catalog or collection card. */
public record PortolanNavigationLink(
        String relation, URI href, String title, String mediaType, PortolanDocumentKind kind, URI thumbnail)
        implements Serializable {

    public PortolanNavigationLink(String relation, URI href, String title, String mediaType) {
        this(relation, href, title, mediaType, PortolanDocumentKind.UNKNOWN, null);
    }
}
