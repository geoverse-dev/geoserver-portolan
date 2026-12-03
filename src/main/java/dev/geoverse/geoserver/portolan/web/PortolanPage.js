(function () {
  "use strict";

  function normalize(value) {
    return (value || "")
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .toLocaleLowerCase();
  }

  function installFilter(input) {
    var name = input.getAttribute("data-portolan-filter");
    var list = document.querySelector('[data-portolan-list="' + name + '"]');
    if (!list) return;
    var empty = list.querySelector('[data-portolan-empty="' + name + '"]');

    function filter() {
      var query = normalize(input.value.trim());
      var formatButtons = Array.from(document.querySelectorAll(
        '[data-portolan-format-filters="' + name + '"] [data-portolan-format-toggle][aria-pressed="true"]'
      ));
      var formats = formatButtons.map(function (button) { return button.getAttribute("data-portolan-format-toggle"); });
      var cards = list.querySelectorAll("[data-search-value]");
      var visible = 0;
      cards.forEach(function (card) {
        var matchesText = !query || normalize(card.getAttribute("data-search-value")).indexOf(query) >= 0;
        var matchesFormat = !formatControls || formats.indexOf(card.getAttribute("data-portolan-format")) >= 0;
        var matches = matchesText && matchesFormat;
        card.hidden = !matches;
        if (matches) visible += 1;
      });
      if (empty) empty.hidden = visible !== 0;
    }

    input.addEventListener("input", filter);
    var formatControls = document.querySelector(
      '[data-portolan-format-filters="' + name + '"]'
    );
    if (formatControls) formatControls.querySelectorAll("[data-portolan-format-toggle]").forEach(function (button) {
      button.addEventListener("click", function () {
        button.setAttribute("aria-pressed", button.getAttribute("aria-pressed") !== "true" ? "true" : "false");
        var all = formatControls.querySelector("[data-portolan-format-all]");
        var specifics = Array.from(formatControls.querySelectorAll("[data-portolan-format-toggle]"));
        if (all) all.setAttribute("aria-pressed", specifics.every(function (item) {
          return item.getAttribute("aria-pressed") === "true";
        }) ? "true" : "false");
        filter();
      });
    });
    if (formatControls) formatControls.querySelectorAll("[data-portolan-format-all]").forEach(function (button) {
      button.addEventListener("click", function () {
        formatControls.querySelectorAll("[data-portolan-format-toggle]").forEach(function (item) {
          item.setAttribute("aria-pressed", "true");
        });
        button.setAttribute("aria-pressed", "true");
        filter();
      });
    });
    filter();
  }

  function initialize() {
    document.querySelectorAll("[data-portolan-filter]").forEach(installFilter);
    document.querySelectorAll("[data-portolan-check]").forEach(function (button) {
      button.addEventListener("click", function () {
        var name = button.getAttribute("data-portolan-check");
        document.querySelectorAll('[data-portolan-list="' + name + '"] [data-search-value]:not([hidden]) input[type="checkbox"]:not(:disabled)')
          .forEach(function (checkbox) { checkbox.checked = true; });
      });
    });
    document.querySelectorAll("[data-portolan-uncheck]").forEach(function (button) {
      button.addEventListener("click", function () {
        var name = button.getAttribute("data-portolan-uncheck");
        document.querySelectorAll('[data-portolan-list="' + name + '"] [data-search-value]:not([hidden]) input[type="checkbox"]:not(:disabled)')
          .forEach(function (checkbox) { checkbox.checked = false; });
      });
    });
    document.querySelectorAll("[data-portolan-confirm]").forEach(function (control) {
      control.addEventListener("click", function (event) {
        if (!window.confirm(control.getAttribute("data-portolan-confirm"))) event.preventDefault();
      });
    });
    document.querySelectorAll(".portolan-tabs label").forEach(function (label) {
      label.addEventListener("click", function () {
        sessionStorage.setItem("portolan-active-tab", label.getAttribute("for"));
      });
    });
    document.querySelectorAll("[data-portolan-tab-after-submit]").forEach(function (button) {
      button.addEventListener("click", function () {
        sessionStorage.setItem("portolan-active-tab", button.getAttribute("data-portolan-tab-after-submit"));
      });
    });
    document.querySelectorAll("[data-portolan-open-dialog]").forEach(function (button) {
      button.addEventListener("click", function () {
        var dialog = document.getElementById(button.getAttribute("data-portolan-open-dialog"));
        if (dialog && dialog.showModal) dialog.showModal();
      });
    });
    document.querySelectorAll("[data-portolan-close-dialog]").forEach(function (button) {
      button.addEventListener("click", function () {
        var dialog = document.getElementById(button.getAttribute("data-portolan-close-dialog"));
        if (dialog) dialog.close();
      });
    });
    var activeTab = sessionStorage.getItem("portolan-active-tab");
    if (activeTab === "portolan-selected-tab" && !document.querySelector(".portolan-import-action")) {
      activeTab = "portolan-browser-tab";
      sessionStorage.setItem("portolan-active-tab", activeTab);
    }
    var activeInput = activeTab && document.getElementById(activeTab);
    if (activeInput) activeInput.checked = true;
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initialize);
  } else {
    initialize();
  }
})();
