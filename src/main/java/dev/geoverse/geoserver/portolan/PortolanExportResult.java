package dev.geoverse.geoserver.portolan;

import java.util.List;

/** ZIP bytes and non-fatal omissions from a catalog export. */
public record PortolanExportResult(byte[] content, List<String> warnings) {
    public PortolanExportResult {
        content = content.clone();
        warnings = List.copyOf(warnings);
    }

    @Override
    public byte[] content() {
        return content.clone();
    }
}
