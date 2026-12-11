package me.tbsten.katachi.diff.internal

// The rows of the report's table: one per changed group, role and file, and the groups of the files no role owns.
internal class DiffHtmlRows(private val model: DiffReportModel) {
    private val html = StringBuilder()

    fun render(): String {
        model.nodes.filter { it.changed }.forEachIndexed { index, node -> node(node, null, 0, index) }
        val order = model.nodes.size
        looseGroup(
            kind = "unassigned", changes = model.unassigned, order = order, label = WARNING_ICON + "No role",
            note = noRoleWarning(model.unassigned.size), key = "no-role", anchorName = "the files in no role", folded = false,
        )
        looseGroup(
            kind = "baselined", changes = model.baselined, order = order + 1, label = "No role, held back by the baseline",
            note = baselinedNote(model.baselined.size), key = "baselined", anchorName = "the files the baseline holds back", folded = true,
        )
        looseGroup(
            kind = "removed", changes = model.removed, order = order + 2, label = "No role, deleted",
            note = removedNote(model.removed.size), key = "no-role-deleted", anchorName = "the deleted files in no role", folded = true,
        )
        looseGroup(
            kind = "ignored", changes = model.ignored, order = order + 3, label = "Ignored",
            note = ignoredNote(model.ignored.size), key = "ignored", anchorName = "the ignored files", folded = true,
        )
        return html.toString()
    }

    private var nextId = 0
    private fun row(
        kind: String,
        parent: Int?,
        depth: Int,
        order: Int,
        added: Int,
        deleted: Int,
        weighted: Double,
        cells: String,
        extra: String = "",
    ): Int {
        val id = nextId++
        html.append(
            """<tr id="r$id" class="$kind" data-id="$id" data-parent="${parent ?: ""}" data-depth="$depth" """ +
                """data-order="$order" data-added="$added" data-deleted="$deleted" data-weighted="$weighted"$extra>""",
        )
        html.append(cells)
        html.appendLine("</tr>")
        return id
    }

    private fun nameCell(depth: Int, toggle: Boolean, label: String, sub: String?, anchor: String, anchorName: String): String =
        """<td class="name" style="--depth:$depth">""" +
            (if (toggle) """<button class="toggle" aria-label="toggle"></button>""" else """<span class="leaf"></span>""") +
            """<span class="label">$label</span>""" +
            (sub?.let { """<span class="sub">${it.escapeHtml()}</span>""" } ?: "") +
            anchorButton(anchor, anchorName) +
            "</td>"

    private fun statCells(): String = """<td class="heat"><span class="bar"></span></td><td class="lines"></td><td class="links"></td>"""

    // Every changed file gets a row, so a narrower commit selection can bring one past maxFiles into view;
    // the ones maxFiles leaves out start "limited" and the script re-ranks them on every selection.
    private fun fileRow(parent: Int?, depth: Int, order: Int, change: FileChange, shortPath: String, weight: Double, kind: String = "file") {
        val limited = if (change in model.shown) "" else " limited"
        val status = """ <span class="status ${change.status.name.lowercase()}">${change.status.label}</span>"""
        val github = model.range.githubUrl(change.path)
            ?.let { """<a href="${it.escapeHtml()}" class="copy" target="_blank" rel="noopener">GitHub ↗</a>""" } ?: ""
        val command = model.range.gitDiffCommand(change).escapeHtml()
        row(
            kind = kind + limited,
            parent = parent,
            depth = depth,
            order = order,
            added = change.added,
            deleted = change.deleted,
            weighted = change.total * weight,
            cells = """<td class="name" style="--depth:$depth"><span class="leaf"></span>""" +
                """<code class="path" data-full="${change.path.escapeHtml()}" data-short="${shortPath.escapeHtml()}">""" +
                "${shortPath.escapeHtml()}</code>$status" + anchorButton("file:${change.path}", change.path) + "</td>" +
                """<td class="heat"><span class="bar"></span></td><td class="lines"></td>""" +
                """<td class="links">$github<button class="copy" data-command="$command" title="$command">git diff</button></td>""",
            extra = """ data-binary="${change.binary}" data-key="${"file:${change.path}".escapeHtml()}"""",
        )
    }

    // Stands for the files maxFiles left out; the script keeps it last whatever the sort.
    private fun moreRow(parent: Int, depth: Int, hidden: Int) {
        val label = if (hidden == 1) "…and 1 more file" else "…and $hidden more files"
        row(
            kind = if (hidden > 0) "file more" else "file more filtered",
            parent = parent,
            depth = depth,
            order = Int.MAX_VALUE,
            added = 0,
            deleted = 0,
            weighted = 0.0,
            cells = """<td class="name" style="--depth:$depth"><span class="leaf"></span>""" +
                """<span class="label">$label</span></td>""" +
                """<td class="heat"><span class="bar"></span></td><td class="lines"></td><td class="links"></td>""",
        )
    }

    private fun node(node: DiffNode, parent: Int?, depth: Int, order: Int) {
        val kind = if (node is DiffNode.GroupNode) "group" else "role"
        val weight = (node as? DiffNode.RoleNode)?.weight
        val weightLabel = weight?.takeIf { it != 1.0 }?.let { """ <span class="weight">×${formatWeight(it)}</span>""" } ?: ""
        val id = row(
            kind = kind,
            parent = parent,
            depth = depth,
            order = order,
            added = node.added,
            deleted = node.deleted,
            weighted = node.score,
            cells = nameCell(
                depth = depth,
                toggle = node is DiffNode.GroupNode || node.changed,
                label = node.name.escapeHtml() + weightLabel,
                sub = files(node.fileCount),
                anchor = node.qualifiedName,
                anchorName = node.qualifiedName,
            ) + statCells(),
            // A stable key, so a shared link keeps pointing at the same row after the report is made again.
            extra = """ data-changed="${node.changed}" data-files="${node.fileCount}" data-key="${node.qualifiedName.escapeHtml()}"""" +
                ((node as? DiffNode.RoleNode)?.let { """ data-weight="${it.weight}"""" } ?: ""),
        )
        when (node) {
            is DiffNode.GroupNode -> node.children.filter { it.changed }.forEachIndexed { index, child -> node(child, id, depth + 1, index) }
            is DiffNode.RoleNode -> {
                node.files.forEachIndexed { index, file ->
                    fileRow(id, depth + 1, index, file.change, file.shortPath, node.weight)
                }
                moreRow(id, depth + 1, hidden = node.files.count { it.change !in model.shown })
            }
        }
    }

    // A group of the files no role owns, below the roles; `kind` is its class, and its file rows' with "-file".
    // Folded unless the architecture test fails on its files: the others are listed only so no changed file goes missing.
    private fun looseGroup(kind: String, changes: List<FileChange>, order: Int, label: String, note: String, key: String, anchorName: String, folded: Boolean) {
        if (changes.isEmpty()) return
        val foldedByDefault = if (folded) """ data-collapsed-default="true"""" else ""
        val id = row(
            kind = "group $kind",
            parent = null,
            depth = 0,
            order = order,
            added = changes.sumOf { it.added },
            deleted = changes.sumOf { it.deleted },
            weighted = 0.0,
            cells = nameCell(0, toggle = true, label = label, sub = note, anchor = key, anchorName = anchorName) +
                """<td class="heat"><span class="not-weighted">not weighted</span><span class="bar"></span></td>""" +
                """<td class="lines"></td><td class="links"></td>""",
            extra = """ data-changed="true"$foldedByDefault data-files="${changes.size}" data-key="$key"""",
        )
        changes.forEachIndexed { index, change -> fileRow(id, 1, index, change, change.path, 0.0, kind = "file $kind-file") }
        moreRow(id, 1, hidden = changes.count { it !in model.shown })
    }

}
