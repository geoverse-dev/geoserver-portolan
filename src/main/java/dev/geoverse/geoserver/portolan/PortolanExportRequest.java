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
    static final int MAX_WORKSPACES = positiveIntegerProperty("GEOSERVER_PORTOLAN_EXPORT_MAX_WORKSPACES", 100);

    public PortolanExportRequest {
        if (workspaces == null) {
            throw new IllegalArgumentException("Select at least one workspace.");
        }
        workspaces = List.copyOf(workspaces);
        if (workspaces.isEmpty()) {
            throw new IllegalArgumentException("Select at least one workspace.");
        }
        if (workspaces.size() > MAX_WORKSPACES) {
            throw new IllegalArgumentException("The export exceeds the workspace limit of " + MAX_WORKSPACES + ".");
        }
        publicBaseUrl = PortolanExportUriPolicy.requirePublicBase(publicBaseUrl);
        if (mode == null) {
            throw new IllegalArgumentException("Select an export mode.");
        }
        if (mode == PortolanExportMode.PORTOLAN_0_3_0
                && (producer == null || producer.isBlank() || license == null || license.isBlank())) {
            throw new IllegalArgumentException(
                    "Portolan 0.3.0 export requires a producer name and a data license identifier. "
                            + "Enter values such as 'Example mapping agency' and 'CC-BY-4.0'.");
        }
    }

    private static int positiveIntegerProperty(String name, int fallback) {
        int value = Integer.getInteger(name, fallback);
        return value > 0 ? value : fallback;
    }
}
