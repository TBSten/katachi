package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiDerivedCaptureWithoutSourceException
import me.tbsten.katachi.dsl.KatachiDuplicateTemplateException
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.dsl.KatachiMissingFirstTemplateException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Role

// symlink is part of the key: merging `file()` and `symlink()` of one path would drop one of the two claims.
internal data class EntryKey(val path: String, val kind: LayoutEntryKind, val symlink: SymlinkDeclaration?)

// A name written twice along the path is allowed: it declares that the two levels read the same value.
internal class CaptureTrail(
    val pathCaptures: List<PathCapture>,
    val declaredAt: List<DeclarationSite>,
) {
    fun toCaptures(): LayoutCaptures? =
        LayoutCaptures(pathCaptures).takeUnless { it.isEmpty }

    // Asked only for declarations files are matched by, so plain captures below the derived one have been seen.
    fun requireDerivedHaveSources(role: Role, path: String) {
        val plain = pathCaptures.filter { it.transform == null }.map { it.name }
        pathCaptures.forEachIndexed { index, capture ->
            val transform = capture.transform ?: return@forEachIndexed
            if (capture.name in plain) return@forEachIndexed
            throw KatachiDerivedCaptureWithoutSourceException(
                name = capture.name,
                transform = transform.spelling,
                role = role.qualifiedName,
                path = path,
                declaredAt = declaredAt[index],
            )
        }
    }

    companion object {
        val EMPTY: CaptureTrail = CaptureTrail(emptyList(), emptyList())
    }
}

private fun CaptureTrail.enter(child: LayoutNode, segmentIndex: Int): CaptureTrail {
    val captures = child.captureSegment?.captures.orEmpty()
    if (captures.isEmpty()) return this
    return CaptureTrail(
        pathCaptures = pathCaptures + captures.map { PathCapture(segmentIndex, it.wildcardIndex, it.name, it.transform) },
        declaredAt = declaredAt + captures.map { child.declaredAt },
    )
}

internal fun collectInto(
    entries: MutableMap<EntryKey, LayoutEntry>,
    node: LayoutNode,
    prefix: List<String>,
    role: Role,
    byNode: MutableMap<LayoutNode, EntryKey>,
    modulePath: String?,
    inModule: List<String>,
    captures: CaptureTrail,
) {
    for (child in node.children) {
        val segments = prefix + child.segment
        val childCaptures = captures.enter(child, prefix.size)
        val childModulePath = child.modulePath ?: modulePath
        val childInModule = when {
            // The directory a module key opened is the module itself, so the path inside it
            // starts over from there.
            child.place -> emptyList()
            else -> inModule + child.segment
        }
        val path = segments.joinToString("/")
        // Only where the check matches files: a derived capture on a directory on the way down
        // may find its plain capture further below.
        if (child.entryKind() == LayoutEntryKind.File || child.entryKind() == LayoutEntryKind.AnyFile) {
            childCaptures.requireDerivedHaveSources(role, path)
        }
        val entry = child.toEntry(
            path = path,
            role = role,
            modulePath = childModulePath,
            pathInModule = childInModule.joinToString("/"),
            captures = childCaptures.toCaptures(),
        )
        val key = EntryKey(entry.path, entry.kind, entry.symlink)
        entries[key] = entries[key]?.mergedWith(entry) ?: entry
        byNode[child] = key
        collectInto(entries, child, segments, role, byNode, childModulePath, childInModule, childCaptures)
    }
}

private fun LayoutNode.toEntry(
    path: String,
    role: Role,
    modulePath: String?,
    pathInModule: String,
    captures: LayoutCaptures?,
): LayoutEntry {
    val kind = entryKind()
    val glob = compilePath(path, role, declaredAt)
    duplicateTemplateAttempt?.let { second ->
        val first = metadata[Template]
            ?: throw KatachiMissingFirstTemplateException(path = path, role = role.qualifiedName)
        throw KatachiDuplicateTemplateException(
            role = role.qualifiedName,
            path = path,
            firstDeclaredAt = first.declaredAt,
            declaredAt = second.declaredAt,
        )
    }
    return LayoutEntry(
        path = path,
        glob = glob,
        kind = kind,
        required = kind == LayoutEntryKind.File && !optional && !glob.hasWildcard,
        role = role,
        declaredAt = declaredAt,
        description = description,
        synthetic = synthetic,
        place = place,
        modulePath = modulePath,
        pathInModule = pathInModule,
        captureVariants = listOfNotNull(captures),
        templateCaptures = captures.takeIf { metadata[Template] != null },
        metadata = metadata.build(),
        symlink = symlink,
    )
}

private fun LayoutNode.entryKind(): LayoutEntryKind = when {
    isFile -> LayoutEntryKind.File
    // `ignore()` subsumes `anyFile()`: nothing below is checked, the files directly
    // inside included.
    ignored -> LayoutEntryKind.Ignore
    anyFile -> LayoutEntryKind.AnyFile
    else -> LayoutEntryKind.Directory
}

// Layout blocks are deferred, so the stack no longer points at the key; attach where the pattern was written.
private fun compilePath(path: String, role: Role, declaredAt: DeclarationSite): Glob =
    try {
        Glob.compile(path, Glob.PATH_SEPARATOR)
    } catch (cause: KatachiGlobSyntaxException) {
        throw KatachiGlobSyntaxException(
            pattern = cause.pattern,
            problem = cause.problem,
            context = GlobContext.RoleLayoutPath(role = role, path = path, declaredAt = declaredAt),
        )
    }
