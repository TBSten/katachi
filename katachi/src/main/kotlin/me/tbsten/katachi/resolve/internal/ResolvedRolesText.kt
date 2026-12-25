package me.tbsten.katachi.resolve.internal

import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.internal.STEP
import me.tbsten.katachi.check.internal.movesIntoNonPackageDirectory
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.internal.displayExistingPath
import me.tbsten.katachi.internal.displayPath
import me.tbsten.katachi.resolve.ResolvedPath
import me.tbsten.katachi.resolve.ResolvedRoles

internal fun resolvedRolesLines(resolved: ResolvedRoles): List<String> = buildList {
    // One path prints the block alone; a path line is only needed to tell several blocks apart.
    val titled = resolved.paths.size > 1
    resolved.paths.forEachIndexed { index, path ->
        if (index > 0) add("")
        if (titled) add(displayExistingPath(resolved.projectRoot, path.path) + if (path.isDirectory) "/" else "")
        addAll(resolvedPathLines(path, resolved.projectRoot))
    }
}

private fun resolvedPathLines(path: ResolvedPath, root: String): List<String> = buildList {
    add("Roles(${path.matches.size}):")
    for (entry in path.matches) {
        add("$STEP${entry.role.qualifiedName}")
        addAll(layoutLineOf(entry))
    }
    if (path.matches.isNotEmpty()) return@buildList
    val ignoredBy = path.ignoredBy
    val mismatch = path.captureMismatch
    when {
        ignoredBy != null -> {
            add("${STEP}Ignored: the layout of role ${ignoredBy.role.qualifiedName} leaves it out, so the check does not look at it.")
            addAll(layoutLineOf(ignoredBy))
        }
        mismatch != null -> addAll(captureMismatchLines(mismatch, root))
        path.isDirectory -> add("${STEP}No role declares anything in this directory.")
        else -> {
            add("${STEP}No role is defined for this file.")
            addAll(nearbyLines(path, root))
        }
    }
}

private fun layoutLineOf(entry: LayoutEntry): List<String> = listOf(
    "$STEP${STEP}Pattern: ${patternOf(entry)}",
    "$STEP${STEP}Declared at: ${entry.declaredAt}",
)

// A directory ends with `/`, so that it cannot be read as a file of that name.
private fun patternOf(entry: LayoutEntry): String = when (entry.kind) {
    LayoutEntryKind.File -> entry.path
    LayoutEntryKind.Directory -> "${entry.path}/"
    LayoutEntryKind.AnyFile -> "${entry.path}/ (anyFile())"
    LayoutEntryKind.Ignore -> "${entry.path}/ (ignore())"
}

private fun captureMismatchLines(mismatch: CaptureMismatch, root: String): List<String> = buildList {
    val failedNames = mismatch.occurrences.filter { it.expected != null && it.expected != it.value }.map { it.name }.distinct()
    add(
        "${STEP}No role allows this file: it matches a pattern of role ${mismatch.role.qualifiedName}, but the levels named by " +
            "${failedNames.joinToString(", ") { "capture(\"$it\")" }} do not agree.",
    )
    add("$STEP${STEP}Pattern: ${mismatch.pattern}")
    add("$STEP${STEP}Declared at: ${mismatch.declaredAt}")
    val expectedPath = mismatch.expectedPath
    if (expectedPath != null && !mismatch.movesIntoNonPackageDirectory()) {
        add("$STEP${STEP}Expected path: ${displayPath(root, expectedPath)}")
    }
}

private fun nearbyLines(path: ResolvedPath, root: String): List<String> = buildList {
    if (path.nearby.isEmpty()) return@buildList
    add("${STEP}Nearby locations:")
    val width = path.nearby.maxOf { it.role.qualifiedName.length }
    for (location in path.nearby) {
        val pattern = location.filePattern?.let { " ($it)" }.orEmpty()
        add("$STEP$STEP${location.role.qualifiedName.padEnd(width)} ${displayPath(root, location.directory)}/$pattern")
    }
}
