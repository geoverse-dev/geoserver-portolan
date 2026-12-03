package dev.geoverse.geoserver.portolan;

import java.net.URI;
import java.util.List;

/** Immutable settings for one catalog ZIP export. */
public record PortolanExportRequest(
        List<String> workspaces,
        URI publicBaseUrl,
        PortolanExportMode mode,
        boolean includeWms,
        boolean includeWfs,
        boolean includePublicSources,
        String producer,
        String license) {
    public PortolanExportRequest {
        workspaces = List.copyOf(workspaces);
        if (workspaces.isEmpty()) {
            throw new IllegalArgumentException("Select at least one workspace.");
        }
        if (publicBaseUrl == null || !"https".equalsIgnoreCase(publicBaseUrl.getScheme())) {
            throw new IllegalArgumentException("The public GeoServer URL must use HTTPS.");
        }
        if (mode == null) {
            throw new IllegalArgumentException("Select an export mode.");
        }
        if (mode == PortolanExportMode.PORTOLAN_0_3_0
                && (producer == null || producer.isBlank() || license == null || license.isBlank())) {
            throw new IllegalArgumentException("Strict Portolan export requires a producer and an SPDX license.");
        }
    }
}
