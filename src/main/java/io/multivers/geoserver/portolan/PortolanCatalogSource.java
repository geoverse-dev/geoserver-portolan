package io.multivers.geoserver.portolan;

import java.io.Serializable;
import java.net.URI;
import java.time.Instant;

/** Configuration and last known health of a federated Portolan source. */
public record PortolanCatalogSource(
        String id,
        String name,
        URI url,
        PortolanSourceType type,
        boolean enabled,
        boolean builtIn,
        Instant lastChecked,
        String status,
        String message)
        implements Serializable {

    public PortolanCatalogSource withEnabled(boolean value) {
        return new PortolanCatalogSource(id, name, url, type, value, builtIn, lastChecked, status, message);
    }
}
