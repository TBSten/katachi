package me.tbsten.katachi.ide.internal

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.Documented
import me.tbsten.katachi.dsl.FileSelection
import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Summary
import me.tbsten.katachi.dsl.Title
import me.tbsten.katachi.dsl.internal.DeclaredByGradle
import me.tbsten.katachi.dsl.internal.DeclaredFileConstraint
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.internal.backendOf

internal fun architectureJsonOf(architecture: Architecture): ArchitectureJson = ArchitectureJson(
    declaredAt = siteOf(architecture.declaredAt),
    files = when (val files = architecture.files) {
        FileSelection.GitTracked -> "gitTracked"
        FileSelection.WholeTree -> "wholeTree"
        else -> files::class.java.name
    },
    baseline = architecture.baseline?.path,
)

internal fun groupJsonOf(group: Group): GroupJson = GroupJson(
    qualifiedName = group.qualifiedName,
    name = group.name,
    path = group.path,
    title = group[Title],
    summary = group[Summary],
    documented = group[Documented],
    declaredAt = siteOf(group.declaredAt),
    declaredByGradle = group[DeclaredByGradle] == true,
)

internal fun layoutEntryJsonOf(index: Int, entry: LayoutEntry, files: List<String>?, maxMatchedFiles: Int): LayoutEntryJson {
    val matched = when {
        files == null -> null
        entry.kind == LayoutEntryKind.File -> files.filter { entry.glob.matches(it) }
        entry.kind == LayoutEntryKind.AnyFile -> files.filter { file ->
            val parent = file.substringBeforeLast('/', missingDelimiterValue = "")
            parent.isNotEmpty() && entry.glob.matches(parent)
        }
        else -> null
    }
    val captures = entry.templateCaptures ?: entry.captureVariants.firstOrNull()
    val template = entry[Template]
    return LayoutEntryJson(
        index = index,
        path = entry.path,
        kind = entry.kind.name,
        required = entry.required,
        description = entry.description,
        declaredAt = siteOf(entry.declaredAt),
        modulePath = entry.modulePath,
        pathInModule = entry.pathInModule,
        captures = captures?.pathCaptures.orEmpty().map {
            PathCaptureJson(
                name = it.name,
                segmentIndex = it.segmentIndex,
                wildcardIndex = it.wildcardIndex,
                transform = it.transform?.spelling,
            )
        },
        template = template?.let {
            TemplateRefJson(
                specifier = entry.role.qualifiedName + (it.id?.let { id -> ".$id" } ?: ""),
                id = it.id,
                title = it.title,
                declaredAt = siteOf(it.declaredAt),
            )
        },
        matchedFiles = matched.orEmpty().take(maxMatchedFiles.coerceAtLeast(0)),
        matchedCount = matched?.size,
        matchedFilesTruncated = matched != null && matched.size > maxMatchedFiles.coerceAtLeast(0),
        synthetic = entry.synthetic,
        place = entry.place,
    )
}

internal fun constraintJsonOf(
    declared: DeclaredFileConstraint,
    roleEntries: List<LayoutEntry>,
    fileDeclarations: List<FileDeclarationsJson>?,
): ConstraintJson {
    val coverage = declared.coverage
    val checkClass = declared.check::class.java.name
    return ConstraintJson(
        name = declared.name,
        backend = backendOf(declared.check),
        checkClass = checkClass,
        range = declared.range.name,
        declaredAt = siteOf(declared.declaredAt),
        layoutPath = declared.layoutPath,
        anchors = declared.paths,
        entries = roleEntries.indices.filter { index ->
            val entry = roleEntries[index]
            when (entry.kind) {
                LayoutEntryKind.File -> entry.glob in coverage.fileGlobs
                LayoutEntryKind.AnyFile -> entry.glob in coverage.anyFileGlobs
                else -> false
            }
        },
        coverage = CoverageJson(
            files = coverage.fileGlobs.map { it.pattern },
            anyFileDirectories = coverage.anyFileGlobs.map { it.pattern },
        ),
        fileDeclarations = fileDeclarations,
    )
}
