package me.tbsten.katachi.diff.internal

// The end of the page's script (see DiffHtmlScript.kt): the view menu, the URL state and the anchors.
internal val VIEW_SCRIPT: String = """
  // The view settings are rarely touched, so they sit folded behind one button.
  const menuButton = document.querySelector(".menu-button"), panel = document.getElementById("view-panel");
  const setMenu = open => { panel.hidden = !open; menuButton.setAttribute("aria-expanded", String(open)); };
  menuButton.addEventListener("click", () => setMenu(panel.hidden));
  document.addEventListener("keydown", e => { if (e.key === "Escape" && !panel.hidden) { setMenu(false); menuButton.focus(); } });
  document.addEventListener("click", e => { if (!panel.hidden && !e.target.closest(".menu")) setMenu(false); });

  // The view lives in the URL hash, so a link opens the report as it was shown. Only what differs from
  // the default is written, and replaceState keeps the Back button for real navigation.
  const DEFAULTS = { lines: "total", score: "weighted", path: "short", sort: "definition" };
  const PARAM = { lines: "lines", score: "heat", path: "path", sort: "sort" };
  const sortSelect = document.querySelector("[data-control=sort]");
  const ALLOWED = {
    lines: ["total", "split"], score: ["weighted", "raw"], path: ["short", "full"],
    sort: [...sortSelect.options].map(o => o.value),
  };
  const unchanged = document.querySelector("details.unchanged");
  const keyed = rows.filter(r => r.dataset.key && (children.get(r.dataset.id) || []).length);
  const collapsedByDefault = r => r.dataset.changed === "false" || r.dataset.collapsedDefault === "true";
  let at = null;
  function viewParams() {
    const p = [];
    for (const k of Object.keys(DEFAULTS)) if (state[k] !== DEFAULTS[k]) p.push(PARAM[k] + "=" + encodeURIComponent(state[k]));
    const open = keyed.filter(r => collapsedByDefault(r) && !r.classList.contains("collapsed"));
    const closed = keyed.filter(r => !collapsedByDefault(r) && r.classList.contains("collapsed"));
    if (open.length) p.push("open=" + open.map(r => encodeURIComponent(r.dataset.key)).join(","));
    if (closed.length) p.push("closed=" + closed.map(r => encodeURIComponent(r.dataset.key)).join(","));
    if (unchanged && unchanged.open) p.push("unchanged=1");
    if (state.q.trim()) p.push("q=" + encodeURIComponent(state.q.trim()));
    if (state.warn) p.push("warn=1");
    if (!allSelected()) p.push("commits=" + boxes.filter(b => b.checked).map(b => encodeURIComponent(b.dataset.commit)).join(","));
    return p;
  }
  function writeHash() {
    const p = viewParams();
    if (at) p.push("at=" + encodeURIComponent(at));
    const hash = p.join("&");
    const url = location.pathname + location.search + (hash ? "#" + hash : "");
    // Compared with the whole href, so a bare trailing "#" left by an emptied hash is removed too.
    if (location.origin + url !== location.href && url !== location.href) history.replaceState(null, "", url);
  }
  function readHash() {
    const params = new Map();
    const raw = location.hash.replace(/^#/, "");
    const decode = v => { try { return decodeURIComponent(v); } catch (e) { return null; } };
    // A bare #<key>, typed by hand, means the same as at=<key>.
    if (raw && !raw.includes("=")) params.set("at", raw);
    else for (const pair of raw.split("&")) {
      const i = pair.indexOf("="); if (i <= 0) continue;
      params.set(pair.slice(0, i), pair.slice(i + 1));
    }
    at = params.has("at") ? decode(params.get("at")) : null;
    for (const k of Object.keys(DEFAULTS)) {
      const v = params.has(PARAM[k]) ? decode(params.get(PARAM[k])) : DEFAULTS[k];
      state[k] = ALLOWED[k].includes(v) ? v : DEFAULTS[k];
    }
    for (const seg of document.querySelectorAll(".seg")) {
      for (const b of seg.children) b.classList.toggle("on", b.dataset.value === state[seg.dataset.control]);
    }
    sortSelect.value = state.sort;
    state.q = params.has("q") ? (decode(params.get("q")) || "") : "";
    state.warn = params.get("warn") === "1";
    searchBox.value = state.q; warnBox.checked = state.warn;
    const keys = name => new Set((params.get(name) || "").split(",").filter(Boolean).map(decode));
    const open = keys("open"), closed = keys("closed");
    for (const r of keyed) {
      const collapsed = open.has(r.dataset.key) ? false : closed.has(r.dataset.key) ? true : collapsedByDefault(r);
      r.classList.toggle("collapsed", collapsed);
    }
    if (unchanged) unchanged.open = params.get("unchanged") === "1";
    if (params.has("commits")) {
      const wanted = new Set(params.get("commits").split(",").map(decode).filter(c => commitIndex.has(c)));
      // A list naming no commit of this report is ignored rather than emptying the page.
      boxes.forEach(b => b.checked = wanted.size === 0 || wanted.has(b.dataset.commit));
    } else {
      boxes.forEach(b => b.checked = true);
    }
  }
  const searchBox = document.querySelector("[data-control=search]");
  const warnBox = document.querySelector("[data-control=warnings]");
  searchBox.addEventListener("input", () => { state.q = searchBox.value; render(); });
  warnBox.addEventListener("change", () => { state.warn = warnBox.checked; render(); });
  // {{EXTRAS}}
  const targetOf = key => [...document.querySelectorAll("[data-key]")].find(e => e.dataset.key === key);
  function goTo(key) {
    const target = key && targetOf(key);
    if (!target) return;
    if (unchanged && unchanged.contains(target) && target !== unchanged) unchanged.open = true;
    if (target.tagName === "TR") {
      for (let p = byId.get(target.dataset.parent); p; p = byId.get(p.dataset.parent)) p.classList.remove("collapsed");
      render();
    }
    const shown = target.tagName === "DETAILS" ? target.querySelector("summary") : target;
    shown.scrollIntoView({ block: "center" });
    shown.classList.remove("flash"); void shown.offsetWidth; shown.classList.add("flash");
    setTimeout(() => shown.classList.remove("flash"), 1600);
  }
  document.addEventListener("click", e => {
    const button = e.target.closest(".anchor"); if (!button) return;
    e.preventDefault(); e.stopPropagation();
    const p = viewParams(); p.push("at=" + encodeURIComponent(button.dataset.anchor));
    navigator.clipboard?.writeText(location.href.replace(/#.*$/, "") + "#" + p.join("&"));
    button.classList.add("copied"); setTimeout(() => button.classList.remove("copied"), 1000);
  }, true);
  window.addEventListener("hashchange", () => { readHash(); recompute(); render(); goTo(at); });
  if (unchanged) unchanged.addEventListener("toggle", writeHash);
  const copyLink = document.querySelector("[data-action=copy-link]");
  copyLink.addEventListener("click", () => {
    navigator.clipboard?.writeText(location.href);
    const old = copyLink.textContent; copyLink.textContent = "copied"; setTimeout(() => copyLink.textContent = old, 1000);
  });
  readHash();
  // All commits selected means the panel has nothing to say yet; a link with commits= opens it.
  const commitsPanel = document.querySelector("details.commits");
  if (commitsPanel) commitsPanel.open = !allSelected();
  recompute();
  render();
  goTo(at);
})();
"""
