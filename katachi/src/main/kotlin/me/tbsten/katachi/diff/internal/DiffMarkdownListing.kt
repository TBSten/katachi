package me.tbsten.katachi.diff.internal

// Files no layout { } allows are changes no role owns: keep them in view rather than folded away.
internal fun filesInNoRole(model: DiffReportModel, names: MarkdownFileNames): String = buildString {
    appendLine("# Files in no role: ${model.range.label}")
    appendLine()
    listingPreamble(model, names)
    noRoleAlert(model.unassigned.size)
    appendLine("<details open><summary><b>No role</b> ${files(model.unassigned.size)}</summary>")
    appendLine()
    val shown = model.unassigned.filter { it in model.shown }
    fileTable(shown.map { fileRow(it.path, it, model.range) }, hidden = model.unassigned.size - shown.size)
    appendLine("</details>")
}

private fun StringBuilder.listingPreamble(model: DiffReportModel, names: MarkdownFileNames) {
    appendLine("Back to the [summary](${names.summary}).")
    appendLine()
    if (model.hiddenCount > 0) {
        appendLine(
            "Showing ${model.shown.size} of ${model.changes.size} files across the file listings " +
                "(maxFiles=${model.maxFiles}). Raise maxFiles to see all.",
        )
        appendLine()
    }
    if (showsGitDiffCommand(model.range)) {
        appendLine("_Run the `git diff` commands from the repository root._")
        appendLine()
    }
}

private fun StringBuilder.fileTable(rows: List<String>, hidden: Int) {
    if (rows.isNotEmpty()) {
        appendLine("| File | Diff&nbsp;lines | How to see |")
        appendLine("|---|---:|---|")
        for (row in rows) appendLine(row)
        appendLine()
    }
    if (hidden > 0) {
        appendLine("…and ${if (hidden == 1) "1 more file" else "$hidden more files"}")
        appendLine()
    }
}

private fun fileRow(display: String, change: FileChange, range: DiffRange): String {
    val lines = if (change.binary) "binary" else diffLines(change.added, change.deleted)
    val links = listOfNotNull(
        range.githubUrl(change.path)?.let { "[GitHub]($it)" },
        cellCode(range.gitDiffCommand(change)).takeIf { showsGitDiffCommand(range) },
    ).joinToString(" ")
    val status = statusNote(change)
    return "| ${cellCode(display)}$status | $lines | $links |"
}

// A table cell ends at the first `|` even inside a code span, and a backtick in a file name would end a
// single backtick span early, so both are escaped the way GitHub's tables expect.
internal fun cellCode(text: String): String {
    val escaped = text.replace("|", "\\|").replace('\r', ' ').replace('\n', ' ')
    val fence = "`".repeat((Regex("`+").findAll(escaped).maxOfOrNull { it.value.length } ?: 0) + 1)
    // A code span drops one space at each end when the text both starts and ends with one, so such a name
    // gets a space of padding too, or it would show without its own spaces.
    val spacedBothEnds = escaped.startsWith(" ") && escaped.endsWith(" ") && escaped.isNotBlank()
    val pad = if (escaped.startsWith("`") || escaped.endsWith("`") || spacedBothEnds) " " else ""
    return "$fence$pad$escaped$pad$fence"
}

/** `_(renamed from `old/path`)_` for a rename, so a reader of the comment alone sees where it came from. */
internal fun statusNote(change: FileChange): String = when {
    change.status == ChangeStatus.Modified -> ""
    change.previousPath != null -> " _(${change.status.label} from ${cellCode(change.previousPath)})_"
    else -> " _(${change.status.label})_"
}
