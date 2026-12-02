// Markdown Bar: the reading bar drawn on top of the built-in Markdown preview.
//
// The preview patches <body> on every edit, so the bar lives outside it, in a
// shadow root on a child of <html>. Choices are applied through constructed
// stylesheets (see bar.css) and reported to the IDE, which stores them and
// echoes them to every preview.
(function () {
  "use strict";

  if (window.__markdownbarLoaded) {
    return;
  }
  window.__markdownbarLoaded = true;

  var MSG_READY = "markdownbar.ready";
  var MSG_CHANGE = "markdownbar.change";
  var MSG_EDIT = "markdownbar.edit";
  var MSG_STATE = "markdownbar.state";

  // Must match ReadingState on the IDE side.
  var MIN_CHARS = 40, MAX_CHARS = 200, MIN_FONT = 8, MAX_FONT = 32;
  var PRESETS = [
    { id: "a4", label: "A4", width: "160mm", chars: null },
    { id: "narrow", label: "Narrow", width: "66ch", chars: 66 },
    { id: "medium", label: "Medium", width: "80ch", chars: 80 },
    { id: "wide", label: "Wide", width: "100ch", chars: 100 },
    { id: "full", label: "Full", width: null, chars: null },
    { id: "custom", label: "Custom", width: null, chars: null }
  ];

  // Filled in by the IDE when it serves this file (see ReadingBarResources).
  var CSS_TEXT = "MARKDOWNBAR_CSS_PLACEHOLDER";
  var INITIAL_STATE = "MARKDOWNBAR_STATE_PLACEHOLDER";

  var root = document.documentElement;
  var state = { widthMode: "medium", customChars: 80, fontSize: 0, fontFamily: "" };
  var fonts = [];
  var host, shadow, bar, widthSelect, charsInput, sizeLabel, fontSelect;
  var charsTimer = null;
  var stateReceived = false;
  // What this page last sent and has not yet seen echoed back.
  var pendingEcho = null;
  var pendingTimer = null;

  // Everything visual lives in constructed stylesheets and a shadow root: HTML
  // export copies the page's markup and linked styles, and none of this is either.
  var staticSheet = new CSSStyleSheet();
  staticSheet.replaceSync(CSS_TEXT);
  var dynamicSheet = new CSSStyleSheet();
  dynamicSheet.replaceSync(":root {} body {}");
  var rootVars = dynamicSheet.cssRules[0].style;
  var bodyStyle = dynamicSheet.cssRules[1].style;

  function el(tag, attrs, text) {
    var node = document.createElement(tag);
    for (var key in attrs || {}) {
      node.setAttribute(key, attrs[key]);
    }
    if (text != null) {
      node.textContent = text;
    }
    return node;
  }

  function clamp(value, min, max) {
    return Math.min(max, Math.max(min, value));
  }

  function preset(id) {
    for (var i = 0; i < PRESETS.length; i++) {
      if (PRESETS[i].id === id) {
        return PRESETS[i];
      }
    }
    return PRESETS[2];
  }

  function maxWidthOf(s) {
    return s.widthMode === "custom" ? clamp(s.customChars, MIN_CHARS, MAX_CHARS) + "ch" : preset(s.widthMode).width;
  }

  // The size the preview uses when the reader has not chosen one. Only asked
  // while no size is chosen, so the computed value is the preview's own.
  function previewFontSize() {
    var size = document.body ? Math.round(parseFloat(getComputedStyle(document.body).fontSize)) : 14;
    return isFinite(size) && size > 0 ? size : 14;
  }

  function buildBar() {
    bar = el("div", { id: "markdownbar-bar" });

    var widthLabel = el("label", {}, "Width");
    widthSelect = el("select", { id: "markdownbar-width", title: "Text width" });
    PRESETS.forEach(function (p) {
      widthSelect.appendChild(el("option", { value: p.id }, p.label));
    });
    charsInput = el("input", {
      id: "markdownbar-chars", type: "number", min: String(MIN_CHARS), max: String(MAX_CHARS), step: "1",
      title: "Text width in characters (" + MIN_CHARS + "-" + MAX_CHARS + ")"
    });
    widthLabel.appendChild(widthSelect);
    widthLabel.appendChild(charsInput);
    widthLabel.appendChild(el("span", {}, "ch"));

    var sizeGroup = el("span", { "class": "markdownbar-group" });
    var smaller = el("button", { id: "markdownbar-smaller", type: "button", title: "Smaller text" }, "\u2212");
    sizeLabel = el("button", { id: "markdownbar-size", type: "button", title: "Reset to the preview's default size" });
    var larger = el("button", { id: "markdownbar-larger", type: "button", title: "Larger text" }, "+");
    sizeGroup.appendChild(el("span", {}, "Size"));
    sizeGroup.appendChild(smaller);
    sizeGroup.appendChild(sizeLabel);
    sizeGroup.appendChild(larger);

    var fontLabel = el("label", {}, "Font");
    fontSelect = el("select", { id: "markdownbar-font", title: "Text font" });
    fontLabel.appendChild(fontSelect);

    var edit = el("button", { id: "markdownbar-edit", type: "button", title: "Back to the editor" }, "Edit");

    bar.appendChild(widthLabel);
    bar.appendChild(sizeGroup);
    bar.appendChild(fontLabel);
    bar.appendChild(edit);

    widthSelect.addEventListener("change", function () {
      var next = widthSelect.value;
      // Custom starts from whatever the column was, so the text does not jump.
      var chars = next === "custom" ? (preset(state.widthMode).chars || state.customChars) : state.customChars;
      change({ widthMode: next, customChars: chars });
    });
    charsInput.addEventListener("input", function () {
      var value = parseInt(charsInput.value, 10);
      if (!isFinite(value)) {
        return;
      }
      // Applied once typing pauses: "12" on the way to "120" must not clamp to 40.
      clearTimeout(charsTimer);
      charsTimer = setTimeout(function () {
        change({ widthMode: "custom", customChars: clamp(value, MIN_CHARS, MAX_CHARS) });
      }, 400);
    });
    charsInput.addEventListener("blur", function () {
      syncControls();
    });
    smaller.addEventListener("click", function () {
      change({ fontSize: clamp((state.fontSize || previewFontSize()) - 1, MIN_FONT, MAX_FONT) });
    });
    larger.addEventListener("click", function () {
      change({ fontSize: clamp((state.fontSize || previewFontSize()) + 1, MIN_FONT, MAX_FONT) });
    });
    sizeLabel.addEventListener("click", function () {
      change({ fontSize: 0 });
    });
    fontSelect.addEventListener("change", function () {
      change({ fontFamily: fontSelect.value });
    });
    edit.addEventListener("click", function () {
      post(MSG_EDIT, "");
    });
  }

  function fillFonts() {
    while (fontSelect.firstChild) {
      fontSelect.removeChild(fontSelect.firstChild);
    }
    fontSelect.appendChild(el("option", { value: "" }, "Default"));
    var names = fonts.slice();
    // A stored font that is not installed here still shows, so the choice is visible.
    if (state.fontFamily && names.indexOf(state.fontFamily) < 0) {
      names.unshift(state.fontFamily);
    }
    names.forEach(function (name) {
      fontSelect.appendChild(el("option", { value: name }, name));
    });
  }

  function syncControls() {
    widthSelect.value = state.widthMode;
    var p = preset(state.widthMode);
    var hasChars = state.widthMode === "custom" || p.chars != null;
    charsInput.disabled = !hasChars;
    if (shadow.activeElement !== charsInput) {
      charsInput.value = hasChars ? String(state.widthMode === "custom" ? state.customChars : p.chars) : "";
    }
    sizeLabel.textContent = String(state.fontSize || previewFontSize());
    fontSelect.value = state.fontFamily;
  }

  function applyStyles() {
    var width = maxWidthOf(state);
    if (width) {
      rootVars.setProperty("--markdownbar-max-width", width);
    } else {
      rootVars.removeProperty("--markdownbar-max-width");
    }
    if (state.fontSize) {
      bodyStyle.setProperty("font-size", state.fontSize + "px", "important");
    } else {
      bodyStyle.removeProperty("font-size");
    }
    // The IDE only ever sends names made of letters, digits and " -_.,()+&",
    // so quoting is enough; anything else is refused here as well.
    if (state.fontFamily && /^[^"'\\;{}<>\n]+$/.test(state.fontFamily)) {
      bodyStyle.setProperty("font-family", '"' + state.fontFamily + '", sans-serif', "important");
    } else {
      bodyStyle.removeProperty("font-family");
    }
  }

  // The bar takes the page's own colours so it follows the IDE theme.
  function syncColours() {
    if (!document.body) {
      return;
    }
    var style = getComputedStyle(document.body);
    var bg = style.backgroundColor;
    if (!bg || bg === "transparent" || bg === "rgba(0, 0, 0, 0)") {
      bg = getComputedStyle(root).backgroundColor;
    }
    if (bg && bg !== "transparent" && bg !== "rgba(0, 0, 0, 0)") {
      rootVars.setProperty("--markdownbar-bar-bg", bg);
    }
    if (style.color) {
      rootVars.setProperty("--markdownbar-bar-fg", style.color);
    }
  }

  // Lines the bar's contents up with the text column below it.
  function alignBar() {
    if (!document.body) {
      return;
    }
    var rect = document.body.getBoundingClientRect();
    var style = getComputedStyle(document.body);
    var left = rect.left + (parseFloat(style.paddingLeft) || 0);
    var right = root.clientWidth - rect.right + (parseFloat(style.paddingRight) || 0);
    rootVars.setProperty("--markdownbar-bar-left", Math.max(0, Math.round(left)) + "px");
    rootVars.setProperty("--markdownbar-bar-right", Math.max(0, Math.round(right)) + "px");
  }

  function render() {
    applyStyles();
    syncControls();
    syncColours();
    alignBar();
  }

  function sameState(a, b) {
    return a.widthMode === b.widthMode && a.customChars === b.customChars &&
      a.fontSize === b.fontSize && a.fontFamily === b.fontFamily;
  }

  // A control changed: show it at once, then tell the IDE.
  function change(patch) {
    var next = {
      widthMode: patch.widthMode != null ? patch.widthMode : state.widthMode,
      customChars: patch.customChars != null ? patch.customChars : state.customChars,
      fontSize: patch.fontSize != null ? patch.fontSize : state.fontSize,
      fontFamily: patch.fontFamily != null ? patch.fontFamily : state.fontFamily
    };
    if (sameState(next, state)) {
      syncControls();
      return;
    }
    state = next;
    render();
    // Until the IDE echoes this exact state, older echoes are ignored, so quick
    // clicks are not stepped back by the answer to an earlier one.
    pendingEcho = state;
    clearTimeout(pendingTimer);
    pendingTimer = setTimeout(function () { pendingEcho = null; }, 2000);
    post(MSG_CHANGE, JSON.stringify(state));
  }

  function onState(data) {
    var message;
    try {
      message = JSON.parse(data);
    } catch (error) {
      return;
    }
    if (!message || typeof message !== "object") {
      return;
    }
    stateReceived = true;
    var incoming = {
      widthMode: typeof message.widthMode === "string" ? preset(message.widthMode).id : state.widthMode,
      customChars: typeof message.customChars === "number" ? clamp(Math.round(message.customChars), MIN_CHARS, MAX_CHARS) : state.customChars,
      fontSize: typeof message.fontSize === "number" && message.fontSize > 0 ? clamp(Math.round(message.fontSize), MIN_FONT, MAX_FONT) : 0,
      fontFamily: typeof message.fontFamily === "string" ? message.fontFamily : ""
    };
    var incomingFonts = Array.isArray(message.fonts)
      ? message.fonts.filter(function (name) { return typeof name === "string"; })
      : fonts;
    var fontsChanged = incomingFonts.join("\n") !== fonts.join("\n") || incoming.fontFamily !== state.fontFamily;
    fonts = incomingFonts;
    if (pendingEcho) {
      if (!sameState(incoming, pendingEcho)) {
        if (fontsChanged) {
          fillFonts();
          syncControls();
        }
        return;
      }
      pendingEcho = null;
    }
    state = incoming;
    if (fontsChanged || fontSelect.options.length === 0) {
      fillFonts();
    }
    render();
  }

  function pipe() {
    var tools = window.__IntelliJTools;
    return tools && tools.messagePipe ? tools.messagePipe : null;
  }

  function post(tag, data) {
    var p = pipe();
    if (p) {
      p.post(tag, data);
    }
  }

  function attach() {
    if (host.parentNode !== root) {
      root.appendChild(host);
    }
  }

  // The first request can be posted before the IDE side is listening, so the
  // page keeps asking (for up to ~15 s) until a state has actually arrived.
  function askForState(attempt) {
    if (stateReceived || attempt > 50) {
      return;
    }
    post(MSG_READY, "");
    setTimeout(function () { askForState(attempt + 1); }, 300);
  }

  function connect(attempt) {
    var p = pipe();
    if (p) {
      p.subscribe(MSG_STATE, onState);
      askForState(0);
      // The IDE announces the moment its side of the pipe is usable.
      window.addEventListener("IdeReady", function () { post(MSG_READY, ""); });
      return;
    }
    if (attempt < 50) {
      setTimeout(function () { connect(attempt + 1); }, 100);
    }
  }

  function start() {
    document.adoptedStyleSheets = document.adoptedStyleSheets.concat([staticSheet, dynamicSheet]);
    host = el("div", { id: "markdownbar-host" });
    shadow = host.attachShadow({ mode: "open" });
    shadow.adoptedStyleSheets = [staticSheet];
    buildBar();
    shadow.appendChild(bar);
    // Settings the IDE put into this file: applied before the first paint.
    if (INITIAL_STATE) {
      onState(INITIAL_STATE);
      stateReceived = false; // still confirm over the pipe; this copy may be a cached one
    }
    fillFonts();
    attach();
    render();

    // Keep the bar if anything ever drops it, and re-read colours when the
    // preview swaps its stylesheets (theme change).
    new MutationObserver(function () {
      attach();
      setTimeout(syncColours, 50);
      setTimeout(syncColours, 500);
    }).observe(root, { childList: true });
    if (document.head) {
      new MutationObserver(function () {
        setTimeout(render, 50);
        setTimeout(render, 500);
      }).observe(document.head, { childList: true, subtree: true, attributes: true });
    }
    // In a narrow pane the bar wraps onto more rows; the page makes room for whatever it takes.
    var reserve = function () {
      rootVars.setProperty("--markdownbar-bar-height", Math.ceil(bar.getBoundingClientRect().height) + "px");
    };
    new ResizeObserver(reserve).observe(bar);
    // The column moves when the pane is resized or the text size changes.
    new ResizeObserver(alignBar).observe(document.body);
    window.addEventListener("resize", alignBar);
    reserve();
    window.addEventListener("load", render);
    window.addEventListener("focus", syncColours);

    connect(0);
  }

  if (document.body) {
    start();
  } else {
    document.addEventListener("DOMContentLoaded", start);
  }
})();
