package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.KatachiFileConstraintDirectOnlyCoversNothingException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Role

internal fun declaredFileConstraintsOf(
    role: Role,
    declarations: List<FileConstraintDeclaration>,
    owned: List<LayoutNode>,
    anchor: LayoutNode?,
    entries: Map<EntryKey, LayoutEntry>,
    byNode: Map<LayoutNode, EntryKey>,
): List<DeclaredFileConstraint> {
    if (declarations.isEmpty()) return emptyList()
    val covered = coveredEntries(owned, entries, byNode)
    val anchorPath = anchor?.let { byNode[it]?.path }
    val paths = anchorsOf(anchorPath, covered)
    val coverage = coverageOf(covered)
    // Worked out only when a block asked for it: most blocks never do.
    val directCoverage by lazy(LazyThreadSafetyMode.NONE) {
        val direct = directEntries(owned, entries, byNode)
        if (direct.none { it.kind == LayoutEntryKind.File || it.kind == LayoutEntryKind.AnyFile }) {
            null
        } else {
            coverageOf(direct)
        }
    }
    return declarations.map { declaration ->
        DeclaredFileConstraint(
            role = role,
            paths = paths,
            layoutPath = anchorPath,
            name = declaration.name,
            declaredAt = declaration.declaredAt,
            coverage = if (declaration.scope == FileConstraintRange.DirectOnly) {
                directCoverage ?: throw KatachiFileConstraintDirectOnlyCoversNothingException(
                    name = declaration.name,
                    layoutPath = anchorPath ?: "",
                    declaredAt = declaration.declaredAt,
                )
            } else {
                coverage
            },
            range = declaration.scope,
            check = declaration.check,
        )
    }
}

private fun coverageOf(covered: List<LayoutEntry>): FileConstraintCoverage = FileConstraintCoverage(covered)

// Child directories are left out even when `anyFile()`: that opens a level further down. `"ksp" / "*".ktFile()`
// and `"ksp" { "*".ktFile() }` are one tree.
private fun directEntries(
    owned: List<LayoutNode>,
    entries: Map<EntryKey, LayoutEntry>,
    byNode: Map<LayoutNode, EntryKey>,
): List<LayoutEntry> {
    val keys = LinkedHashSet<EntryKey>()
    for (node in owned) {
        if (!node.synthetic) byNode[node]?.let { keys += it }
        for (child in node.children) {
            if (child.isFile && !child.synthetic) byNode[child]?.let { keys += it }
        }
    }
    return keys.mapNotNull { entries[it] }
}

private fun coveredEntries(
    owned: List<LayoutNode>,
    entries: Map<EntryKey, LayoutEntry>,
    byNode: Map<LayoutNode, EntryKey>,
): List<LayoutEntry> {
    val keys = LinkedHashSet<EntryKey>()
    for (node in owned) collectKeys(node, byNode, keys)
    return keys.mapNotNull { entries[it] }
}

// Skip only the injected node, not its key: a user-written `build.gradle.kts` at the same path still counts.
private fun collectKeys(
    node: LayoutNode,
    byNode: Map<LayoutNode, EntryKey>,
    into: MutableSet<EntryKey>,
) {
    if (!node.synthetic) byNode[node]?.let { into += it }
    for (child in node.children) collectKeys(child, byNode, into)
}

// With no anchor path, drop directories nested inside another so a role in two distant places names both, not
// their common ancestor.
private fun anchorsOf(anchorPath: String?, covered: List<LayoutEntry>): List<String> {
    if (anchorPath != null) return listOf(anchorPath)
    val directories = covered.mapNotNull {
        when (it.kind) {
            LayoutEntryKind.File -> it.path.substringBeforeLast('/', "").ifEmpty { null }
            LayoutEntryKind.AnyFile -> it.path
            else -> null
        }
    }.distinct()
    return directories
        .filter { candidate -> directories.none { it != candidate && candidate.startsWith("$it/") } }
        // A layout of nothing but directories accepts no file anywhere, yet it is still
        // somewhere: the first declared path says more than nothing at all.
        .ifEmpty { covered.map { it.path }.take(1) }
}
