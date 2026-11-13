package io.multivers.geoserver.portolan;

import java.net.URI;

/** A navigable STAC relationship rendered as a catalog or collection card. */
public record PortolanNavigationLink(String relation, URI href, String title, String mediaType) {}
