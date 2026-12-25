package me.tbsten.katachi.resolve

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.NearbyLocation
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.resolve.internal.resolvedRolesLines

/**
 * What [ResolveRole] answers: for each path asked about, the roles whose `layout { }` allows it.
 *
 * `toString()` is the whole answer as text, and what `katachiResolveRole` prints.
 *
 * ## Example 1: the roles of one path
 * ```kt
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.resolve.ResolveRole
 *
 * val answer = projectArchitecture
 *     .process(ResolveRole, ResolveRole.Args(path = listOf("feature/home/src/main/kotlin/HomeScreen.kt")))
 *     .getOrThrow()
 * answer.paths.single().roles.map { it.qualifiedName }
 * ```
 *
 * ## Example 2: print the answer as `katachiResolveRole` does
 * ```kt
 * println(answer)
 * // Roles(1):
 * //   Feature.Screen
 * //     Pattern: feature/home/src/main/kotlin/HomeScreen.kt
 * //     Declared at: ProjectArchitecture.kt:42
 * ```
 *
 * @see ResolvedPath
 */
@ExperimentalKatachiApi
public class ResolvedRoles internal constructor(
    /** One answer per path asked about, in the order they were given. */
    public val paths: List<ResolvedPath>,
    /** The absolute path of the project root every [ResolvedPath.path] is relative to. */
    public val projectRoot: String,
) {
    /**
     * The answer as text: `Roles(<n>):`, then each role with the `layout { }` line it matched.
     *
     * With more than one path, each answer follows a line naming its path.
     */
    override fun toString(): String = resolvedRolesLines(this).joinToString("\n")
}

/**
 * The answer for one path: the roles that allow it, or why none does.
 *
 * The answer is read from the definition alone, so the path does not have to exist: a file about
 * to be written is answered the same way as one already there.
 *
 * A path no role allows carries at most one reason: [ignoredBy][ResolvedPath.ignoredBy],
 * [captureMismatch][ResolvedPath.captureMismatch] or [nearby][ResolvedPath.nearby].
 *
 * ## Example 1: say where a path stands
 * ```kt
 * val resolved = answer.paths.single()
 * when {
 *     resolved.roles.isNotEmpty() -> "in ${resolved.roles.map { it.qualifiedName }}"
 *     resolved.ignoredBy != null -> "ignored by ${resolved.ignoredBy?.role?.qualifiedName}"
 *     resolved.captureMismatch != null -> "should be at ${resolved.captureMismatch?.expectedPath}"
 *     else -> "no role, near ${resolved.nearby.map { it.directory }}"
 * }
 * ```
 *
 * @see ResolvedRoles
 */
@ExperimentalKatachiApi
public class ResolvedPath internal constructor(
    /** The path asked about, relative to the project root with `/` between levels; `.` for the root itself. */
    public val path: String,
    /** Whether the path was read as a directory: it ended with `/`, or a directory exists there. */
    public val isDirectory: Boolean,
    /**
     * The `layout { }` line each role matches the path with: one per role, the first the role
     * declared, in declaration order.
     *
     * For a file, the lines that allow a file there. For a directory, the lines that declare
     * something in it or below it; a role that only names the directory answers with that line.
     */
    public val matches: List<LayoutEntry>,
    /** The `ignore()` that leaves the path out of the check, or `null`. `matches` is empty when it is set. */
    public val ignoredBy: LayoutEntry?,
    /**
     * Set when a file fits a role's pattern except that the levels tied by one `capture(...)` name
     * disagree: the same thing the check reports for a file there. `null` otherwise.
     */
    public val captureMismatch: CaptureMismatch?,
    /** Where a file no role allows could go instead, nearest first. Empty for a directory. */
    public val nearby: List<NearbyLocation>,
) {
    /** The roles of [matches][ResolvedPath.matches], in the same order. Empty when no role allows the path. */
    public val roles: List<Role> get() = matches.map { it.role }

    /** `<path>: <n> roles`, for a log line or a test failure message. */
    override fun toString(): String = "$path: ${if (matches.size == 1) "1 role" else "${matches.size} roles"}"
}
