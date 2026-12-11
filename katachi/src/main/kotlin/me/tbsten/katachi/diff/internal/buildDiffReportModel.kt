package me.tbsten.katachi.diff.internal

import me.tbsten.katachi.check.internal.BaselineKey
import me.tbsten.katachi.check.internal.LAYOUT_CHECK_NAME
import me.tbsten.katachi.check.internal.LayoutIndex
import me.tbsten.katachi.check.internal.ledgerIn
import me.tbsten.katachi.diff.DiffWeight
import me.tbsten.katachi.diff.KatachiInvalidDefinitionDiffWeightException
import me.tbsten.katachi.diff.KatachiInvalidDiffWeightException
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.diff.DiffReport

internal fun buildDiffReportModel(
    architecture: Architecture,
    entries: List<LayoutEntry>,
    range: DiffRange,
    changes: List<FileChange>,
    weights: List<String>,
    maxFiles: Int = 0,
    fullImportanceLines: Int = DEFAULT_FULL_IMPORTANCE_LINES,
    baseline: Set<BaselineKey> = emptySet(),
): DiffReportModel {
    val weightByName = parseWeights(architecture, weights)
    val definitionWeights = definitionWeights(architecture)
    val index = LayoutIndex(entries)
    val entriesByRole = entries.groupBy { it.role }
    val filesByRole = LinkedHashMap<Role, MutableList<FileDiff>>()
    val unassigned = mutableListOf<FileChange>()
    val ignored = mutableListOf<FileChange>()
    val removed = mutableListOf<FileChange>()
    val baselined = mutableListOf<FileChange>()
    for (change in changes) {
        // Where the file is now decides, as it does for the architecture test: a rename out of every role is
        // in no role, and one out of an ignored directory is one the test now looks at.
        val roles = rolesOf(index, change.path)
        when {
            roles.isNotEmpty() -> for (role in roles) {
                filesByRole.getOrPut(role) { mutableListOf() } +=
                    FileDiff(change, shortPathOf(change.path, entriesByRole[role].orEmpty()))
            }
            isUnderIgnored(index, change.path) -> ignored += change
            change.status == ChangeStatus.Deleted -> removed += change
            layoutViolationKeyOf(index, change.path) in baseline -> baselined += change
            else -> unassigned += change
        }
    }

    fun roleNode(role: Role) = DiffNode.RoleNode(
        role = role,
        weight = weightOf(role, weightByName) ?: weightOf(role, definitionWeights) ?: 1.0,
        files = filesByRole[role].orEmpty().sortedByDescending { it.change.total },
    )

    fun groupNode(group: Group): DiffNode.GroupNode =
        DiffNode.GroupNode(group, group.roles.map(::roleNode) + group.groups.map(::groupNode))

    val nodes = architecture.roles.map(::roleNode) + architecture.groups.map(::groupNode)
    return DiffReportModel(
        range = range,
        nodes = nodes,
        unassigned = unassigned,
        changes = changes,
        shown = shownFiles(changes, nodes, maxFiles),
        maxFiles = maxFiles,
        fullImportanceLines = fullImportanceLines,
        ignored = ignored,
        removed = removed,
        baselined = baselined,
    )
}

// The files with the most weighted diff lines, then by path, so the same change keeps the same cut.
// A file several roles allow counts once, weighed by the heaviest of them; a file no role allows, ignored or not, weighs 1.
private fun shownFiles(changes: List<FileChange>, nodes: List<DiffNode>, maxFiles: Int): Set<FileChange> {
    if (maxFiles <= 0 || changes.size <= maxFiles) return changes.toSet()
    val weightOf = HashMap<FileChange, Double>()
    for (role in nodes.flatMap { it.roles() }) {
        for (file in role.files) weightOf.merge(file.change, role.weight, ::maxOf)
    }
    return changes
        .sortedWith(compareByDescending<FileChange> { it.total * (weightOf[it] ?: 1.0) }.thenBy { it.path })
        .take(maxFiles)
        .toSet()
}

private fun rolesOf(index: LayoutIndex, path: String): List<Role> =
    if (isUnderIgnored(index, path)) emptyList() else index.rolesOf(path)

// The key the layout check files a file no role allows under, decided as its walk decides it: the walk reports the
// first directory on the way down that no layout knows and goes no further, so that directory's entry holds the file.
private fun layoutViolationKeyOf(index: LayoutIndex, path: String): BaselineKey {
    val segments = path.split('/')
    val unknownDirectory = (1 until segments.size).map { segments.take(it).joinToString("/") }.firstOrNull { !index.isKnown(it) }
    return when {
        unknownDirectory != null -> BaselineKey(LAYOUT_CHECK_NAME, rule = "UnexpectedDirectory", path = unknownDirectory)
        index.captureMismatchesOn(path).isNotEmpty() -> BaselineKey(LAYOUT_CHECK_NAME, rule = "CaptureMismatch", path = path)
        else -> BaselineKey(LAYOUT_CHECK_NAME, rule = "UnexpectedFile", path = path)
    }
}

// `diffWeight` as written on the groups and roles, by qualified name.
private fun definitionWeights(architecture: Architecture): Map<String, Double> {
    val declared = architecture.allGroups.mapNotNull { group ->
        group[DiffWeight]?.let { Triple(group.qualifiedName, it, group.declaredAt) }
    } + architecture.allRoles.mapNotNull { role ->
        role[DiffWeight]?.let { Triple(role.qualifiedName, it, role.declaredAt) }
    }
    return declared.associate { (name, weight, declaredAt) ->
        if (!weight.isFinite() || weight < 0.0) throw KatachiInvalidDefinitionDiffWeightException(name, weight, declaredAt)
        name to weight
    }
}

private fun parseWeights(architecture: Architecture, entries: List<String>): Map<String, Double> {
    val known = architecture.allGroups.map { it.qualifiedName } + architecture.allRoles.map { it.qualifiedName }
    return entries.filter { it.isNotBlank() }.associate { entry ->
        val name = entry.substringBefore('=', missingDelimiterValue = "").trim()
        val value = entry.substringAfter('=', missingDelimiterValue = "").trim().toDoubleOrNull()
        if (name !in known || value == null || !value.isFinite() || value < 0.0) throw KatachiInvalidDiffWeightException(entry, known)
        name to value
    }
}

// Keeps the levels a wildcard of the matching pattern stood for and folds each run of literal
// levels into one "…": the literal ones are the same for every file of the role.
private fun shortPathOf(path: String, roleEntries: List<LayoutEntry>): String {
    val segments = path.split('/')
    val starts = segments.runningFold(0) { offset, segment -> offset + segment.length + 1 }
    val variable = BooleanArray(segments.size)
    variable[segments.lastIndex] = true
    val ranges = roleEntries.firstNotNullOfOrNull { entry ->
        when (entry.kind) {
            LayoutEntryKind.File -> entry.glob.matchRanges(path)
            LayoutEntryKind.AnyFile -> entry.glob.matchRanges(path.substringBeforeLast('/', ""))
            else -> null
        }
    } ?: return path
    for (range in ranges.filterNotNull()) {
        if (range.isEmpty()) continue
        segments.indices.forEach { i ->
            val segmentRange = starts[i] until starts[i] + segments[i].length
            if (range.first <= segmentRange.last && segmentRange.first <= range.last) variable[i] = true
        }
    }
    return buildList {
        segments.forEachIndexed { i, segment ->
            when {
                variable[i] -> add(segment)
                lastOrNull() != ELLIPSIS -> add(ELLIPSIS)
            }
        }
    }.joinToString("/")
}

// The model of the change between range's refs, weighed as args asks.
internal fun diffReportModelOf(
    architecture: Architecture,
    entries: List<LayoutEntry>,
    root: FsPath,
    range: DiffRange,
    args: DiffReport.Args,
): DiffReportModel {
    val changes = changedFiles(root, range)
    return buildDiffReportModel(
        architecture = architecture,
        entries = entries,
        range = range,
        changes = changes,
        weights = args.weights,
        maxFiles = args.maxFiles,
        fullImportanceLines = args.fullImportanceLines,
        baseline = architecture.baseline?.ledgerIn(root)?.entries?.keys.orEmpty(),
    )
}
