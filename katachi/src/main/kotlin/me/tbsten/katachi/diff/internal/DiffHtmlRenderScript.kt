package me.tbsten.katachi.diff.internal

// The middle of the page's script (see DiffHtmlScript.kt): highlighting the rows and commits that go together, and render().
internal val RENDER_SCRIPT: String = """
  // Cross-highlight: a row lights up the commits that touched it, a commit the rows it touched. Only a
  // class is toggled, nothing is laid out again.
  const touchedBy = new Map();
  const commitsOf = r => {
    if (touchedBy.has(r)) return touchedBy.get(r);
    const set = new Set();
    if (r.classList.contains("file") && !r.classList.contains("more")) {
      for (const [i] of (data.files[pathOf(r)] || [])) set.add(i);
    } else {
      for (const c of children.get(r.dataset.id) || []) for (const i of commitsOf(c)) set.add(i);
    }
    touchedBy.set(r, set);
    return set;
  };
  const commitItem = i => boxes.find(b => commitIndex.get(b.dataset.commit) === i)?.closest("li");
  const clearLinked = () => document.querySelectorAll(".linked").forEach(e => e.classList.remove("linked"));
  const lightRow = e => {
    const r = e.target.closest("tr"); if (!r || r.classList.contains("more")) return;
    clearLinked();
    for (const i of commitsOf(r)) commitItem(i)?.classList.add("linked");
  };
  tbody.addEventListener("mouseover", lightRow);
  tbody.addEventListener("focusin", lightRow);
  tbody.addEventListener("mouseleave", clearLinked);
  tbody.addEventListener("focusout", clearLinked);
  const commitList = document.querySelector("details.commits ul");
  if (commitList) {
    const lightCommit = e => {
      const box = e.target.closest("li")?.querySelector("input[data-commit]"); if (!box) return;
      clearLinked();
      const i = commitIndex.get(box.dataset.commit);
      for (const r of rows) if (!r.classList.contains("more") && commitsOf(r).has(i)) r.classList.add("linked");
    };
    commitList.addEventListener("mouseover", lightCommit);
    commitList.addEventListener("focusin", lightCommit);
    commitList.addEventListener("mouseleave", clearLinked);
    commitList.addEventListener("focusout", clearLinked);
  }
  const setAll = checked => { boxes.forEach(b => b.checked = checked); recompute(); render(); };
  document.querySelector("[data-action=all-commits]")?.addEventListener("click", e => { e.preventDefault(); setAll(true); });
  document.querySelector("[data-action=no-commits]")?.addEventListener("click", e => { e.preventDefault(); setAll(false); });
  function render() {
    for (const r of rows) {
      if (r.classList.contains("more")) continue;
      const v = value(r);
      const bar = r.querySelector(".bar");
      const ratio = Math.min(1, v / fullImportance);
      bar.style.width = v > 0 ? "max(6px, " + ratio * 100 + "%)" : "0";
      bar.style.background = heatColor(ratio);
      const a = Number(r.dataset.added), d = Number(r.dataset.deleted);
      r.querySelector(".lines").innerHTML = r.dataset.binary === "true" ? "binary"
        : state.lines === "total" ? String(a + d)
        : '<span class="add">+' + a + '</span> <span class="del">-' + d + "</span>";
      const path = r.querySelector("code.path");
      if (path) path.textContent = state.path === "short" ? path.dataset.short : path.dataset.full;
    }
    const compare = {
      "definition": (x, y) => x.dataset.order - y.dataset.order,
      "definition-desc": (x, y) => y.dataset.order - x.dataset.order,
      "lines-desc": (x, y) => value(y) - value(x) || x.dataset.order - y.dataset.order,
      "lines-asc": (x, y) => value(x) - value(y) || x.dataset.order - y.dataset.order,
    }[state.sort];
    // "…and N more" stays under its siblings, then the groups of files no role owns under every group, in LOOSE's order, whatever the sort.
    const isMore = r => r.classList.contains("more") ? 1 : 0;
    const isNoRole = r => LOOSE.findIndex(kind => r.classList.contains(kind)) + 1;
    const orderedCompare = (x, y) => isMore(x) - isMore(y) || isNoRole(x) - isNoRole(y) || compare(x, y);
    // Search and "warnings only": a row stays when it, a row above it or a row below it matches, and the
    // folding is set aside while a filter is on so that a match is never hidden in a closed group.
    const q = state.q.trim().toLowerCase();
    const filtering = q !== "" || state.warn;
    const textOf = r => ((r.dataset.key || "") + " " + (r.querySelector(".label")?.textContent || "")).toLowerCase();
    const isWarn = r => r.classList.contains("unassigned") || r.classList.contains("unassigned-file");
    const selfMatch = r => !r.classList.contains("more") && (q === "" || textOf(r).includes(q)) && (!state.warn || isWarn(r));
    const memo = new Map();
    const below = r => {
      if (!memo.has(r)) memo.set(r, selfMatch(r) || (children.get(r.dataset.id) || []).some(below));
      return memo.get(r);
    };
    const ordered = [];
    const walk = (parent, visible, matchedAbove) => {
      for (const r of [...(children.get(parent) || [])].sort(orderedCompare)) {
        const passes = !filtering || matchedAbove || below(r);
        const show = visible && passes && !r.classList.contains("filtered") && !r.classList.contains("limited");
        r.classList.toggle("hidden", !show);
        ordered.push(r);
        walk(r.dataset.id, show && (filtering || !r.classList.contains("collapsed")), matchedAbove || (filtering && selfMatch(r)));
      }
    };
    walk("", true, false);
    // The Unchanged tree follows the same search; "warnings only" empties it, as no unchanged role warns.
    const grid = document.querySelector(".unchanged-grid");
    if (grid) {
      const hit = key => q === "" || key.toLowerCase().includes(q);
      const keyOf = e => e.dataset.key || e.dataset.column;
      const items = [...grid.querySelectorAll("li[data-key]")].concat([...grid.querySelectorAll("[data-column]")]);
      for (const e of items) {
        const k = keyOf(e);
        const related = items.some(o => { const ok = keyOf(o); return hit(ok) && (ok === k || ok.startsWith(k + ".") || k.startsWith(ok + ".")); });
        e.classList.toggle("nomatch", state.warn || !related);
      }
    }
    tbody.append(...ordered);
    writeHash();
  }
  tbody.addEventListener("click", e => {
    const copy = e.target.closest(".copy");
    if (copy) {
      navigator.clipboard?.writeText(copy.dataset.command);
      const old = copy.textContent; copy.textContent = "copied"; setTimeout(() => copy.textContent = old, 1000);
      return;
    }
    if (e.target.closest("a")) return;
    const row = e.target.closest("tr");
    if (row && (children.get(row.dataset.id) || []).length) { row.classList.toggle("collapsed"); render(); }
  });
  for (const seg of document.querySelectorAll(".seg")) {
    seg.addEventListener("click", e => {
      const b = e.target.closest("button"); if (!b) return;
      for (const x of seg.children) x.classList.toggle("on", x === b);
      state[seg.dataset.control] = b.dataset.value; render();
    });
  }
  document.querySelector("[data-control=sort]").addEventListener("change", e => { state.sort = e.target.value; render(); });
  document.querySelector("[data-action=expand]").addEventListener("click", () => { rows.forEach(r => r.classList.remove("collapsed")); render(); });
  document.querySelector("[data-action=collapse]").addEventListener("click", () => {
    rows.forEach(r => { if ((children.get(r.dataset.id) || []).length) r.classList.add("collapsed"); }); render();
  });
"""
