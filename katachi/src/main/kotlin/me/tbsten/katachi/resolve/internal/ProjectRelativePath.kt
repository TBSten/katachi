package me.tbsten.katachi.resolve.internal

import me.tbsten.katachi.check.internal.ROOT_PATH
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.internal.catching
import me.tbsten.katachi.resolve.KatachiResolveRolePathOutsideProjectException
import java.net.URI

internal class ProjectRelativePath(
    val path: String,
    val namesDirectory: Boolean,
)

internal fun projectRelativePathOf(raw: String, root: FsPath): ProjectRelativePath {
    val slashed = withoutFileScheme(raw.trim()).replace('\\', '/')
    val segments = if (isAbsolute(slashed)) {
        val absolute = FsPath.of(slashed)
        if (!absolute.startsWith(root)) throw KatachiResolveRolePathOutsideProjectException(raw, root.value)
        absolute.segments.drop(root.segments.size)
    } else {
        segmentsUnderRoot(slashed) ?: throw KatachiResolveRolePathOutsideProjectException(raw, root.value)
    }
    return ProjectRelativePath(
        path = segments.joinToString("/").ifEmpty { ROOT_PATH },
        namesDirectory = segments.isEmpty() || slashed.endsWith("/"),
    )
}

// FsPath.of drops a `..` that climbs past the start, which would read `../other` as `other` inside the project.
private fun segmentsUnderRoot(relative: String): List<String>? {
    val segments = mutableListOf<String>()
    for (part in relative.split('/')) {
        when {
            part.isEmpty() || part == "." -> Unit
            part == ".." -> if (segments.isEmpty()) return null else segments.removeAt(segments.lastIndex)
            else -> segments += part
        }
    }
    return segments
}

private fun withoutFileScheme(path: String): String {
    if (!path.startsWith(FILE_SCHEME)) return path
    // katachi prints escaped URIs; one typed by hand may hold a space, which URI refuses, and is taken as written.
    val plain = catching { URI(path).path }.getOrNull() ?: path.removePrefix(FILE_SCHEME).removePrefix("//")
    return if (DRIVE_AFTER_SLASH.containsMatchIn(plain)) plain.drop(1) else plain
}

private fun isAbsolute(slashed: String): Boolean = slashed.startsWith("/") || DRIVE.containsMatchIn(slashed)

private const val FILE_SCHEME: String = "file:"

private val DRIVE: Regex = Regex("^[A-Za-z]:/")

// `file:///C:/repo` reads as `/C:/repo`.
private val DRIVE_AFTER_SLASH: Regex = Regex("^/[A-Za-z]:/")
