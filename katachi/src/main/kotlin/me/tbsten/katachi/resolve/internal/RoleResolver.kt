package me.tbsten.katachi.resolve.internal

import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.NearbyLocation
import me.tbsten.katachi.check.internal.LayoutIndex
import me.tbsten.katachi.check.internal.ROOT_PATH
import me.tbsten.katachi.check.internal.captureMismatchViolation
import me.tbsten.katachi.check.internal.onePerRole
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.resolve.ResolvedPath

internal class RoleResolver(
    private val entries: List<LayoutEntry>,
    private val isExistingDirectory: (String) -> Boolean,
) {
    private val index = LayoutIndex(entries)

    fun resolve(target: ProjectRelativePath): ResolvedPath =
        if (target.namesDirectory || isExistingDirectory(target.path)) resolveDirectory(target.path) else resolveFile(target.path)

    // In the order the walk decides: it never enters an ignored directory, so what a layout says below one does not count.
    private fun resolveFile(path: String): ResolvedPath {
        ignoreOn(path, includingItself = false)?.let { return answer(path, isDirectory = false, ignoredBy = it) }
        val matches = index.allowingEntriesOf(path)
        if (matches.isNotEmpty()) return answer(path, isDirectory = false, matches = matches)
        val (entry, mismatch) = index.captureMismatchesOn(path).firstOrNull()
            ?: return answer(path, isDirectory = false, nearby = index.nearbyOf(path))
        return answer(path, isDirectory = false, captureMismatch = captureMismatchViolation(path, entry, mismatch))
    }

    private fun resolveDirectory(path: String): ResolvedPath {
        // The root is no directory a layout line can name, and everything declared lies below it.
        if (path == ROOT_PATH) return answer(path, isDirectory = true, matches = entries.onePerRole())
        ignoreOn(path, includingItself = true)?.let { return answer(path, isDirectory = true, ignoredBy = it) }
        return answer(path, isDirectory = true, matches = index.declarersOf(path))
    }

    private fun ignoreOn(path: String, includingItself: Boolean): LayoutEntry? {
        val segments = path.split('/')
        val deepest = if (includingItself) segments.size else segments.size - 1
        for (depth in 1..deepest) index.ignoreOf(segments.take(depth).joinToString("/"))?.let { return it }
        return null
    }

    private fun answer(
        path: String,
        isDirectory: Boolean,
        matches: List<LayoutEntry> = emptyList(),
        ignoredBy: LayoutEntry? = null,
        captureMismatch: CaptureMismatch? = null,
        nearby: List<NearbyLocation> = emptyList(),
    ): ResolvedPath = ResolvedPath(path, isDirectory, matches, ignoredBy, captureMismatch, nearby)
}
