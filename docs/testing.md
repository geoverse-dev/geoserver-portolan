# Testing

The test suite checks planning, provisioning, registry access, store detection, provenance, bounding boxes, and the Web UI workflow.

## Prerequisites

Install the released `portolan-java` artifact before you test the module when
GitHub Packages is not configured:

```bash
gh release download v1.0.0-RC6 --repo geoverse-dev/portolan-java \
  --pattern 'portolan-java-1.0.0-RC6.jar' \
  --pattern 'portolan-java-1.0.0-RC6.pom' \
  --dir /tmp/portolan-java-1.0.0-RC6
mvn install:install-file \
  -Dfile=/tmp/portolan-java-1.0.0-RC6/portolan-java-1.0.0-RC6.jar \
  -DpomFile=/tmp/portolan-java-1.0.0-RC6/portolan-java-1.0.0-RC6.pom
```

The module pins the released Java 17 core `dev.geoverse.portolan:portolan-java:1.0.0-RC6`
and explicitly selects its lightweight STAC reader. The optional Java 25
Parquetry reader is not part of the GeoServer extension runtime.

Use a GeoServer checkout whose version matches the parent version in `pom.xml`.
The current module uses GeoServer `3.1.0-SNAPSHOT`.
GeoServer 3.1 requires Maven 3.9 or newer. Set `MVN` when the system Maven is
older.

## Run the tests

From this repository, provide the GeoServer source directory:

```bash
GEOSERVER_SRC=/path/to/geoserver \
  MVN=/path/to/maven-3.9/bin/mvn \
  make test
```

The Make target copies the module under `src/community` temporarily. Maven can then resolve the GeoServer community parent.

To run the module after it is already linked under `src/community/portolan`, use the GeoServer reactor:

```bash
mvn -f src/community/pom.xml -Pportolan -pl portolan test
```

## Measure coverage

Run:

```bash
GEOSERVER_SRC=/path/to/geoserver make coverage
```

JaCoCo writes HTML and XML reports. The Make target prints the HTML report path after the test run.

The Maven build enforces at least 85% line coverage for the module. A lower result fails the `test` phase.

## Test boundaries

Unit tests use local catalog fixtures and do not contact the public registry. They cover these behaviors:

- parsing a downloaded catalog through `portolan-java`;
- choosing data assets and mapping their formats;
- selecting Parquetry in GeoServer Cloud and the classic GeoParquet fallback;
- reading collection bounding boxes;
- creating workspaces, stores, and provenance metadata;
- handling absent plugins and failed layer publication;
- reporting store readiness and blocking unsafe provisioning;
- detecting optional MBStyle support without a runtime dependency;
- selecting default style assets by role and resolving relative URLs;
- rejecting unsafe, invalid, unsupported, or ambiguous styles;
- importing, reusing, updating, and rolling back workspace styles;
- keeping layer provisioning results separate from style results;
- restricting the Wicket page to administrators;
- validating export URLs, unique output paths, structural links, and size limits;
- reading a registry and catalog from local file URIs.
- navigating registry and direct catalog sources through a common model;
- persisting custom sources and protecting built-in sources;
- blocking private-network catalog URLs unless laboratory mode is enabled.

The tests replace store readers when the behavior under test does not require real data. This keeps GeoParquet, COG, and PMTiles unit tests deterministic.

A running GeoServer remains the integration boundary for opening remote assets through their real store implementations.

## Compatibility matrix

| Runtime | Version under test | Style requirement |
|---|---|---|
| Vanilla GeoServer | `3.1.0-SNAPSHOT` | Matching `gs-mbstyle` extension |
| GeoServer Cloud | GeoServer `3.1.0-SNAPSHOT` services | Mapbox styling extension in the Web UI service |

Unit tests exercise the GeoServer `StyleHandler` contract without loading an
MBStyle implementation directly. This boundary verifies that ordinary data
provisioning starts and runs without the optional extension. Run a deployment
smoke test with the matching extension before publishing a release for another
GeoServer version.

## Continuous integration

The `test.yml` workflow runs the suite for pushes to `main` and pull requests. It uploads the JaCoCo report as a workflow artifact.

The release workflow runs the same Maven test phase before it assembles and
validates the `slim`, `full`, and `cloud` extension ZIPs. It also runs the
Spring Boot auto-configuration tests from `cloud`.

Run those tests locally with:

```bash
make test-cloud
```

## Validate catalog exports

Generate deterministic strict Portolan and flexible STAC exports, then reopen
them with `portolan-java`:

```bash
GEOSERVER_SRC=/path/to/geoserver make check-export
```

Validate the strict export with the pinned Rashid release:

```bash
GEOSERVER_SRC=/path/to/geoserver make check-export-rashid
```

The acceptance fixture covers GeoParquet, COG, WGS84 boundary normalization,
WMS thumbnails, and collection provenance. Unit tests also verify that a
PMTiles-only strict export fails with an actionable message.

Generated ZIPs, extracted catalogs, and the Rashid JSON report stay under
`target/catalog-export-check/`. Git ignores this directory. CI uploads the
Rashid report as a temporary workflow artifact.

Run every local gate with:

```bash
GEOSERVER_SRC=/path/to/geoserver make check
```
