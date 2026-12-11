package me.tbsten.katachi.diff.internal

// One self-contained file: the report is opened from disk or attached to CI, where nothing else can be fetched.
internal fun renderDiffHtml(model: DiffReportModel, history: CommitHistory): String {
    val rows = DiffHtmlRows(model).render()
    val touched = model.nodes.sumOf { node -> node.roles().count { it.changed } }
    val roleCount = model.nodes.sumOf { it.roles().size }
    return fillPlaceholders(
        HTML_TEMPLATE,
        mapOf(
            "STYLE" to DIFF_HTML_STYLE,
            "SCRIPT" to DIFF_HTML_SCRIPT,
            "TITLE" to "Architecture diff: ${model.range.label}".escapeHtml(),
            "HEADING" to heading(model.range),
            "SUMMARY_ANCHOR" to anchorButton("summary", "the summary"),
            "GENERATED" to generatedAt(),
            "FILES" to model.changes.size.toString(),
            "MAX_FILES" to model.maxFiles.toString(),
            "FULL_IMPORTANCE" to model.fullImportanceLines.toString(),
            "ADDED" to model.added.toString(),
            "DELETED" to model.deleted.toString(),
            "TOUCHED" to """<span data-stat="touched">$touched</span> <span class="of">of $roleCount</span>""",
            "UNASSIGNED" to looseStat("warn-stat", "no-role", model.unassigned.size, "in no role"),
            "BASELINED" to looseStat("baselined-stat", "baselined", model.baselined.size, "held back by the baseline"),
            "REMOVED" to looseStat("removed-stat", "no-role-deleted", model.removed.size, "in no role deleted"),
            "IGNORED" to looseStat("ignored-stat", "ignored", model.ignored.size, "ignored"),
            "LIMIT" to """<p class="limit" data-stat="limit"${if (model.hiddenCount == 0) " hidden" else ""}>""" +
                """Showing <span data-stat="shown">${model.shown.size}</span> of <span data-stat="limit-total">""" +
                """${model.changes.size}</span> files (maxFiles=${model.maxFiles}). Raise maxFiles to see all.</p>""",
            "UNCHANGED" to unchangedSection(model),
            "ROWS" to rows,
            "COMMITS" to commitsSection(history),
            "DATA" to commitHistoryJson(history),
        ),
    )
}

// One pass over the template, so what goes in for one placeholder is never read for another: file names,
// refs and commit subjects are the change author's text, and one spelling a placeholder must stay text.
private fun fillPlaceholders(template: String, values: Map<String, String>): String =
    PLACEHOLDER.replace(template) { match -> values[match.groupValues[1]] ?: match.value }

private val PLACEHOLDER: Regex = Regex("""\{\{([A-Z_]+)\}\}""")

// A header figure for a group of files no role owns; hidden while it counts none, as the script keeps it.
private fun looseStat(cssClass: String, stat: String, count: Int, caption: String): String =
    """<div class="$cssClass"${if (count == 0) " hidden" else ""}><span class="num" data-stat="$stat">""" +
        """$count</span><span class="cap"><span data-stat="$stat-noun">""" +
        """${if (count == 1) "file" else "files"}</span> $caption</span></div>"""

// Every role appears once: a changed one in the table, down to its files; an unchanged one here,
// under its groups, so this tree's leaves are always roles. Folded: it is what the change did not touch.
// Every role appears once: a changed one in the table, down to its files; an unchanged one here,
// under its groups, so this tree's leaves are always roles. Changed roles are here too, hidden, so the
// script can show one that a narrower commit selection leaves untouched.
private fun unchangedSection(model: DiffReportModel): String {
    val count = model.nodes.sumOf { node -> node.roles().count { !it.changed } }
    if (model.nodes.isEmpty()) return ""
    fun changedClass(node: DiffNode) = if (node.roles().none { !it.changed }) """ class="changed"""" else ""
    fun items(node: DiffNode, depth: Int): String {
        if (node.roles().isEmpty()) return ""
        val indent = if (depth > 0) """ style="padding-left: ${depth * 18}px"""" else ""
        val key = node.qualifiedName.escapeHtml()
        return when (node) {
            is DiffNode.RoleNode -> """<li$indent${changedClass(node)} data-key="$key">└ ${node.name.escapeHtml()}</li>"""
            is DiffNode.GroupNode -> """<li$indent${changedClass(node)} data-key="$key">└ <b>${node.name.escapeHtml()}</b></li>""" +
                node.children.joinToString("") { items(it, depth + 1) }
        }
    }
    // One column per top-level group; a role outside any group gets a column of its own name.
    val columns = model.nodes.filter { it.roles().isNotEmpty() }.joinToString("") { node ->
        val list = when (node) {
            is DiffNode.GroupNode -> node.children.joinToString("") { items(it, 0) }
            is DiffNode.RoleNode -> ""
        }
        """<div${changedClass(node)} data-column="${node.qualifiedName.escapeHtml()}"><div class="group-name" data-key="${node.qualifiedName.escapeHtml()}">""" +
            "${node.name.escapeHtml()}</div>" + (if (list.isEmpty()) "" else "<ul>$list</ul>") + "</div>"
    }
    val label = if (count == 1) "1 role" else "$count roles"
    return """<details class="unchanged" data-key="unchanged"${if (count == 0) " hidden" else ""}>""" +
        """<summary><span class="chev" aria-hidden="true"></span>""" +
        """<span class="title">Unchanged</span><span class="count" data-stat="unchanged">$label</span>""" +
        anchorButton("unchanged", "the unchanged roles") + "</summary>" +
        """<div class="unchanged-grid">$columns</div></details>"""
}

// The commits of the range with a checkbox each; the script re-adds the report for the ones checked.
private fun commitsSection(history: CommitHistory): String {
    val commits = history.commits
    if (commits.isEmpty()) return ""
    val rows = commits.joinToString("") { commit ->
        val label = if (commit.sha == WORKING_TREE) "working tree" else commit.short
        """<li><label><input type="checkbox" data-commit="${commit.short.escapeHtml()}" checked>""" +
            """<code>${label.escapeHtml()}</code><span class="subject">${commit.subject.escapeHtml()}</span>""" +
            """<span class="author">${commit.author.escapeHtml()}</span><span class="date">${commit.date.take(10).escapeHtml()}</span>""" +
            "</label></li>"
    }
    val omitted = if (history.omitted > 0) {
        """<p class="omitted">${history.omitted} older commits are left out: only the newest $MAX_COMMITS are listed.</p>"""
    } else {
        ""
    }
    // Starts closed: the script opens it only when the page loads with a narrower selection than "all".
    return """<details class="commits"><summary><span class="chev" aria-hidden="true"></span>""" +
        """<span class="title">Commits</span><span class="count"><span data-stat="selected">${commits.size}</span> of ${commits.size} selected</span>""" +
        """<span class="commit-actions"><button type="button" data-action="all-commits">all</button>""" +
        """<button type="button" data-action="no-commits">none</button></span></summary>""" +
        """<p class="approx" hidden>Non-adjacent commits: line counts are summed per commit and may exceed the net diff.</p>""" +
        "$omitted<ul>$rows</ul></details>"
}

// Lucide's link icon: copies a link that opens the report at this row, keeping the rest of the view.
internal fun anchorButton(key: String, name: String): String =
    """<button class="anchor" data-anchor="${key.escapeHtml()}" aria-label="copy link to ${name.escapeHtml()}" """ +
        """title="Copy a link to ${name.escapeHtml()}"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" """ +
        """stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">""" +
        """<path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/>""" +
        """<path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg></button>"""

internal fun files(count: Int): String = if (count == 1) "1 file" else "$count files"

// 10.0 reads as ×10, 0.5 as ×0.5.
internal fun formatWeight(weight: Double): String =
    if (weight == Math.floor(weight) && weight < 1e9) weight.toLong().toString() else weight.toString()

private fun generatedAt(): String =
    java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z"))

private fun heading(range: DiffRange): String {
    val label = range.label.escapeHtml()
    return label.replace("..", """ <span class="dots">..</span> """)
}

// Lucide's triangle-alert: a file no role allows is not just shown, it fails the architecture test.
internal const val WARNING_ICON: String =
    """<svg class="warn" role="img" aria-label="warning" viewBox="0 0 24 24" fill="none" stroke="currentColor" """ +
        """stroke-width="2" stroke-linecap="round" stroke-linejoin="round">""" +
        """<path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"/>""" +
        """<path d="M12 9v4"/><path d="M12 17h.01"/></svg>"""

internal fun noRoleWarning(count: Int): String =
    if (count == 1) {
        "1 file no layout { } allows. The architecture test will fail on it."
    } else {
        "$count files no layout { } allows. The architecture test will fail on them."
    }

internal fun ignoredNote(count: Int): String =
    "${files(count)} under ignore(). The architecture test does not look at ${if (count == 1) "it" else "them"}."

internal fun baselinedNote(count: Int): String =
    "${files(count)} no layout { } allows, held back by the baseline. " +
        "The architecture test does not fail on ${if (count == 1) "it" else "them"}."

internal fun removedNote(count: Int): String =
    "${files(count)} no layout { } allows, deleted by this change. " +
        "The architecture test does not look at ${if (count == 1) "it" else "them"} any more."

internal fun String.escapeHtml(): String =
    replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
