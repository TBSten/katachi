package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.SymlinkMismatch
import me.tbsten.katachi.check.SymlinkMismatchFound
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.files.internal.SymbolicLinks
import me.tbsten.katachi.dsl.internal.captureMismatchOf

// fileSystem is the unfiltered one: a view like gitTracked() need not say what a link holds.
internal class DeclaredLinks(
    entries: List<LayoutEntry>,
    private val fileSystem: KatachiFileSystem,
    private val root: FsPath,
) {
    private val links: PrefixGlobIndex<LayoutEntry> = PrefixGlobIndex(entries.filter { it.symlink != null }) { it.glob }

    fun holds(entry: LayoutEntry, path: String): Boolean = mismatchOf(entry, path) == null

    fun mismatchOn(path: String): SymlinkMismatch? = links.matching(path)
        .filter { it.captureMismatchOf(path) == null }
        .firstNotNullOfOrNull { mismatchOf(it, path) }

    fun isDirectory(path: String): Boolean = fileSystem.isDirectory(root / path)

    // One step, and in the shape the path was written: resolving further would turn a root that is itself reached
    // through a link (/tmp on macOS) into another path than the declared one.
    fun mismatchOf(entry: LayoutEntry, path: String): SymlinkMismatch? {
        val declared = entry.symlink ?: return null
        if (fileSystem !is SymbolicLinks) return null
        val link = root / path
        val text = fileSystem.linkTextAt(link)
            ?: return entry.mismatch(path, if (isDirectory(path)) SymlinkMismatchFound.Directory else SymlinkMismatchFound.PlainFile)
        val target = text.resolvedFrom(link.parent ?: root)
        val found = when {
            declared.target != null && declared.target.resolvedFrom(root) != target -> SymlinkMismatchFound.OtherTarget
            !fileSystem.exists(link) -> SymlinkMismatchFound.BrokenLink
            else -> return null
        }
        return entry.mismatch(path, found, target.relativeTo(root)?.ifEmpty { ROOT_PATH } ?: target.value)
    }

    private fun LayoutEntry.mismatch(path: String, found: SymlinkMismatchFound, target: String? = null) = SymlinkMismatch(
        path = path,
        role = role,
        declaredAt = declaredAt,
        found = found,
        expectedTarget = symlink?.target,
        actualTarget = target,
    )
}

internal fun String.resolvedFrom(directory: FsPath): FsPath = FsPath.of(this).takeIf { it.isAbsolute } ?: (directory / this)
