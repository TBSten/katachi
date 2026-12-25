package me.tbsten.katachi.resolve.internal

import kotlinx.serialization.Serializable
import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.NearbyLocation
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Summary
import me.tbsten.katachi.dsl.Title
import me.tbsten.katachi.resolve.KatachiResolveRoleIoException
import me.tbsten.katachi.resolve.ResolvedPath
import me.tbsten.katachi.resolve.ResolvedRoles
import me.tbsten.katachi.template.internal.encodeToJson
import me.tbsten.katachi.template.internal.writeFileAtomically

internal const val DEFAULT_RESOLVED_ROLES_OUTPUT: String = "build/katachi/resolveRole/resolved-roles.json"

// A reader checks this before the rest: a field is only ever added without raising it.
private const val SCHEMA_VERSION: Int = 1

@Serializable
internal class ResolvedRolesJson(
    val schemaVersion: Int,
    val projectRoot: String,
    val paths: List<ResolvedPathJson>,
)

@Serializable
internal class ResolvedPathJson(
    val path: String,
    val kind: String,
    val roles: List<ResolvedRoleJson>,
    val ignoredBy: IgnoredByJson?,
    val captureMismatch: CaptureMismatchJson?,
    val nearby: List<NearbyLocationJson>,
)

@Serializable
internal class ResolvedRoleJson(
    val role: String,
    val name: String,
    val groupPath: List<String>,
    val title: String?,
    val summary: String?,
    val matchedBy: LayoutLineJson,
)

@Serializable
internal class LayoutLineJson(
    val pattern: String,
    val kind: String,
    val declaredAt: String,
)

@Serializable
internal class IgnoredByJson(
    val role: String,
    val pattern: String,
    val declaredAt: String,
)

@Serializable
internal class CaptureMismatchJson(
    val role: String,
    val pattern: String,
    val declaredAt: String,
    val expectedPath: String?,
)

@Serializable
internal class NearbyLocationJson(
    val role: String,
    val directory: String,
    val filePattern: String?,
)

internal fun writeResolvedRolesJson(output: String, resolved: ResolvedRoles) {
    val json = encodeToJson(ResolvedRolesJson.serializer(), resolvedRolesJsonOf(resolved))
    writeFileAtomically(output, json) { failure -> KatachiResolveRoleIoException(output = output, cause = failure) }
}

internal fun resolvedRolesJsonOf(resolved: ResolvedRoles): ResolvedRolesJson = ResolvedRolesJson(
    schemaVersion = SCHEMA_VERSION,
    projectRoot = resolved.projectRoot,
    paths = resolved.paths.map(::resolvedPathJsonOf),
)

private fun resolvedPathJsonOf(path: ResolvedPath): ResolvedPathJson = ResolvedPathJson(
    path = path.path,
    kind = if (path.isDirectory) "directory" else "file",
    roles = path.matches.map { entry ->
        ResolvedRoleJson(
            role = entry.role.qualifiedName,
            name = entry.role.name,
            groupPath = entry.role.groupPath,
            title = entry.role[Title],
            summary = entry.role[Summary],
            matchedBy = layoutLineJsonOf(entry),
        )
    },
    ignoredBy = path.ignoredBy?.let { IgnoredByJson(it.role.qualifiedName, it.path, it.declaredAt.toString()) },
    captureMismatch = path.captureMismatch?.let(::captureMismatchJsonOf),
    nearby = path.nearby.map(::nearbyLocationJsonOf),
)

private fun layoutLineJsonOf(entry: LayoutEntry): LayoutLineJson = LayoutLineJson(
    pattern = entry.path,
    kind = when (entry.kind) {
        LayoutEntryKind.File -> "file"
        LayoutEntryKind.Directory -> "directory"
        LayoutEntryKind.AnyFile -> "anyFile"
        LayoutEntryKind.Ignore -> "ignore"
    },
    declaredAt = entry.declaredAt.toString(),
)

private fun captureMismatchJsonOf(mismatch: CaptureMismatch): CaptureMismatchJson = CaptureMismatchJson(
    role = mismatch.role.qualifiedName,
    pattern = mismatch.pattern,
    declaredAt = mismatch.declaredAt.toString(),
    expectedPath = mismatch.expectedPath,
)

private fun nearbyLocationJsonOf(location: NearbyLocation): NearbyLocationJson = NearbyLocationJson(
    role = location.role.qualifiedName,
    directory = location.directory,
    filePattern = location.filePattern,
)
