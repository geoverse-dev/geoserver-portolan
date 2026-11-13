package io.multivers.geoserver.portolan.web;

import io.multivers.geoserver.portolan.PortolanProvisionResult;
import io.multivers.geoserver.portolan.PortolanBrowserDocument;
import io.multivers.geoserver.portolan.PortolanCatalogSource;
import io.multivers.geoserver.portolan.PortolanDiscoveryService;
import io.multivers.geoserver.portolan.PortolanNavigationLink;
import io.multivers.geoserver.portolan.PortolanPublicationEntry;
import io.multivers.geoserver.portolan.PortolanPublicationPlan;
import io.multivers.geoserver.portolan.PortolanRegistryFacade;
import io.multivers.geoserver.portolan.PortolanStoreReadiness;
import io.multivers.geoserver.portolan.PortolanStoreStatus;
import io.multivers.geoserver.portolan.PortolanStyleReadiness;
import io.multivers.geoserver.portolan.PortolanSourceRepository;
import io.multivers.geoserver.portolan.PortolanSourceType;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.form.Button;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.TextArea;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.model.Model;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.geoserver.web.ComponentAuthorizer;
import org.geoserver.web.GeoServerSecuredPage;
import org.portolan.PortolanRegistry;
import org.portolan.RegistryCatalogEntry;

/** Portolan registry page for the GeoServer Web UI. */
public class PortolanPage extends GeoServerSecuredPage {
    private final Model<String> registryUrl = Model.of(PortolanRegistry.DEFAULT_REGISTRY_URL);
    private final Model<String> catalogId = Model.of("");
    private final Model<String> workspace = Model.of("");
    private final Model<String> output = Model.of("Load registry catalogs to begin.");
    private final Model<Boolean> importDefaultStyles = Model.of(false);
    private final Model<String> browserTitle = Model.of("Select a catalog source");
    private final Model<String> browserDescription = Model.of("Browse remote Portolan/STAC metadata without importing data.");
    private final Model<String> browserMetadata = Model.of("");
    private final Model<String> browserError = Model.of("");
    private final Model<String> selectedDocument = Model.of("");
    private final ListView<PortolanNavigationLink> browserChildren;
    private final ListView<PortolanCatalogSource> sourceCards;
    private final Model<String> newSourceId = Model.of("");
    private final Model<String> newSourceName = Model.of("");
    private final Model<String> newSourceUrl = Model.of("");
    private final Model<PortolanSourceType> newSourceType = Model.of(PortolanSourceType.CATALOG);
    private final Button planCurrentButton;
    private final Button provisionCurrentButton;
    private transient PortolanStoreReadiness storeReadiness;
    private transient PortolanStyleReadiness styleReadiness;
    private final Button provisionButton;

    public PortolanPage() {
        this(resolveReadiness(), resolveStyleReadiness());
    }

    public PortolanPage(PortolanStoreReadiness storeReadiness) {
        this(storeReadiness, resolveStyleReadiness());
    }

    public PortolanPage(PortolanStoreReadiness storeReadiness, PortolanStyleReadiness styleReadiness) {
        this.storeReadiness = storeReadiness;
        this.styleReadiness = styleReadiness;
        Form<Void> form = new Form<>("form");
        add(form);

        form.add(new TextField<>("registryUrl", registryUrl));
        form.add(new TextField<>("catalogId", catalogId));
        form.add(new TextField<>("workspace", workspace));
        CheckBox styleImport = new CheckBox("importDefaultStyles", importDefaultStyles);
        styleImport.setEnabled(styleReadiness().available());
        form.add(styleImport);
        form.add(new TextArea<>("output", output));
        form.add(new Label("readiness", Model.of(renderReadiness(storeReadiness))));
        form.add(new Label("styleReadiness", Model.of(styleReadiness().message())));
        form.add(new Label("hint", "Paste a catalog id from the registry list, then plan or provision."));

        form.add(new Label("browserTitle", browserTitle));
        form.add(new Label("browserDescription", browserDescription));
        form.add(new Label("browserMetadata", browserMetadata));
        form.add(new Label("browserError", browserError));
        form.add(new Label("selectedDocument", selectedDocument));
        sourceCards = new ListView<>("sources", sources()) {
            @Override
            protected void populateItem(ListItem<PortolanCatalogSource> item) {
                PortolanCatalogSource source = item.getModelObject();
                item.add(new Link<Void>("openSource") {
                    @Override
                    public void onClick() {
                        show(discovery().openSource(source.id()));
                    }
                }.add(new Label("sourceName", source.name())));
                item.add(new Label("sourceType", source.type().name()));
                item.add(new Label("sourceUrl", source.url().toString()));
            }
        };
        form.add(sourceCards);
        form.add(new TextField<>("newSourceId", newSourceId));
        form.add(new TextField<>("newSourceName", newSourceName));
        form.add(new TextField<>("newSourceUrl", newSourceUrl));
        form.add(new DropDownChoice<>("newSourceType", newSourceType, List.of(PortolanSourceType.values())));
        form.add(new Button("addSource") {
            @Override
            public void onSubmit() {
                try {
                    repository().add(new PortolanCatalogSource(
                            newSourceId.getObject(),
                            newSourceName.getObject(),
                            URI.create(newSourceUrl.getObject()),
                            newSourceType.getObject(),
                            true,
                            false,
                            null,
                            null,
                            null));
                    sourceCards.setList(sources());
                    browserError.setObject("");
                } catch (RuntimeException e) {
                    browserError.setObject(e.getMessage());
                }
            }
        });
        browserChildren = new ListView<>("browserChildren", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<PortolanNavigationLink> item) {
                PortolanNavigationLink child = item.getModelObject();
                item.add(new Link<Void>("openChild") {
                    @Override
                    public void onClick() {
                        show(discovery().open(child.href()));
                    }
                }.add(new Label("childTitle", child.title())));
                item.add(new Label("childRelation", child.relation()));
            }
        };
        form.add(browserChildren);
        provisionCurrentButton = new Button("provisionCurrent") {
            @Override
            public void onSubmit() {
                PortolanPublicationPlan plan = facade().planDocument(
                        java.net.URI.create(selectedDocument.getObject()), workspace.getObject(), styleImportRequested());
                if (!plan.provisionable()) {
                    setEnabled(false);
                    output.setObject(renderPlan(plan));
                    return;
                }
                output.setObject(renderResult(facade().provision(plan)));
            }
        };
        provisionCurrentButton.setEnabled(false);
        form.add(provisionCurrentButton);
        planCurrentButton = new Button("planCurrent") {
            @Override
            public void onSubmit() {
                PortolanPublicationPlan plan = facade().planDocument(
                        java.net.URI.create(selectedDocument.getObject()), workspace.getObject(), styleImportRequested());
                output.setObject(renderPlan(plan));
                provisionCurrentButton.setEnabled(plan.provisionable());
            }
        };
        planCurrentButton.setEnabled(false);
        form.add(planCurrentButton);
        provisionButton = new Button("provision") {
            @Override
            public void onSubmit() {
                PortolanPublicationPlan plan = facade().planRegistryCatalog(
                                registryUrl.getObject(),
                                catalogId.getObject(),
                                workspace.getObject(),
                                styleImportRequested());
                if (!plan.provisionable()) {
                    setEnabled(false);
                    output.setObject(renderPlan(plan));
                    return;
                }
                PortolanProvisionResult result = facade().provision(plan);
                output.setObject(renderResult(result));
            }
        };
        provisionButton.setEnabled(false);
        form.add(provisionButton);
        form.add(new Button("load") {
            @Override
            public void onSubmit() {
                List<RegistryCatalogEntry> entries = facade().listCatalogs(registryUrl.getObject());
                output.setObject(renderRegistry(entries));
                provisionButton.setEnabled(false);
            }
        });
        form.add(new Button("plan") {
            @Override
            public void onSubmit() {
                PortolanPublicationPlan plan = facade().planRegistryCatalog(
                                registryUrl.getObject(),
                                catalogId.getObject(),
                                workspace.getObject(),
                                styleImportRequested());
                output.setObject(renderPlan(plan));
                provisionButton.setEnabled(plan.provisionable());
            }
        });
    }

    protected PortolanRegistryFacade facade() {
        return new PortolanRegistryFacade(getCatalog(), storeReadiness());
    }

    protected PortolanDiscoveryService discovery() {
        return new PortolanDiscoveryService(repository());
    }

    protected PortolanSourceRepository repository() {
        GeoServerResourceLoader loader = GeoServerExtensions.bean(GeoServerResourceLoader.class);
        return new PortolanSourceRepository(loader.getBaseDirectory().toPath());
    }

    @Override
    protected ComponentAuthorizer getPageAuthorizer() {
        return ComponentAuthorizer.AUTHENTICATED;
    }

    static String renderRegistry(List<RegistryCatalogEntry> entries) {
        if (entries.isEmpty()) {
            return "No registry catalogs found.";
        }
        return entries.stream()
                .map(entry -> entry.id() + " | " + entry.status() + " | " + entry.title() + "\n" + entry.url())
                .collect(Collectors.joining("\n\n"));
    }

    static String renderPlan(PortolanPublicationPlan plan) {
        StringBuilder builder = new StringBuilder();
        builder.append("Plan preview\n");
        builder.append("GeoServer will create or reuse the following resources.\n\n");
        builder.append("Catalog: ").append(plan.catalogId()).append('\n');
        builder.append("Workspace: ").append(plan.workspace()).append('\n');
        builder.append("Creatable: ").append(plan.creatableCount()).append("\n\n");
        builder.append("Default style import: ")
                .append(plan.importDefaultStyles() ? "REQUESTED" : "OFF")
                .append("\n\n");
        builder.append("Provisioning: ")
                .append(plan.provisionable() ? "READY" : "BLOCKED")
                .append("\n\n");
        for (PortolanPublicationEntry entry : plan.entries()) {
            builder.append("Collection: ")
                    .append(entry.collectionId())
                    .append('\n')
                    .append("  Store: ")
                    .append(entry.storeName())
                    .append('\n')
                    .append("  Layer: ")
                    .append(entry.layerName())
                    .append('\n')
                    .append("  Format: ")
                    .append(entry.format())
                    .append('\n')
                    .append("  Action: ")
                    .append(entry.action())
                    .append('\n');
            if (entry.reason() != null) {
                builder.append("  Reason: ").append(entry.reason()).append('\n');
            }
            builder.append("  Asset: ").append(entry.href()).append('\n');
            builder.append("  Default style: ")
                    .append(entry.defaultStyle().action())
                    .append('\n');
            if (entry.defaultStyle().href() != null) {
                builder.append("  Style asset: ")
                        .append(entry.defaultStyle().href())
                        .append('\n');
            }
            if (entry.defaultStyle().reason() != null) {
                builder.append("  Style reason: ")
                        .append(entry.defaultStyle().reason())
                        .append('\n');
            }
            builder.append('\n');
        }
        return builder.toString();
    }

    static String renderReadiness(PortolanStoreReadiness readiness) {
        StringBuilder builder = new StringBuilder();
        builder.append("Portolan store readiness: ")
                .append(readiness.isComplete() ? "COMPLETE" : "INCOMPLETE")
                .append('\n');
        for (PortolanStoreStatus status : readiness.statuses()) {
            builder.append(status.name())
                    .append(": ")
                    .append(status.available() ? "AVAILABLE" : "MISSING")
                    .append('\n');
            if (!status.available()) {
                builder.append("  ").append(status.unavailableReason()).append('\n');
            }
        }
        return builder.toString();
    }

    static String renderResult(PortolanProvisionResult result) {
        StringBuilder builder = new StringBuilder("Workspace: ")
                .append(result.workspace())
                .append("\nCreated: ")
                .append(result.created())
                .append("\nSkipped: ")
                .append(result.skipped())
                .append("\n\n")
                .append(String.join("\n", result.messages()));
        if (!result.styleResults().isEmpty()) {
            builder.append("\n\nDefault style results:\n");
            for (var style : result.styleResults()) {
                builder.append(style.collectionId())
                        .append(" / ")
                        .append(style.layerName())
                        .append(": ")
                        .append(style.status());
                if (style.styleName() != null) {
                    builder.append(" (").append(style.styleName()).append(')');
                }
                if (style.reason() != null) {
                    builder.append(" - ").append(style.reason());
                }
                builder.append('\n');
            }
        }
        return builder.toString();
    }

    private static PortolanStoreReadiness resolveReadiness() {
        PortolanStoreReadiness readiness = GeoServerExtensions.bean(PortolanStoreReadiness.class);
        return readiness == null ? new PortolanStoreReadiness() : readiness;
    }

    private static PortolanStyleReadiness resolveStyleReadiness() {
        PortolanStyleReadiness readiness = GeoServerExtensions.bean(PortolanStyleReadiness.class);
        return readiness == null ? new PortolanStyleReadiness() : readiness;
    }

    private PortolanStoreReadiness storeReadiness() {
        if (storeReadiness == null) {
            storeReadiness = resolveReadiness();
        }
        return storeReadiness;
    }

    private PortolanStyleReadiness styleReadiness() {
        if (styleReadiness == null) {
            styleReadiness = resolveStyleReadiness();
        }
        return styleReadiness;
    }

    private boolean styleImportRequested() {
        return styleReadiness().available() && Boolean.TRUE.equals(importDefaultStyles.getObject());
    }

    private List<PortolanCatalogSource> sources() {
        try {
            return discovery().sources();
        } catch (RuntimeException e) {
            browserError.setObject(e.getMessage());
            return List.of();
        }
    }

    private void show(PortolanBrowserDocument document) {
        browserTitle.setObject(document.title());
        browserDescription.setObject(document.description() == null ? "" : document.description());
        browserMetadata.setObject(renderMetadata(document));
        browserChildren.setList(document.children());
        selectedDocument.setObject(document.href().toString());
        planCurrentButton.setEnabled(
                document.kind() == io.multivers.geoserver.portolan.PortolanDocumentKind.CATALOG
                        || document.kind() == io.multivers.geoserver.portolan.PortolanDocumentKind.COLLECTION);
        provisionCurrentButton.setEnabled(false);
        browserError.setObject("");
    }

    static String renderMetadata(PortolanBrowserDocument document) {
        var metadata = document.metadata();
        StringBuilder text = new StringBuilder();
        text.append("Type: ").append(document.kind()).append('\n');
        if (metadata.license() != null) text.append("License: ").append(metadata.license()).append('\n');
        if (!metadata.providers().isEmpty()) text.append("Providers: ").append(String.join(", ", metadata.providers())).append('\n');
        if (!metadata.keywords().isEmpty()) text.append("Keywords: ").append(String.join(", ", metadata.keywords())).append('\n');
        if (!metadata.bbox().isEmpty()) text.append("BBOX: ").append(metadata.bbox()).append('\n');
        if (metadata.temporalStart() != null || metadata.temporalEnd() != null) {
            text.append("Temporal: ").append(metadata.temporalStart()).append(" — ").append(metadata.temporalEnd()).append('\n');
        }
        if (metadata.thumbnail() != null) text.append("Thumbnail: ").append(metadata.thumbnail()).append('\n');
        text.append("Assets: ").append(metadata.assets().size());
        return text.toString();
    }
}
