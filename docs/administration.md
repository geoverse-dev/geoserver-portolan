# Administration

The extension adds Portolan to the GeoServer Utilities menu. The item and its
server-side page are available only to GeoServer administrators.

## Export a catalog

The **Export catalog** tab creates one static ZIP from selected workspaces. A
strict export uses Portolan 0.3.0 and requires every exported layer to retain a
public Portolan-compatible source asset. A STAC export can use WMS and WFS
service assets without exposing the original datastore location. WFS assets
and discovery links are included only for vector layers. Raster layers retain
their WMS access and any included public source.

Strict export supports a public GeoParquet or COG primary asset. It uses the
layer's WMS rendering as the required thumbnail, so **Include WMS** must remain
enabled. The exporter normalizes small floating-point errors at the WGS84
bounds before it writes the collection extent.

A PMTiles file is a visual derivative. It does not replace the primary data.
Portolan also requires the matching GeoParquet data, a MapLibre style, and a
web-map-links registration. GeoServer cannot infer those resources from a
PMTiles store. The strict exporter therefore rejects a PMTiles-only layer and
identifies it in the page. Use the STAC contract when those resources are not
available.

The public GeoServer URL must use HTTPS. It must not contain credentials, a
query, or a fragment. Source assets must use HTTPS. The exporter omits
recognized local, private-address, and signed source URLs from STAC output. A
strict export fails when such an omission would leave a collection without its
required source.

Each collection README records its producer, license, and public source. The
generated ZIP also contains `VALIDATION.md` with the Rashid command for the
extracted catalog.

The exporter rejects duplicate output paths after it normalizes workspace and
layer names. It also applies these default limits:

| Limit | Default | Java system property |
|---|---:|---|
| Selected workspaces | 100 | `GEOSERVER_PORTOLAN_EXPORT_MAX_WORKSPACES` |
| Layers in one workspace | 10,000 | `GEOSERVER_PORTOLAN_EXPORT_MAX_LAYERS` |
| Compressed ZIP size | 64 MiB | `GEOSERVER_PORTOLAN_EXPORT_MAX_ZIP_BYTES` |

Set a positive integer through `-D<property>=<value>` to lower or raise a
limit. The byte limit prevents unbounded ZIP growth. The current implementation
still builds the bounded ZIP in memory.

## Browse federated sources

A new installation exposes two enabled sources: **Portolan Registry** and
**Geomermaids catalogs**. Select a source card and follow its catalog and
collection cards. Navigation reads only STAC/Portolan JSON. Dataset assets are
not opened until an administrator explicitly provisions a plan.

Collection details intentionally remain compact: description, declared
thumbnail URL, providers, license, keywords, spatial and temporal extent, and
asset count. The page does not provide a feature map, first-row preview,
record pagination or exhaustive Parquet schema.

Custom sources are stored atomically in
`<GEOSERVER_DATA_DIR>/portolan/sources.properties`. The source repository API
supports add, edit, enable, disable and delete. Built-in sources may be
disabled but cannot be deleted or repointed. Source IDs use lowercase letters,
digits, dots, dashes and underscores; remote URLs must use HTTP or HTTPS.

By default, interactive remote navigation rejects loopback, link-local and
private-network destinations. A laboratory instance that deliberately serves
local catalogs can start Java with
`-DGEOSERVER_PORTOLAN_ALLOW_PRIVATE_NETWORKS=true`. Do not enable this option
on an Internet-facing deployment.

## Open a registry catalog

1. Sign in to the GeoServer Web UI.
2. Open **Utilities**, then select **Portolan**.
3. Enter a registry export URL.
4. Select **Load registry** to list available catalog IDs.
5. Copy one catalog ID into the **Catalog id** field.
6. Enter the target GeoServer workspace.

An empty workspace field uses the Portolan catalog ID.

## Check store readiness

The Portolan page always opens, even when a required store extension is absent.
The **Store readiness** section reports one state for each supported format:

| Format | Required GeoServer artifacts |
|---|---|
| GeoParquet | Vanilla: `gs-geoparquet`. Cloud: Parquetry `Parquet`, with `gs-geoparquet` as fallback. |
| COG over HTTP | `gs-cog-core` and `gs-cog-http` |
| PMTiles | `gs-pmtiles-store` |

The module reports `COMPLETE` when all three stores are available. A missing
store does not prevent GeoServer or the Portolan page from starting.

The page reports MBStyle readiness separately. Install `gs-mbstyle` from the
same GeoServer release when you need default style import. A missing MBStyle
extension disables only the style checkbox. You can still plan and provision
the catalog data.

## Import default styles

Select **Import and assign default styles to layers** before you preview the
plan. The option is off by default. It stays disabled when GeoServer does not
provide an MBStyle handler.

The planner identifies collection assets whose `roles` include `style`. When
several styles exist, one asset must also have the `default` role. The planner
does not use asset order to choose between candidates.

The planner publishes every supported collection asset with a `data` or
`visual` role. Multiple representations get separate stores and layers. Their
names use the collection ID and asset key, such as `county__data` and
`county__pmtiles`.

The first version supports collection-level MBStyle assets. It accepts Mapbox
Style Specification version 8 JSON. The document must contain at least one
style layer and must map unambiguously to the target GeoServer layer. When the
style declares a source URL, the importer assigns it only to the matching
asset. The importer also checks that referenced attributes exist in the target
layer. Item styles, SLD conversion, CSS conversion, and full-map layer groups
are outside this version's scope.

The importer creates a workspace style and sets it as the layer's default. A
stable name and source checksum make repeated imports idempotent. The importer
updates changed styles only when their metadata shows that Portolan created
them. It does not overwrite a manually managed style with the same name.

The result keeps data provisioning messages separate from these style states:

| State | Meaning |
|---|---|
| `IMPORTED` | The module created or updated the style and assigned it. |
| `REUSED` | The existing managed style has the same source checksum. |
| `SKIPPED_NO_STYLE` | The collection has no style asset. |
| `SKIPPED_UNSUPPORTED` | The asset, mapping, or installed extension is unsupported. |
| `FAILED` | Retrieval, validation, persistence, or assignment failed. |

A style failure does not remove a datastore, resource, or layer that the same
run created successfully. If assignment fails, the layer keeps its previous
default style. Logs omit URL credentials and query strings.

## Preview a plan

Select **Preview selected catalog plan** before provisioning. The preview does not change the GeoServer catalog.

The federated browser also offers **Preview selected document plan** for the
currently selected catalog or collection. Planning a collection scopes the
result to that collection. Provisioning always recomputes the plan immediately
before changing GeoServer.

Each entry shows the collection, store, layer, asset format, and planned action:

- `CREATE` creates a new store and publishes its resources and layers.
- `EXISTS` reuses a store with the same workspace and name.
- `SKIP` identifies a collection without a usable data asset.
- `UNSUPPORTED` identifies a missing GeoServer store extension.

The preview also shows a reason when the module cannot provision an entry.
It reports `Provisioning: BLOCKED` when the selected catalog needs a missing
store extension. The reason identifies the artifact to install.

## Provision a catalog

Select **Provision selected catalog** to apply the plan. The module creates the workspace and namespace when they do not exist.

The button starts disabled. A provisionable plan enables it. A blocked plan
keeps it disabled. The module checks the plan again immediately before it
changes the GeoServer catalog.

The asset mapping is:

| Portolan asset | GeoServer object |
|---|---|
| GeoParquet | Vanilla: `GeoParquet` data store. Cloud: Parquetry `Parquet`, with classic fallback. Both create feature layers. |
| COG | `GeoTIFF` coverage store and coverage layers |
| PMTiles | `PMTiles` data store and vector tile layers |

Release assets provide three installation choices:

- `slim` contains Portolan and `portolan-java`. Install the three store extensions separately.
- `full` also contains the GeoParquet, COG HTTP, and PMTiles extension assemblies.
- `cloud` adds the Spring Boot adapter required by GeoServer Cloud `/opt/additional_libs`.

The Cloud backend keeps GeoParquet as the Portolan asset format. It changes
only the GeoServer store implementation. Existing stores retain their original
type.

All distributions require the GeoServer version used to build the release.
Stop vanilla GeoServer before you extract `slim` or `full` into `WEB-INF/lib`.
Mount the extracted `cloud` files in the GeoServer Cloud Web UI service.

The module first asks the datastore to calculate native and geographic bounds.
It preserves those values when both are available. Otherwise, it uses the
collection bbox as a fallback. The fallback transforms WGS84 coordinates into
the native CRS. A bbox that crosses the antimeridian expands to the full
longitude range required by GeoServer.

## Provenance

The module writes metadata on managed stores and resources:

```text
portolan.managed
portolan.catalog
portolan.collection
portolan.asset
```

These values identify the source catalog, collection, and asset.

## Logs

GeoServer logs each planning and provisioning step under `dev.geoverse.geoserver.portolan`.
The messages include the catalog ID, workspace, collection, format, store, action, bounds, and layer result.
Style import messages include the per-layer state and a concise reason.

Increase the logger level in GeoServer when you need more detail from the surrounding store implementation.

## Failure behavior

The module keeps processing other plan entries when one store cannot publish its layers. The result panel reports the failure message.

Common causes include a missing store extension, an unreachable asset URL, invalid credentials, or a store that exposes no native resource names.

Default style failures can also indicate a missing `gs-mbstyle` extension, an
unsafe style URL, invalid MBStyle JSON, or an ambiguous `source-layer` mapping.
The module skips styles that target another asset or reference missing fields.
