package dev.geoverse.geoserver.portolan.web;

import dev.geoverse.geoserver.portolan.PortolanAssetView;
import dev.geoverse.geoserver.portolan.PortolanBrowserDocument;
import dev.geoverse.geoserver.portolan.PortolanCatalogExporter;
import dev.geoverse.geoserver.portolan.PortolanCatalogSource;
import dev.geoverse.geoserver.portolan.PortolanDiscoveryService;
import dev.geoverse.geoserver.portolan.PortolanDocumentKind;
import dev.geoverse.geoserver.portolan.PortolanExportMode;
import dev.geoverse.geoserver.portolan.PortolanExportRequest;
import dev.geoverse.geoserver.portolan.PortolanExportResult;
import dev.geoverse.geoserver.portolan.PortolanNavigationLink;
import dev.geoverse.geoserver.portolan.PortolanProvisionResult;
import dev.geoverse.geoserver.portolan.PortolanPublicationEntry;
import dev.geoverse.geoserver.portolan.PortolanPublicationPlan;
import dev.geoverse.geoserver.portolan.PortolanRegistryFacade;
import dev.geoverse.geoserver.portolan.PortolanSourceRepository;
import dev.geoverse.geoserver.portolan.PortolanSourceType;
import dev.geoverse.geoserver.portolan.PortolanStoreReadiness;
import dev.geoverse.geoserver.portolan.PortolanStoreStatus;
import dev.geoverse.geoserver.portolan.PortolanStyleReadiness;
import dev.geoverse.portolan.PortolanRegistry;
import dev.geoverse.portolan.RegistryCatalogEntry;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Serializable;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.wicket.AttributeModifier;
import org.apache.wicket.markup.head.CssHeaderItem;
import org.apache.wicket.markup.head.IHeaderResponse;
import org.apache.wicket.markup.head.JavaScriptHeaderItem;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Button;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.TextArea;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.image.ExternalImage;
import org.apache.wicket.markup.html.link.ExternalLink;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.Model;
import org.apache.wicket.request.handler.resource.ResourceStreamRequestHandler;
import org.apache.wicket.request.resource.ContentDisposition;
import org.apache.wicket.request.resource.PackageResourceReference;
import org.apache.wicket.util.resource.AbstractResourceStreamWriter;
import org.geoserver.catalog.Catalog;
import org.geoserver.catalog.NamespaceInfo;
import org.geoserver.catalog.WorkspaceInfo;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.geoserver.web.ComponentAuthorizer;
import org.geoserver.web.GeoServerSecuredPage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Portolan registry page for the GeoServer Web UI. */
public class PortolanPage extends GeoServerSecuredPage {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Model<String> registryUrl = Model.of(PortolanRegistry.DEFAULT_REGISTRY_URL);
    private final Model<String> catalogId = Model.of("");
    private final Model<String> workspace = Model.of("");
    private final Model<String> newWorkspace = Model.of("");
    private final Model<String> workspaceMessage = Model.of("");
    private final Model<String> output = Model.of("Load registry catalogs to begin.");
    private final Model<Boolean> importDefaultStyles = Model.of(false);
    private final Model<PortolanExportMode> exportMode = Model.of(PortolanExportMode.PORTOLAN_0_3_0);
    private final Model<String> exportBaseUrl = Model.of("https://localhost/geoserver/");
    private final Model<Boolean> exportWms = Model.of(true);
    private final Model<Boolean> exportWfs = Model.of(true);
    private final Model<Boolean> exportSources = Model.of(true);
    private final Model<String> exportProducer = Model.of("");
    private final Model<String> exportLicense = Model.of("");
    private final Model<String> exportMessage = Model.of("");
    private final Map<String, Model<Boolean>> exportWorkspaceSelections = new LinkedHashMap<>();
    private final Model<String> browserTitle = Model.of("Select a catalog source");
    private final Model<String> browserDescription =
            Model.of("Browse remote Portolan/STAC metadata without importing data.");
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
    private final Model<String> metadataAttribution = Model.of("Not declared");
    private final Model<String> metadataVersion = Model.of("Not declared");
    private final Model<String> metadataUpdated = Model.of("Not declared");
    private final Model<String> metadataChecked = Model.of("Not declared");
    private final Model<String> assetCount = Model.of("0");
    private final Model<String> importableAssetCount = Model.of("0");
    private final Model<String> fileCount = Model.of("Not declared");
    private final Model<String> rowCount = Model.of("Not declared");
    private final Model<String> assetFormats = Model.of("Not declared");
    private final Model<String> primaryGeometry = Model.of("Not declared");
    private final Model<String> partitionScheme = Model.of("Not declared");
    private final Model<String> partitionStrategy = Model.of("Not declared");
    private final Model<String> partitionKeys = Model.of("Not declared");
    private final Model<String> partitionGlob = Model.of("Not declared");
    private final Model<String> resourceCount = Model.of("0");
    // Keep the model typed as Serializable so ExternalImage selects its IModel constructor.
    // Model<String> otherwise resolves to the Serializable-value overload and renders Model.toString().
    private final Model<Serializable> thumbnailDataUri = Model.of((Serializable) "");
    private final ListView<PortolanNavigationLink> browserChildren;
    private final ListView<ProviderView> providerCards;
    private final ListView<ColumnView> columnRows;
    private final ListView<ResourceLinkView> resourceLinks;
    private final ListView<PortolanCatalogSource> sourceCards;
    private final WebMarkupContainer catalogContents;
    private final WebMarkupContainer collectionMetadata;
    private final WebMarkupContainer resourceSection;
    private final WebMarkupContainer thumbnailPanel;
    private final WebMarkupContainer selectedAssetsPanel;
    private final Link<Void> importAction;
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

        List<String> exportWorkspaces = workspaceNames();
        exportWorkspaces.forEach(name -> exportWorkspaceSelections.put(name, Model.of(true)));
        form.add(new DropDownChoice<>("exportMode", exportMode, List.of(PortolanExportMode.values())));
        form.add(new TextField<>("exportBaseUrl", exportBaseUrl));
        form.add(new CheckBox("exportWms", exportWms));
        form.add(new CheckBox("exportWfs", exportWfs));
        form.add(new CheckBox("exportSources", exportSources));
        form.add(new TextField<>("exportProducer", exportProducer));
        form.add(new TextField<>("exportLicense", exportLicense));
        Label exportMessageLabel = new Label("exportMessage", exportMessage) {
            @Override
            protected void onConfigure() {
                super.onConfigure();
                setVisible(exportMessage.getObject() != null
                        && !exportMessage.getObject().isBlank());
            }
        };
        exportMessageLabel.setOutputMarkupPlaceholderTag(true);
        form.add(exportMessageLabel);
        form.add(new ListView<>("exportWorkspaces", exportWorkspaces) {
            @Override
            protected void populateItem(ListItem<String> item) {
                String name = item.getModelObject();
                item.add(new CheckBox("exportWorkspace", exportWorkspaceSelections.get(name)));
                item.add(new Label("exportWorkspaceName", name));
            }
        });
        form.add(new Button("exportCatalog") {
            @Override
            public void onSubmit() {
                try {
                    List<String> selected = exportWorkspaceSelections.entrySet().stream()
                            .filter(entry ->
                                    Boolean.TRUE.equals(entry.getValue().getObject()))
                            .map(Map.Entry::getKey)
                            .toList();
                    PortolanExportResult result = exporter()
                            .export(new PortolanExportRequest(
                                    selected,
                                    URI.create(exportBaseUrl.getObject()),
                                    exportMode.getObject(),
                                    Boolean.TRUE.equals(exportWms.getObject()),
                                    Boolean.TRUE.equals(exportWfs.getObject()),
                                    Boolean.TRUE.equals(exportSources.getObject()),
                                    exportProducer.getObject(),
                                    exportLicense.getObject()));
                    exportMessage.setObject(
                            result.warnings().isEmpty()
                                    ? "Catalog export created."
                                    : String.join("\n", result.warnings()));
                    byte[] content = result.content();
                    AbstractResourceStreamWriter stream = new AbstractResourceStreamWriter() {
                        @Override
                        public void write(OutputStream output) throws IOException {
                            output.write(content);
                        }

                        @Override
                        public String getContentType() {
                            return "application/zip";
                        }
                    };
                    getRequestCycle()
                            .scheduleRequestHandlerAfterCurrent(
                                    new ResourceStreamRequestHandler(stream, "geoserver-catalog.zip")
                                            .setContentDisposition(ContentDisposition.ATTACHMENT));
                } catch (RuntimeException exception) {
                    exportMessage.setObject(exception.getMessage());
                }
            }
        });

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
        WebMarkupContainer readinessCard = new WebMarkupContainer("readinessCard");
        readinessCard.add(AttributeModifier.append("class", readinessCssClass(storeReadiness)));
        readinessCard.add(new Label("readinessIcon", Model.of(readinessSymbol(storeReadiness))));
        readinessCard.add(new Label("readiness", Model.of(renderReadiness(storeReadiness))));
        form.add(readinessCard);
        form.add(new Label("styleReadiness", Model.of(styleReadiness().message())));
        form.add(new Label("publicationReadiness", Model.of(publicationReadiness(storeReadiness))));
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
        importAction = new Link<>("importAction") {
            @Override
            public void onClick() {
                prepareImportAssets();
            }
        };
        importAction.setVisible(false);
        form.add(importAction);
        sourceCards = new ListView<>("sources", sources()) {
            @Override
            protected void populateItem(ListItem<PortolanCatalogSource> item) {
                PortolanCatalogSource source = item.getModelObject();
                item.add(
                        new Link<Void>("openSource") {
                            @Override
                            public void onClick() {
                                show(discovery().openSource(source.id()));
                            }
                        }.add(new Label("sourceName", source.name())));
                item.add(new Label("sourceType", "CATALOG"));
                item.add(new Label(
                        "sourceRole",
                        source.type() == PortolanSourceType.REGISTRY ? "Registry index" : "STAC catalog"));
                item.add(new Label("sourceUrl", source.url().toString()));
                Link<Void> deleteSource = new Link<>("deleteSource") {
                    @Override
                    public void onClick() {
                        repository().delete(source.id());
                        sourceCards.setList(sources());
                        browserError.setObject("");
                    }
                };
                deleteSource.setVisible(!source.builtIn());
                item.add(deleteSource);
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
                    repository()
                            .add(new PortolanCatalogSource(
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
                item.add(
                        new Link<Void>("openChild") {
                            @Override
                            public void onClick() {
                                navigate(discovery().open(child.href()));
                            }
                        }.add(new Label("childTitle", child.title())));
                item.add(new Label("childKind", documentKindLabel(child.kind())));
                String childThumbnail = PortolanThumbnailFetcher.fetch(child.thumbnail());
                WebMarkupContainer imagePanel = new WebMarkupContainer("childThumbnailPanel");
                imagePanel.setVisible(childThumbnail != null);
                imagePanel.add(new ExternalImage("childThumbnail", Model.of((Serializable) childThumbnail))
                        .add(AttributeModifier.replace("alt", child.title())));
                item.add(imagePanel);
                WebMarkupContainer fallback = new WebMarkupContainer("childThumbnailFallback");
                fallback.setVisible(childThumbnail == null);
                item.add(fallback);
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
        collectionMetadata = new WebMarkupContainer("collectionMetadata");
        collectionMetadata.setVisible(false);
        providerCards = new ListView<>("providers", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<ProviderView> item) {
                ProviderView provider = item.getModelObject();
                item.add(new Label("providerName", provider.name()));
                item.add(new Label("providerRoles", provider.roles()));
                item.add(new Label("providerDescription", provider.description()));
                item.add(new Label("providerUrl", provider.url()));
            }
        };
        collectionMetadata.add(providerCards);
        collectionMetadata.add(new Label("metadataType", metadataType));
        collectionMetadata.add(new Label("metadataLicense", metadataLicense));
        collectionMetadata.add(new Label("metadataKeywords", metadataKeywords));
        collectionMetadata.add(new Label("metadataSpatial", metadataSpatial));
        collectionMetadata.add(new Label("metadataTemporal", metadataTemporal));
        collectionMetadata.add(new Label("metadataAttribution", metadataAttribution));
        collectionMetadata.add(new Label("metadataVersion", metadataVersion));
        collectionMetadata.add(new Label("metadataUpdated", metadataUpdated));
        collectionMetadata.add(new Label("metadataChecked", metadataChecked));
        collectionMetadata.add(new Label("assetCount", assetCount));
        collectionMetadata.add(new Label("importableAssetCount", importableAssetCount));
        collectionMetadata.add(new Label("fileCount", fileCount));
        collectionMetadata.add(new Label("rowCount", rowCount));
        collectionMetadata.add(new Label("assetFormats", assetFormats));
        collectionMetadata.add(new Label("primaryGeometry", primaryGeometry));
        collectionMetadata.add(new Label("partitionScheme", partitionScheme));
        collectionMetadata.add(new Label("partitionStrategy", partitionStrategy));
        collectionMetadata.add(new Label("partitionKeys", partitionKeys));
        collectionMetadata.add(new Label("partitionGlob", partitionGlob));
        columnRows = new ListView<>("columns", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<ColumnView> item) {
                ColumnView column = item.getModelObject();
                item.add(new Label("columnName", column.name()));
                item.add(new Label("columnType", column.type()));
                item.add(new Label("columnDescription", column.description()));
            }
        };
        collectionMetadata.add(columnRows);
        form.add(collectionMetadata);
        resourceSection = new WebMarkupContainer("resourceSection");
        resourceSection.setVisible(false);
        resourceSection.add(new Label("resourceCount", resourceCount));
        resourceLinks = new ListView<>("resources", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<ResourceLinkView> item) {
                ResourceLinkView resource = item.getModelObject();
                item.add(new ExternalLink("resourceUrl", resource.href(), resource.title()));
                item.add(new Label("resourceRelation", resource.relation()));
            }
        };
        resourceSection.add(resourceLinks);
        form.add(resourceSection);
        thumbnailPanel = new WebMarkupContainer("thumbnailPanel");
        thumbnailPanel.setVisible(false);
        thumbnailPanel.add(
                new ExternalImage("thumbnail", thumbnailDataUri).add(AttributeModifier.replace("alt", browserTitle)));
        form.add(thumbnailPanel);
        selectedAssets = new ListView<>("selectedAssets", new ArrayList<>()) {
            @Override
            protected void populateItem(ListItem<PortolanAssetView> item) {
                PortolanAssetView asset = item.getModelObject();
                boolean supported = importableAsset(asset);
                item.add(AttributeModifier.replace(
                        "data-search-value", firstPresent(asset.title(), asset.key(), "Unnamed asset")));
                item.add(AttributeModifier.replace("data-portolan-format", importableFormat(asset)));
                item.add(new Label(
                        "assetCollection",
                        firstPresent(asset.collectionTitle(), asset.collectionId(), "Current collection")));
                CheckBox selection = new CheckBox(
                        "assetSelected",
                        assetSelections.computeIfAbsent(asset.href().toString(), ignored -> Model.of(supported)));
                selection.setEnabled(supported);
                item.add(selection);
                item.add(new Label("assetImportability", supported ? "Importable" : "Metadata only"));
                item.add(new Label("assetTitle", firstPresent(asset.title(), asset.key(), "Unnamed asset")));
                item.add(new Label("assetKey", firstPresent(asset.key(), "—")));
                item.add(new Label("assetMediaType", firstPresent(asset.mediaType(), "Unknown media type")));
                item.add(new Label(
                        "assetRoles",
                        asset.roles().isEmpty() ? "No roles declared" : String.join(", ", asset.roles())));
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
        response.render(
                CssHeaderItem.forReference(new PackageResourceReference(PortolanPage.class, "PortolanPage.css")));
        response.render(
                JavaScriptHeaderItem.forReference(new PackageResourceReference(PortolanPage.class, "PortolanPage.js")));
    }

    protected PortolanRegistryFacade facade() {
        return new PortolanRegistryFacade(getCatalog(), storeReadiness());
    }

    protected PortolanDiscoveryService discovery() {
        return new PortolanDiscoveryService(repository());
    }

    protected PortolanCatalogExporter exporter() {
        return new PortolanCatalogExporter(catalog());
    }

    protected Catalog catalog() {
        return getCatalog();
    }

    protected List<String> workspaceNames() {
        Catalog catalog = catalog();
        return catalog == null
                ? List.of()
                : catalog.getWorkspaces().stream()
                        .map(WorkspaceInfo::getName)
                        .sorted()
                        .toList();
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
        return ComponentAuthorizer.ADMIN;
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

    static String readinessCssClass(PortolanStoreReadiness readiness) {
        return readiness.isComplete() ? "portolan-readiness-complete" : "portolan-readiness-warning";
    }

    static String readinessSymbol(PortolanStoreReadiness readiness) {
        return readiness.isComplete() ? "✓" : "!";
    }

    static String publicationReadiness(PortolanStoreReadiness readiness) {
        if (readiness.isComplete()) {
            return "All required stores are available. Preview and publication are enabled for supported assets.";
        }
        return "Some GeoServer store extensions are missing. Preview remains available and identifies unsupported "
                + "assets. Publication stays disabled when the selected plan requires a missing store. See Store "
                + "readiness for installation instructions.";
    }

    static String renderResult(PortolanProvisionResult result) {
        StringBuilder builder = new StringBuilder("Workspace: ")
                .append(result.workspace())
                .append("\nCreated: ")
                .append(result.created())
                .append("\nSkipped: ")
                .append(result.skipped())
                .append("\nFailed: ")
                .append(result.failed())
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
        collectionMetadata.setVisible(document.kind() == PortolanDocumentKind.COLLECTION);
        var metadata = document.metadata();
        metadataType.setObject(document.kind().name());
        metadataLicense.setObject(orFallback(metadata.license()));
        metadataKeywords.setObject(
                metadata.keywords().isEmpty() ? "Not declared" : String.join(", ", metadata.keywords()));
        metadataSpatial.setObject(
                metadata.bbox().isEmpty() ? "Not declared" : metadata.bbox().toString());
        metadataTemporal.setObject(temporalLabel(metadata.temporalStart(), metadata.temporalEnd()));
        DocumentDetails details = documentDetails(document);
        providerCards.setList(
                details.providers().isEmpty()
                        ? metadata.providers().stream()
                                .map(name -> new ProviderView(name, "Not declared", "", ""))
                                .toList()
                        : details.providers());
        metadataAttribution.setObject(details.attribution());
        metadataVersion.setObject(details.version());
        metadataUpdated.setObject(details.updated());
        metadataChecked.setObject(details.checked());
        int importable = (int)
                metadata.assets().stream().filter(PortolanPage::importableAsset).count();
        assetCount.setObject(Integer.toString(metadata.assets().size()));
        importableAssetCount.setObject(Integer.toString(importable));
        fileCount.setObject(details.fileCount());
        rowCount.setObject(details.rowCount());
        assetFormats.setObject(assetFormats(metadata.assets()));
        primaryGeometry.setObject(details.primaryGeometry());
        partitionScheme.setObject(details.partitionScheme());
        partitionStrategy.setObject(details.partitionStrategy());
        partitionKeys.setObject(details.partitionKeys());
        partitionGlob.setObject(details.partitionGlob());
        columnRows.setList(details.columns());
        resourceLinks.setList(details.resources());
        resourceCount.setObject(Integer.toString(details.resources().size()));
        resourceSection.setVisible(!details.resources().isEmpty());
        String thumbnail = PortolanThumbnailFetcher.fetch(metadata.thumbnail());
        thumbnailDataUri.setObject(thumbnail == null ? "" : thumbnail);
        thumbnailPanel.setVisible(thumbnail != null);
        selectedDocument.setObject(document.href().toString());
        selectedTitle.setObject(firstPresent(document.title(), "Untitled document"));
        selectedKind.setObject(document.kind().name());
        selectedDescription.setObject(firstPresent(document.description(), "No description provided."));
        setImportAssets(metadata.assets());
        boolean directlyImportable = metadata.assets().stream().anyMatch(PortolanPage::importableAsset);
        boolean importableCatalog = document.kind() == PortolanDocumentKind.CATALOG
                && !document.children().isEmpty();
        importAction.setVisible(directlyImportable || importableCatalog);
        planCurrentButton.setEnabled(directlyImportable || importableCatalog);
        provisionCurrentButton.setEnabled(false);
        browserError.setObject("");
    }

    private void prepareImportAssets() {
        try {
            List<PortolanAssetView> assets = discovery().importAssets(URI.create(selectedDocument.getObject()));
            setImportAssets(assets);
            boolean importable = assets.stream().anyMatch(PortolanPage::importableAsset);
            planCurrentButton.setEnabled(importable);
            provisionCurrentButton.setEnabled(false);
            output.setObject("");
            browserError.setObject("");
        } catch (RuntimeException e) {
            setImportAssets(List.of());
            planCurrentButton.setEnabled(false);
            provisionCurrentButton.setEnabled(false);
            output.setObject("Could not load catalog assets: " + e.getMessage());
        }
    }

    void setImportAssets(List<PortolanAssetView> assets) {
        selectedAssets.setList(assets);
        assetSelections.clear();
        assets.forEach(asset -> assetSelections.put(asset.href().toString(), Model.of(importableAsset(asset))));
        selectedAssetsPanel.setVisible(!assets.isEmpty());
    }

    private ListView<Breadcrumb> breadcrumbs(String id) {
        return new ListView<>(id, List.of()) {
            @Override
            protected void populateItem(ListItem<Breadcrumb> item) {
                Breadcrumb breadcrumb = item.getModelObject();
                item.add(
                        new Link<Void>("openBreadcrumb") {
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

    private record ProviderView(String name, String roles, String description, String url) implements Serializable {}

    private record ColumnView(String name, String type, String description) implements Serializable {}

    private record ResourceLinkView(String title, String relation, String href) implements Serializable {}

    private record DocumentDetails(
            List<ProviderView> providers,
            List<ColumnView> columns,
            List<ResourceLinkView> resources,
            String attribution,
            String version,
            String updated,
            String checked,
            String fileCount,
            String rowCount,
            String primaryGeometry,
            String partitionScheme,
            String partitionStrategy,
            String partitionKeys,
            String partitionGlob) {}

    private static DocumentDetails documentDetails(PortolanBrowserDocument document) {
        try {
            JsonNode root = JSON.readTree(document.metadata().rawJson());
            List<ProviderView> providers = new ArrayList<>();
            root.path("providers")
                    .forEach(provider -> providers.add(new ProviderView(
                            text(provider, "name"),
                            joined(provider.path("roles")),
                            text(provider, "description"),
                            text(provider, "url"))));
            List<ColumnView> columns = new ArrayList<>();
            root.path("table:columns")
                    .forEach(column -> columns.add(
                            new ColumnView(text(column, "name"), text(column, "type"), text(column, "description"))));
            List<ResourceLinkView> resources = new ArrayList<>();
            root.path("links").forEach(link -> {
                String relation = text(link, "rel");
                String href = text(link, "href");
                if (!href.isBlank()
                        && !Set.of("self", "root", "parent", "child", "item").contains(relation)) {
                    resources.add(new ResourceLinkView(
                            firstPresent(text(link, "title"), relation, href),
                            firstPresent(relation, "link"),
                            document.href().resolve(href).toString()));
                }
            });
            return new DocumentDetails(
                    List.copyOf(providers),
                    List.copyOf(columns),
                    List.copyOf(resources),
                    value(root, "attribution"),
                    firstPresent(text(root, "version"), text(root, "data_version"), "Not declared"),
                    value(root, "updated"),
                    value(root, "checked"),
                    value(root, "partition:file_count"),
                    value(root, "table:row_count"),
                    value(root, "table:primary_geometry"),
                    value(root, "partition:scheme"),
                    value(root, "partition:strategy"),
                    partitionKeys(root.path("partition:keys")),
                    value(root, "partition:glob"));
        } catch (RuntimeException exception) {
            return emptyDocumentDetails();
        }
    }

    private static DocumentDetails emptyDocumentDetails() {
        return new DocumentDetails(
                List.of(),
                List.of(),
                List.of(),
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared",
                "Not declared");
    }

    private static String value(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isMissingNode()) return "Not declared";
        if (value.isTextual()) return orFallback(value.asText());
        return value.toString();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || !value.isTextual() ? "" : value.asText();
    }

    private static String joined(JsonNode values) {
        if (values == null || !values.isArray() || values.isEmpty()) return "Not declared";
        List<String> result = new ArrayList<>();
        values.forEach(value -> {
            if (value.isTextual()) result.add(value.asText());
        });
        return result.isEmpty() ? "Not declared" : String.join(", ", result);
    }

    private static String partitionKeys(JsonNode values) {
        if (values == null || !values.isArray() || values.isEmpty()) return "Not declared";
        List<String> result = new ArrayList<>();
        values.forEach(value -> result.add(firstPresent(text(value, "name"), "unnamed")
                + (text(value, "type").isBlank() ? "" : " (" + text(value, "type") + ")")));
        return String.join(", ", result);
    }

    private static String assetFormats(List<PortolanAssetView> assets) {
        Set<String> formats = assets.stream()
                .map(asset -> firstPresent(asset.mediaType(), extension(asset.href()), "Unknown"))
                .collect(Collectors.toCollection(java.util.TreeSet::new));
        return formats.isEmpty() ? "Not declared" : String.join(", ", formats);
    }

    private static String extension(URI href) {
        String path = href == null ? null : href.getPath();
        if (path == null || !path.contains(".")) return "";
        return path.substring(path.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT);
    }

    private static String documentKindLabel(dev.geoverse.geoserver.portolan.PortolanDocumentKind kind) {
        return kind == null || kind == dev.geoverse.geoserver.portolan.PortolanDocumentKind.UNKNOWN
                ? "STAC DOCUMENT"
                : kind.name();
    }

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
                        java.net.URI.create(selectedDocument.getObject()),
                        workspace.getObject(),
                        styleImportRequested());
        Set<String> selected = assetSelections.entrySet().stream()
                .filter(entry -> Boolean.TRUE.equals(entry.getValue().getObject()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        List<PortolanPublicationEntry> entries = complete.entries().stream()
                .filter(entry ->
                        entry.href() != null && selected.contains(entry.href().toString()))
                .toList();
        return new PortolanPublicationPlan(
                complete.catalogId(),
                complete.catalogHref(),
                complete.workspace(),
                entries,
                complete.importDefaultStyles());
    }

    static boolean importableAsset(PortolanAssetView asset) {
        return !"other".equals(importableFormat(asset));
    }

    static String importableFormat(PortolanAssetView asset) {
        String href = asset.href().getPath().toLowerCase(Locale.ROOT);
        String mediaType = asset.mediaType() == null ? "" : asset.mediaType().toLowerCase(Locale.ROOT);
        if (href.endsWith(".parquet") || href.endsWith(".geoparquet") || mediaType.contains("parquet")) {
            return "parquet";
        }
        if (href.endsWith(".tif") || href.endsWith(".tiff") || mediaType.contains("geotiff")) {
            return "cog";
        }
        if (href.endsWith(".pmtiles") || mediaType.contains("pmtiles")) {
            return "pmtiles";
        }
        return "other";
    }

    private static String temporalLabel(String start, String end) {
        if (start == null && end == null) return "Not declared";
        return orFallback(start) + " — " + orFallback(end);
    }

    static String renderMetadata(PortolanBrowserDocument document) {
        var metadata = document.metadata();
        StringBuilder text = new StringBuilder();
        text.append("Type: ").append(document.kind()).append('\n');
        if (metadata.license() != null)
            text.append("License: ").append(metadata.license()).append('\n');
        if (!metadata.providers().isEmpty())
            text.append("Providers: ")
                    .append(String.join(", ", metadata.providers()))
                    .append('\n');
        if (!metadata.keywords().isEmpty())
            text.append("Keywords: ")
                    .append(String.join(", ", metadata.keywords()))
                    .append('\n');
        if (!metadata.bbox().isEmpty())
            text.append("BBOX: ").append(metadata.bbox()).append('\n');
        if (metadata.temporalStart() != null || metadata.temporalEnd() != null) {
            text.append("Temporal: ")
                    .append(metadata.temporalStart())
                    .append(" — ")
                    .append(metadata.temporalEnd())
                    .append('\n');
        }
        if (metadata.thumbnail() != null)
            text.append("Thumbnail: ").append(metadata.thumbnail()).append('\n');
        text.append("Assets: ").append(metadata.assets().size());
        return text.toString();
    }
}
