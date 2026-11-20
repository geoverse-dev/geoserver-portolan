package io.multivers.geoserver.portolan;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resolves obvious MBStyle-to-asset mismatches while the publication plan is being built. */
final class PortolanStylePlanAnalyzer {
    private final PortolanStyleImporter.StyleContentFetcher fetcher;

    PortolanStylePlanAnalyzer() {
        this(new PortolanStyleFetcher());
    }

    PortolanStylePlanAnalyzer(PortolanStyleImporter.StyleContentFetcher fetcher) {
        this.fetcher = fetcher;
    }

    PortolanPublicationPlan analyze(PortolanPublicationPlan plan) {
        if (!plan.importDefaultStyles()) return plan;
        Map<java.net.URI, String> content = new HashMap<>();
        List<PortolanPublicationEntry> entries =
                plan.entries().stream().map(entry -> analyze(entry, content)).toList();
        return new PortolanPublicationPlan(
                plan.catalogId(), plan.catalogHref(), plan.workspace(), entries, plan.importDefaultStyles());
    }

    private PortolanPublicationEntry analyze(PortolanPublicationEntry entry, Map<java.net.URI, String> content) {
        PortolanDefaultStyle style = entry.defaultStyle();
        if (style.action() != PortolanStylePlanAction.IMPORT || style.href() == null) return entry;
        try {
            String document = content.computeIfAbsent(style.href(), fetcher::fetch);
            String reason = PortolanStyleImporter.validatePlannedStyleMapping(document, style.href(), entry);
            if (reason == null) return entry;
            PortolanDefaultStyle skipped = new PortolanDefaultStyle(
                    PortolanStylePlanAction.SKIPPED_UNSUPPORTED,
                    style.assetKey(),
                    style.href(),
                    style.mediaType(),
                    style.roles(),
                    style.styleName(),
                    reason);
            return new PortolanPublicationEntry(
                    entry.collectionId(),
                    entry.storeName(),
                    entry.layerName(),
                    entry.format(),
                    entry.href(),
                    entry.bbox(),
                    entry.action(),
                    entry.reason(),
                    skipped);
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException ignored) {
            // Retrieval and full parser errors remain visible during provisioning; planning stays non-destructive.
            return entry;
        }
    }
}
