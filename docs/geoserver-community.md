# GeoServer community integration

This repository is intended to live as a Git submodule under a GeoServer source
tree.

Use this layout for GeoServer vanilla:

```text
geoserver/
  src/
    community/
      portolan/       -> git submodule for geoserver-portolan
```

Add the submodule from the GeoServer repository:

```bash
git checkout geoserver-portolan
git submodule add git@github.com:jemacchi/geoserver-portolan.git src/community/portolan
```

Then add `portolan` to `src/community/pom.xml` as a module.

```xml
<module>portolan</module>
```

Build from the GeoServer repository:

```bash
mvn -pl :geoserver-portolan -am install
```

The module contributes a Web UI menu page through `applicationContext.xml`.
The page appears as `Portolan` in the Utilities menu.

The module uses these Maven coordinates:

```text
io.multivers.geoserver:geoserver-portolan
```

Its Java API starts at `io.multivers.geoserver.portolan`.

## Dependency on portolan-java

The module depends on:

```xml
<groupId>org.portolan</groupId>
<artifactId>portolan-java</artifactId>
<version>0.1.5</version>
```

Install the released JAR locally before building GeoServer if GitHub Packages is
not configured in your Maven settings. Install the release asset with explicit
release coordinates:

```bash
gh release download v0.1.5 \
  --repo geoverse-dev/portolan-java \
  --pattern 'portolan-java-0.1.5.jar' \
  --dir /tmp/portolan-java-0.1.5
mvn install:install-file \
  -Dfile=/tmp/portolan-java-0.1.5/portolan-java-0.1.5.jar \
  -DgroupId=org.portolan \
  -DartifactId=portolan-java \
  -Dversion=0.1.5 \
  -Dpackaging=jar \
  -DgeneratePom=true
```
