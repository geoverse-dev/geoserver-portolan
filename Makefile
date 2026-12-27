.PHONY: help test test-cloud coverage build build-cloud install check-export check-export-rashid check-package check

MVN ?= mvn
GEOSERVER_SRC ?=
RASHID_VERSION ?= 0.4.0
UVX ?= uvx
PYTHON ?= python3
EXPORT_CHECK_DIR ?= $(CURDIR)/target/catalog-export-check

help:
	@printf '%s\n' 'Targets: test test-cloud coverage build build-cloud install check-export check-export-rashid check-package check'
	@printf '%s\n' 'Use GEOSERVER_SRC=/path/to/geoserver to build with the GeoServer community parent.'

test:
	@if [ -n "$(GEOSERVER_SRC)" ]; then \
		tmp="$(GEOSERVER_SRC)/src/community/portolan-build-check"; \
		if [ -e "$$tmp" ]; then echo "temporary path exists: $$tmp"; exit 2; fi; \
		mkdir "$$tmp"; \
		cp -R pom.xml Makefile README.md docs src "$$tmp"/; \
		$(MVN) -f "$$tmp/pom.xml" test; \
		status=$$?; \
		mv "$$tmp" "/tmp/portolan-build-check-$$$$"; \
		exit $$status; \
	else \
		$(MVN) test; \
	fi

test-cloud:
	$(MVN) -f cloud/pom.xml test

coverage:
	@if [ -n "$(GEOSERVER_SRC)" ]; then \
		tmp="$(GEOSERVER_SRC)/src/community/portolan-build-check"; \
		if [ -e "$$tmp" ]; then echo "temporary path exists: $$tmp"; exit 2; fi; \
		mkdir "$$tmp"; \
		cp -R pom.xml Makefile README.md docs src "$$tmp"/; \
		$(MVN) -f "$$tmp/pom.xml" test; \
		status=$$?; \
		report="/tmp/portolan-coverage-$$$$"; \
		mv "$$tmp" "$$report"; \
		echo "Coverage report: $$report/target/site/jacoco/index.html"; \
		exit $$status; \
	else \
		$(MVN) test; \
		echo 'Coverage report: target/site/jacoco/index.html'; \
	fi

build:
	@if [ -n "$(GEOSERVER_SRC)" ]; then \
		tmp="$(GEOSERVER_SRC)/src/community/portolan-build-check"; \
		if [ -e "$$tmp" ]; then echo "temporary path exists: $$tmp"; exit 2; fi; \
		mkdir "$$tmp"; \
		cp -R pom.xml Makefile README.md docs src "$$tmp"/; \
		$(MVN) -f "$$tmp/pom.xml" package; \
		status=$$?; \
		mv "$$tmp" "/tmp/portolan-build-check-$$$$"; \
		exit $$status; \
	else \
		$(MVN) package; \
	fi

build-cloud:
	$(MVN) -f cloud/pom.xml package

install:
	@if [ -n "$(GEOSERVER_SRC)" ]; then \
		tmp="$(GEOSERVER_SRC)/src/community/portolan-build-check"; \
		if [ -e "$$tmp" ]; then echo "temporary path exists: $$tmp"; exit 2; fi; \
		mkdir "$$tmp"; \
		cp -R pom.xml Makefile README.md docs src "$$tmp"/; \
		$(MVN) -f "$$tmp/pom.xml" install; \
		status=$$?; \
		mv "$$tmp" "/tmp/portolan-build-check-$$$$"; \
		exit $$status; \
	else \
		$(MVN) install; \
	fi

check-export:
	@rm -rf "$(EXPORT_CHECK_DIR)"
	@mkdir -p "$(EXPORT_CHECK_DIR)"
	@if [ -n "$(GEOSERVER_SRC)" ]; then \
		tmp="$(GEOSERVER_SRC)/src/community/portolan-export-check"; \
		if [ -e "$$tmp" ]; then echo "temporary path exists: $$tmp"; exit 2; fi; \
		mkdir "$$tmp"; \
		cp -R pom.xml Makefile README.md docs src "$$tmp"/; \
		$(MVN) -f "$$tmp/pom.xml" -Djacoco.skip=true \
			-Dtest=PortolanCatalogExportAcceptanceTest \
			-Dportolan.export.output="$(EXPORT_CHECK_DIR)" test; \
		status=$$?; \
		mv "$$tmp" "/tmp/portolan-export-check-$$$$"; \
		exit $$status; \
	else \
		$(MVN) -Djacoco.skip=true -Dtest=PortolanCatalogExportAcceptanceTest \
			-Dportolan.export.output="$(EXPORT_CHECK_DIR)" test; \
	fi
	@test -f "$(EXPORT_CHECK_DIR)/strict/catalog.json"
	@test -f "$(EXPORT_CHECK_DIR)/stac/catalog.json"
	@printf 'Catalog export fixtures: %s\n' "$(EXPORT_CHECK_DIR)"

check-export-rashid: check-export
	$(UVX) --from 'rashid==$(RASHID_VERSION)' rashid check \
		--structural --extensions --schema --no-data --no-live --json \
		"$(EXPORT_CHECK_DIR)/strict" > "$(EXPORT_CHECK_DIR)/rashid-report.json"
	@$(PYTHON) -c 'import json, pathlib; report = json.loads(pathlib.Path("$(EXPORT_CHECK_DIR)/rashid-report.json").read_text()); assert report.get("passed") is True, report'
	@printf 'Rashid report: %s\n' "$(EXPORT_CHECK_DIR)/rashid-report.json"

check-package: build

check: coverage test-cloud check-export-rashid check-package
