package me.tbsten.katachi.diff.internal

private val ROWS_AND_COMMITS_SCRIPT: String = """
(() => {
  const state = { lines: "total", score: "weighted", path: "short", sort: "definition", q: "", warn: false };
  const onRecompute = [];
  const tbody = document.querySelector("tbody");
  const rows = [...tbody.querySelectorAll("tr")];
  const byId = new Map(rows.map(r => [r.dataset.id, r]));
  const children = new Map();
  for (const r of rows) {
    const p = r.dataset.parent;
    if (!children.has(p)) children.set(p, []);
    children.get(p).push(r);
  }
  for (const r of rows) {
    const hasKids = (children.get(r.dataset.id) || []).length > 0;
    if (r.dataset.changed === "false" || r.dataset.collapsedDefault === "true") r.classList.add("collapsed");
    if (!hasKids) { const t = r.querySelector(".toggle"); if (t) t.style.visibility = "hidden"; }
  }
  // The groups below the roles hold files no role owns, so no weight applies to them or their files.
  const LOOSE = ["unassigned", "baselined", "removed", "ignored"];
  const isRoleless = r => LOOSE.some(kind => r.classList.contains(kind));
  const value = r => state.score === "weighted" && !isRoleless(r) && !isRolelessFile(r)
    ? Number(r.dataset.weighted) : Number(r.dataset.added) + Number(r.dataset.deleted);
  const isRolelessFile = r => { const p = byId.get(r.dataset.parent); return p && isRoleless(p); };
  // Three amber stops read from the theme: a low ratio is the pale one, the hottest row the deepest.
  const css = getComputedStyle(document.documentElement);
  const rgb = name => { const h = css.getPropertyValue(name).trim().replace("#", "");
    return [0, 2, 4].map(i => parseInt(h.slice(i, i + 2), 16)); };
  const stops = [rgb("--heat-low"), rgb("--heat-mid"), rgb("--heat-high")];
  const heatColor = ratio => {
    const t = Math.min(1, Math.max(0, ratio)) * 2, i = Math.min(1, Math.floor(t)), f = t - i;
    const c = stops[i].map((v, k) => Math.round(v + (stops[i + 1][k] - v) * f));
    return "rgb(" + c.join(", ") + ")";
  };
  // Commits: the page re-adds the report for the commits that are checked. With every commit checked
  // the numbers are the net diff the report was made from; with some, they are summed per commit.
  const data = JSON.parse(document.getElementById("diff-data").textContent);
  const boxes = [...document.querySelectorAll("input[data-commit]")];
  const maxFiles = Number(document.querySelector("table").dataset.maxFiles) || 0;
  const fullImportance = Number(document.querySelector("table").dataset.fullImportance);
  const fileRows = rows.filter(r => r.classList.contains("file") && !r.classList.contains("more"));
  const statusOf = r => r.querySelector(".status");
  const net = new Map(fileRows.map(r => [r, { added: r.dataset.added, deleted: r.dataset.deleted, binary: r.dataset.binary,
    status: statusOf(r) ? statusOf(r).className : "", label: statusOf(r) ? statusOf(r).textContent : "" }]));
  const commitIndex = new Map(data.commits.map((c, i) => [c.short, i]));
  const STATUS = { A: "added", M: "modified", D: "deleted", R: "renamed", U: "untracked" };
  const pathOf = r => r.dataset.key.slice("file:".length);
  const roleWeight = r => { const p = byId.get(r.dataset.parent); return p && p.dataset.weight ? Number(p.dataset.weight) : 0; };
  const files = n => n === 1 ? "1 file" : n + " files";
  const selected = () => boxes.filter(b => b.checked).map(b => commitIndex.get(b.dataset.commit));
  const allSelected = () => boxes.every(b => b.checked);
  const isIn = r => !r.classList.contains("filtered");
  function recompute() {
    const all = allSelected(), sel = new Set(selected());
    for (const r of fileRows) {
      let a = 0, d = 0, bin = false, status = null, touched = all;
      if (all) {
        const n = net.get(r); a = Number(n.added); d = Number(n.deleted); bin = n.binary === "true";
      } else {
        const letters = [];
        for (const [i, ad, de, b, st] of (data.files[pathOf(r)] || [])) {
          if (!sel.has(i)) continue;
          a += ad; d += de; bin = bin || b === 1; letters.push(st);
        }
        touched = letters.length > 0;
        status = !touched ? null : letters[0] === "A" || letters[0] === "U" ? letters[0]
          : letters[letters.length - 1] === "D" ? "D" : letters.includes("R") ? "R" : "M";
      }
      r.dataset.added = a; r.dataset.deleted = d; r.dataset.binary = String(bin);
      r.dataset.weighted = (a + d) * roleWeight(r);
      r.classList.toggle("filtered", !touched);
      const badge = statusOf(r);
      if (badge) {
        if (all) { badge.className = net.get(r).status; badge.textContent = net.get(r).label; }
        else if (status) { badge.className = "status " + STATUS[status]; badge.textContent = STATUS[status]; }
      }
    }
    // maxFiles keeps the heaviest files of the selection, each path once, then by path.
    const best = new Map();
    for (const r of fileRows.filter(isIn)) {
      const score = isRolelessFile(r) ? Number(r.dataset.added) + Number(r.dataset.deleted) : Number(r.dataset.weighted);
      best.set(pathOf(r), Math.max(best.get(pathOf(r)) ?? -1, score));
    }
    const ranked = [...best.entries()].sort((x, y) => y[1] - x[1] || (x[0] < y[0] ? -1 : 1)).map(e => e[0]);
    const kept = new Set(maxFiles > 0 ? ranked.slice(0, maxFiles) : ranked);
    for (const r of fileRows) r.classList.toggle("limited", isIn(r) && !kept.has(pathOf(r)));
    // Roles and the groups of files no role owns from their files, then groups from their children.
    const kids = r => children.get(r.dataset.id) || [];
    const aggregate = r => {
      let a = 0, d = 0, w = 0, n = 0;
      if (r.classList.contains("role") || isRoleless(r)) {
        let limited = 0;
        for (const f of kids(r)) {
          if (f.classList.contains("more") || !isIn(f)) continue;
          a += Number(f.dataset.added); d += Number(f.dataset.deleted); w += Number(f.dataset.weighted); n++;
          if (f.classList.contains("limited")) limited++;
        }
        const more = kids(r).find(f => f.classList.contains("more"));
        if (more) {
          more.classList.toggle("filtered", limited === 0);
          more.querySelector(".label").textContent = "…and " + (limited === 1 ? "1 more file" : limited + " more files");
        }
      } else {
        for (const c of kids(r)) { aggregate(c); if (!isIn(c)) continue; a += Number(c.dataset.added); d += Number(c.dataset.deleted); w += Number(c.dataset.weighted); n += Number(c.dataset.files); }
      }
      r.dataset.added = a; r.dataset.deleted = d; r.dataset.weighted = w; r.dataset.files = n;
      r.classList.toggle("filtered", n === 0);
      const sub = r.querySelector(".sub");
      const them = n === 1 ? "it" : "them";
      if (sub) sub.textContent = r.classList.contains("unassigned")
        ? files(n) + " no layout { } allows. The architecture test will fail on " + them + "."
        : r.classList.contains("baselined")
        ? files(n) + " no layout { } allows, held back by the baseline. The architecture test does not fail on " + them + "."
        : r.classList.contains("removed")
        ? files(n) + " no layout { } allows, deleted by this change. The architecture test does not look at " + them + " any more."
        : r.classList.contains("ignored")
        ? files(n) + " under ignore(). The architecture test does not look at " + them + "." : files(n);
    };
    for (const r of children.get("") || []) aggregate(r);
    // The stats count each path once.
    const seen = new Map();
    for (const r of fileRows.filter(isIn)) seen.set(pathOf(r), r);
    let added = 0, deleted = 0;
    for (const r of seen.values()) { added += Number(r.dataset.added); deleted += Number(r.dataset.deleted); }
    const stat = name => document.querySelector('[data-stat="' + name + '"]');
    stat("files").textContent = seen.size;
    stat("added").textContent = "+" + added; stat("deleted").textContent = "-" + deleted;
    const changedRoles = new Set(rows.filter(r => r.classList.contains("role") && isIn(r)).map(r => r.dataset.key));
    stat("touched").textContent = changedRoles.size;
    const looseStat = (kind, name) => {
      const n = new Set(fileRows.filter(r => isIn(r) && r.classList.contains(kind + "-file")).map(pathOf)).size;
      stat(name).textContent = n; stat(name + "-noun").textContent = n === 1 ? "file" : "files";
      stat(name).closest(".stats > div").hidden = n === 0;
    };
    looseStat("unassigned", "no-role"); looseStat("baselined", "baselined"); looseStat("removed", "no-role-deleted"); looseStat("ignored", "ignored");
    stat("limit").hidden = kept.size >= seen.size;
    stat("shown").textContent = kept.size; stat("limit-total").textContent = seen.size;
    const scope = stat("scope");
    if (scope) { scope.hidden = all; scope.textContent = " · " + sel.size + " of " + boxes.length + " commits"; }
    const selCount = stat("selected"); if (selCount) selCount.textContent = sel.size;
    onRecompute.forEach(f => f());
    const approx = document.querySelector(".commits .approx");
    if (approx) approx.hidden = all || sel.size < 2;
    // The Unchanged tree shows every role the selection leaves untouched.
    const grid = document.querySelector(".unchanged-grid");
    if (grid) {
      const roleKeys = [...grid.querySelectorAll("li[data-key]")].filter(li => !li.querySelector("b")).map(li => li.dataset.key)
        .concat([...grid.querySelectorAll("[data-column]")].filter(c => !c.querySelector("ul")).map(c => c.dataset.column));
      const untouched = roleKeys.filter(k => !changedRoles.has(k));
      const holds = key => untouched.some(k => k === key || k.startsWith(key + "."));
      for (const li of grid.querySelectorAll("li[data-key]")) li.classList.toggle("changed", !holds(li.dataset.key));
      for (const c of grid.querySelectorAll("[data-column]")) c.classList.toggle("changed", !holds(c.dataset.column));
      stat("unchanged").textContent = untouched.length === 1 ? "1 role" : untouched.length + " roles";
      grid.closest("details").hidden = untouched.length === 0;
    }
  }
  let lastBox = null;
  for (const box of boxes) {
    box.addEventListener("click", e => {
      if (e.shiftKey && lastBox) {
        const [from, to] = [boxes.indexOf(lastBox), boxes.indexOf(box)].sort((x, y) => x - y);
        for (let i = from; i <= to; i++) boxes[i].checked = box.checked;
      }
      lastBox = box;
    });
    box.addEventListener("change", () => { recompute(); render(); });
  }
"""

// The page's script: sorting, folding, the view menu, the URL state and the anchors. It is one function, written in
// three parts: the rows and the commit list (here), the highlight and render (DiffHtmlRenderScript.kt), and the view
// menu and URL state (DiffHtmlViewScript.kt).
internal val DIFF_HTML_SCRIPT: String =
    ROWS_AND_COMMITS_SCRIPT + RENDER_SCRIPT.removePrefix("\n") + VIEW_SCRIPT.removePrefix("\n")
