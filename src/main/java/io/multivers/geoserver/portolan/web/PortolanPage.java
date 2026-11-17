package io.multivers.geoserver.portolan.web;

import io.multivers.geoserver.portolan.PortolanProvisionResult;
import io.multivers.geoserver.portolan.PortolanAssetView;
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
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.wicket.AttributeModifier;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.image.ExternalImage;
import org.apache.wicket.markup.head.CssHeaderItem;
import org.apache.wicket.markup.head.IHeaderResponse;
import org.apache.wicket.markup.head.JavaScriptHeaderItem;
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
import org.apache.wicket.request.resource.PackageResourceReference;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.geoserver.catalog.Catalog;
import org.geoserver.catalog.NamespaceInfo;
import org.geoserver.catalog.WorkspaceInfo;
import org.geoserver.web.ComponentAuthorizer;
import org.geoserver.web.GeoServerSecuredPage;
import org.portolan.PortolanRegistry;
import org.portolan.RegistryCatalogEntry;

/** Portolan registry page for the GeoServer Web UI. */
public class PortolanPage extends GeoServerSecuredPage {
    private final Model<String> registryUrl = Model.of(PortolanRegistry.DEFAULT_REGISTRY_URL);
    private final Model<String> catalogId = Model.of("");
    private final Model<String> workspace = Model.of("");
    private final Model<String> newWorkspace = Model.of("");
    private final Model<String> workspaceMessage = Model.of("");
    private final Model<String> output = Model.of("Load registry catalogs to begin.");
    private final Model<Boolean> importDefaultStyles = Model.of(false);
    private final Model<String> browserTitle = Model.of("Select a catalog source");
    private final Model<String> browserDescription = Model.of("Browse remote Portolan/STAC metadata without importing data.");
    private final Model<String> browserMetadata = Model.of("");
    private final Model<String> browserError = Model.of("");
    private final Model<String> selectedDocument = Model.of("");
    private final Model<String> selectedTitle = Model.of("No catalog selected");
    private final Model<String> selectedKind = Model.of("—");
    private final Model<String> selectedDescription =
            Model.of("Choose a catalog or collection in the federated browser to inspect and publish it.");
    private final Model<String> metadataType = Model.of("—");
    private final Model<String> metadataLicense = Model.of("Not declared");
    private final Model<String> metadataKeywords = Model.of("Not declared");
    private final Model<String> metadataSpatial = Model.of("Not declared");
    private final Model<String> metadataTemporal = Model.of("Not declared");
    // Keep the model typed as Serializable so ExternalImage selects its IModel constructor.
    // Model<String> otherwise resolves to the Serializable-value overload and renders Model.toString().
    private final Model<Serializable> thumbnailDataUri = Model.of((Serializable) "");
    private final ListView<PortolanNavigationLink> browserChildren;
    private final ListView<String> providerCards;
    private final ListView<PortolanCatalogSource> sourceCards;
    private final WebMarkupContainer catalogContents;
    private final WebMarkupContainer thumbnailPanel;
    private final WebMarkupContainer selectedAssetsPanel;
    private final WebMarkupContainer importAction;
    private final ListView<PortolanAssetView> selectedAssets;
    private final List<Breadcrumb> breadcrumbTrail = new ArrayList<>();
    private final ListView<Breadcrumb> browserBreadcrumbs;
    private final ListView<Breadcrumb> importBreadcrumbs;
    private final Map<String, Model<Boolean>> assetSelections = new LinkedHashMap<>();
    private final Model<String> newSourceId = Model.of("");
    private final Model<String> newSourceName = Model.of("");
    private final Model<String> newSourceUrl = Model.of("");
    private final Model<PortolanSourceType> newSourceType = Model.of(PortolanSourceType.CATALOG);
    private final Button planCurrentButton;
    private final Button provisionCurrentButton;
    private transient PortolanStoreReadiness storeReadiness;
    private transient PortolanStyleReadiness styleReadiness;
    private final Button provisionButton;
    private final DropDownChoice<String> workspaceChoice;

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
        List<String> initialWorkspaces = workspaceNames();
        if (!initialWorkspaces.isEmpty()) {
            workspace.setObject(initialWorkspaces.get(0));
        }
        workspaceChoice = new DropDownChoice<>("workspace", workspace, initialWorkspaces);
        workspaceChoice.setNullValid(false);
        form.add(workspaceChoice);
        form.add(new TextField<>("newWorkspace", newWorkspace));
        form.add(new Label("workspaceMessage", workspaceMessage));
        form.add(new Button("addWorkspace") {
            @Override
            public void onSubmit() {
                try {
                    String name = validateWorkspaceName(newWorkspace.getObject());
                    createWorkspace(name);
                    workspaceChoice.setChoices(workspaceNames());
                    workspace.setObject(name);
                    newWorkspace.setObject("");
                    workspaceMessage.setObject("Workspace " + name + " created and selected.");
                } catch (RuntimeException exception) {
                    workspaceMessage.setObject(exception.getMessage());
                }
            }
        });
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
        form.add(new Label("selectedCatalogTitle", selectedTitle));
        form.add(new Label("selectedCatalogKind", selectedKind));
        form.add(new Label("selectedCatalogDescription", selectedDescription));
        form.add(new Label("selectedCatalogUrl", selectedDocument));
        importAction = new WebMarkupContainer("importAction");
        importAction.setVisible(false);
        form.add(importAction);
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
                item.add(AttributeModifier.replace("data-search-value", child.title()));
                item.add(new Link<Void>("openChild") {
                    @Override
                    public void onClick() {
                        navigate(discovery().open(child.href()));
                    }
                }.add(new Label("childTitle", child.title())));
                item.add(new Label("childRelation", child.relation()));
            }
        };
        catalogContents = new WebMarkupContainer("catalogContents");
        catalogContents.setVisible(false);
        catalogContents.add(browserChildren);
        form.add(catalogContents);
        browserBreadcrumbs = breadcrumbs("browserBreadcrumbs");
        importBreadcrumbs = breadcrumbs("importBreadcrumbs");
        form.add(browserBreadcrumbs);
        form.add(importBreadcrumbs);
        providerCards = new ListView<>("providers", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<String> item) {
                item.add(new Label("providerName", item.getModelObject()));
            }
        };
        form.add(providerCards);
        form.add(new Label("metadataType", metadataType));
        form.add(new Label("metadataLicense", metadataLicense));
        form.add(new Label("metadataKeywords", metadataKeywords));
        form.add(new Label("metadataSpatial", metadataSpatial));
        form.add(new Label("metadataTemporal", metadataTemporal));
        thumbnailPanel = new WebMarkupContainer("thumbnailPanel");
        thumbnailPanel.setVisible(false);
        thumbnailPanel.add(new ExternalImage("thumbnail", thumbnailDataUri)
                .add(AttributeModifier.replace("alt", browserTitle)));
        form.add(thumbnailPanel);
        selectedAssets = new ListView<>("selectedAssets", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<PortolanAssetView> item) {
                PortolanAssetView asset = item.getModelObject();
                boolean supported = importableAsset(asset);
                item.add(AttributeModifier.replace(
                        "data-search-value", firstPresent(asset.title(), asset.key(), "Unnamed asset")));
                CheckBox selection = new CheckBox(
                        "assetSelected", assetSelections.computeIfAbsent(asset.href().toString(), ignored -> Model.of(supported)));
                selection.setEnabled(supported);
                item.add(selection);
                item.add(new Label("assetImportability", supported ? "Importable" : "Metadata only"));
                item.add(new Label("assetTitle", firstPresent(asset.title(), asset.key(), "Unnamed asset")));
                item.add(new Label("assetKey", firstPresent(asset.key(), "—")));
                item.add(new Label("assetMediaType", firstPresent(asset.mediaType(), "Unknown media type")));
                item.add(new Label("assetRoles", asset.roles().isEmpty() ? "No roles declared" : String.join(", ", asset.roles())));
                item.add(new Label("assetDescription", firstPresent(asset.description(), "No description provided.")));
                item.add(new Label("assetHref", asset.href().toString()));
            }
        };
        selectedAssetsPanel = new WebMarkupContainer("selectedAssetsPanel");
        selectedAssetsPanel.setVisible(false);
        selectedAssetsPanel.add(selectedAssets);
        form.add(selectedAssetsPanel);
        provisionCurrentButton = new Button("provisionCurrent") {
            @Override
            public void onSubmit() {
                PortolanPublicationPlan plan = selectedPlan();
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
                PortolanPublicationPlan plan = selectedPlan();
                output.setObject(renderPlan(plan));
                provisionCurrentButton.setEnabled(!plan.entries().isEmpty() && plan.provisionable());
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

    @Override
    public void renderHead(IHeaderResponse response) {
        super.renderHead(response);
        response.render(CssHeaderItem.forReference(new PackageResourceReference(PortolanPage.class, "PortolanPage.css")));
        response.render(JavaScriptHeaderItem.forReference(
                new PackageResourceReference(PortolanPage.class, "PortolanPage.js")));
    }

    protected PortolanRegistryFacade facade() {
        return new PortolanRegistryFacade(getCatalog(), storeReadiness());
    }

    protected PortolanDiscoveryService discovery() {
        return new PortolanDiscoveryService(repository());
    }

    protected Catalog catalog() {
        return getCatalog();
    }

    protected List<String> workspaceNames() {
        Catalog catalog = catalog();
        return catalog == null
                ? List.of()
                : catalog.getWorkspaces().stream().map(WorkspaceInfo::getName).sorted().toList();
    }

    private void createWorkspace(String name) {
        Catalog catalog = catalog();
        if (catalog == null) {
            throw new IllegalStateException("GeoServer catalog is unavailable");
        }
        if (catalog.getWorkspaceByName(name) != null) {
            return;
        }
        WorkspaceInfo workspace = catalog.getFactory().createWorkspace();
        workspace.setName(name);
        catalog.add(workspace);
        if (catalog.getNamespaceByPrefix(name) == null) {
            NamespaceInfo namespace = catalog.getFactory().createNamespace();
            namespace.setPrefix(name);
            namespace.setURI("https://www.portolan-sdi.org/ns/" + name);
            catalog.add(namespace);
        }
    }

    static String validateWorkspaceName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || !name.matches("[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("Use letters, numbers, dots, dashes or underscores.");
        }
        return name;
    }

    protected PortolanSourceRepository repository() {
        GeoServerResourceLoader loader = GeoServerExtensions.bean(GeoServerResourceLoader.class);
        return new PortolanSourceRepository(loader.getResourceStore());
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

    void show(PortolanBrowserDocument document) {
        breadcrumbTrail.clear();
        breadcrumbTrail.add(new Breadcrumb(document.href(), document.title()));
        refreshBreadcrumbs();
        display(document);
    }

    private void navigate(PortolanBrowserDocument document) {
        breadcrumbTrail.add(new Breadcrumb(document.href(), document.title()));
        refreshBreadcrumbs();
        display(document);
    }

    private void display(PortolanBrowserDocument document) {
        browserTitle.setObject(document.title());
        browserDescription.setObject(document.description() == null ? "" : document.description());
        browserMetadata.setObject(renderMetadata(document));
        browserChildren.setList(document.children());
        catalogContents.setVisible(!document.children().isEmpty());
        var metadata = document.metadata();
        metadataType.setObject(document.kind().name());
        metadataLicense.setObject(orFallback(metadata.license()));
        metadataKeywords.setObject(metadata.keywords().isEmpty() ? "Not declared" : String.join(", ", metadata.keywords()));
        metadataSpatial.setObject(metadata.bbox().isEmpty() ? "Not declared" : metadata.bbox().toString());
        metadataTemporal.setObject(temporalLabel(metadata.temporalStart(), metadata.temporalEnd()));
        providerCards.setList(metadata.providers());
        String thumbnail = PortolanThumbnailFetcher.fetch(metadata.thumbnail());
        thumbnailDataUri.setObject(thumbnail == null ? "" : thumbnail);
        thumbnailPanel.setVisible(thumbnail != null);
        selectedDocument.setObject(document.href().toString());
        selectedTitle.setObject(firstPresent(document.title(), "Untitled document"));
        selectedKind.setObject(document.kind().name());
        selectedDescription.setObject(firstPresent(document.description(), "No description provided."));
        selectedAssets.setList(metadata.assets());
        assetSelections.clear();
        metadata.assets().forEach(asset ->
                assetSelections.put(asset.href().toString(), Model.of(importableAsset(asset))));
        selectedAssetsPanel.setVisible(!metadata.assets().isEmpty());
        importAction.setVisible(metadata.assets().stream().anyMatch(PortolanPage::importableAsset));
        planCurrentButton.setEnabled(metadata.assets().stream().anyMatch(PortolanPage::importableAsset));
        provisionCurrentButton.setEnabled(false);
        browserError.setObject("");
    }

    private ListView<Breadcrumb> breadcrumbs(String id) {
        return new ListView<>(id, List.of()) {
            @Override
            protected void populateItem(ListItem<Breadcrumb> item) {
                Breadcrumb breadcrumb = item.getModelObject();
                item.add(new Link<Void>("openBreadcrumb") {
                    @Override
                    public void onClick() {
                        int target = item.getIndex();
                        while (breadcrumbTrail.size() > target + 1) {
                            breadcrumbTrail.remove(breadcrumbTrail.size() - 1);
                        }
                        refreshBreadcrumbs();
                        display(discovery().open(breadcrumb.href()));
                    }
                }.add(new Label("breadcrumbTitle", breadcrumb.title())));
            }
        };
    }

    private void refreshBreadcrumbs() {
        List<Breadcrumb> snapshot = List.copyOf(breadcrumbTrail);
        browserBreadcrumbs.setList(snapshot);
        importBreadcrumbs.setList(snapshot);
    }

    private record Breadcrumb(URI href, String title) implements Serializable {}

    private static String orFallback(String value) {
        return value == null || value.isBlank() ? "Not declared" : value;
    }

    private static String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return "";
    }

    private PortolanPublicationPlan selectedPlan() {
        PortolanPublicationPlan complete = facade().planDocument(
                java.net.URI.create(selectedDocument.getObject()), workspace.getObject(), styleImportRequested());
        Set<String> selected = assetSelections.entrySet().stream()
                .filter(entry -> Boolean.TRUE.equals(entry.getValue().getObject()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        List<PortolanPublicationEntry> entries = complete.entries().stream()
                .filter(entry -> entry.href() != null && selected.contains(entry.href().toString()))
                .toList();
        return new PortolanPublicationPlan(
                complete.catalogId(),
                complete.catalogHref(),
                complete.workspace(),
                entries,
                complete.importDefaultStyles());
    }

    static boolean importableAsset(PortolanAssetView asset) {
        String href = asset.href().getPath().toLowerCase(Locale.ROOT);
        String mediaType = asset.mediaType() == null ? "" : asset.mediaType().toLowerCase(Locale.ROOT);
        return href.endsWith(".parquet")
                || href.endsWith(".geoparquet")
                || href.endsWith(".tif")
                || href.endsWith(".tiff")
                || href.endsWith(".pmtiles")
                || mediaType.contains("parquet")
                || mediaType.contains("geotiff")
                || mediaType.contains("pmtiles");
    }

    private static String temporalLabel(String start, String end) {
        if (start == null && end == null) return "Not declared";
        return orFallback(start) + " — " + orFallback(end);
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
