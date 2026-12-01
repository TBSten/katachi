package me.tbsten.katachi.report.internal

import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.internal.fileUri

internal const val SRCROOT: String = "%SRCROOT%"

internal class SarifLocation(
    val uri: String,
    val uriBaseId: String?,
    val startLine: Int?,
)

internal class SarifRelatedLocation(
    val location: SarifLocation,
    val message: String,
)

internal class SarifLocations(
    val primary: SarifLocation,
    val related: List<SarifRelatedLocation>,
)

// A prefix the project root does not actually end with is dropped, so a uri and its base never disagree.
internal class RepositoryBase(projectRoot: FsPath, requestedPrefix: String) {
    val prefix: String
    val root: FsPath

    init {
        val segments = requestedPrefix.split('/').filter { it.isNotEmpty() }
        val matches = segments.isNotEmpty() &&
            projectRoot.segments.size >= segments.size &&
            projectRoot.segments.takeLast(segments.size) == segments
        if (matches) {
            var up: FsPath = projectRoot
            repeat(segments.size) { up = up.parent ?: projectRoot }
            prefix = segments.joinToString("/") + "/"
            root = up
        } else {
            prefix = ""
            root = projectRoot
        }
    }

    val uri: String get() = fileUri(root.value) + "/"
}
