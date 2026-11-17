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
      var cards = list.querySelectorAll("[data-search-value]");
      var visible = 0;
      cards.forEach(function (card) {
        var matches = !query || normalize(card.getAttribute("data-search-value")).indexOf(query) >= 0;
        card.hidden = !matches;
        if (matches) visible += 1;
      });
      if (empty) empty.hidden = visible !== 0;
    }

    input.addEventListener("input", filter);
    filter();
  }

  function initialize() {
    document.querySelectorAll("[data-portolan-filter]").forEach(installFilter);
    document.querySelectorAll("[data-portolan-check]").forEach(function (button) {
      button.addEventListener("click", function () {
        var name = button.getAttribute("data-portolan-check");
        document.querySelectorAll('[data-portolan-list="' + name + '"] input[type="checkbox"]:not(:disabled)')
          .forEach(function (checkbox) { checkbox.checked = true; });
      });
    });
    document.querySelectorAll("[data-portolan-uncheck]").forEach(function (button) {
      button.addEventListener("click", function () {
        var name = button.getAttribute("data-portolan-uncheck");
        document.querySelectorAll('[data-portolan-list="' + name + '"] input[type="checkbox"]:not(:disabled)')
          .forEach(function (checkbox) { checkbox.checked = false; });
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
