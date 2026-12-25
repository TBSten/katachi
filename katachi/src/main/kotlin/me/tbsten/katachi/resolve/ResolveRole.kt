package me.tbsten.katachi.resolve

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.catching
import me.tbsten.katachi.internal.fileUri
import me.tbsten.katachi.internal.runProcessorCatching
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.internal.projectWalk
import me.tbsten.katachi.resolve.internal.DEFAULT_RESOLVED_ROLES_OUTPUT
import me.tbsten.katachi.resolve.internal.RoleResolver
import me.tbsten.katachi.resolve.internal.projectRelativePathOf
import me.tbsten.katachi.resolve.internal.writeResolvedRolesJson

/**
 * Answers which roles a path belongs to: every role whose `layout { }` allows a file there.
 *
 * Registered by default under the key `resolveRole`, so `katachiResolveRole` runs it. It reads
 * the definition and changes nothing; with `--arg format=json` it also writes the answer to a file.
 *
 * ## What a path is
 *
 * A path is relative to the project root, as every path katachi prints is. An absolute path and a
 * `file://` URI are taken too, as long as they lie under the project root. On the command line
 * several paths are separated by commas, so a path holding a comma can only be asked about in code.
 *
 * The path does not have to exist. The answer is what the definition says about a file there,
 * which is the question to ask before writing one. A path that ends with `/`, or names a directory
 * that exists, is answered as a directory: with the roles that declare it or anything below it.
 *
 * ## What it answers
 *
 * A [ResolvedRoles] holding one [ResolvedPath] per path. A path no role allows is still an
 * answer, not a failure, and says why when it can: an `ignore()` above it, a `capture(...)` that
 * does not agree, or the nearest places a role does allow.
 *
 * No path at all is a `failure` carrying [KatachiResolveRoleNoPathException], a path outside the
 * project root [KatachiResolveRolePathOutsideProjectException], and a JSON file that cannot be
 * written [KatachiResolveRoleIoException]. Nothing is thrown out of `process`.
 *
 * ## Example 1: from the command line
 * ```sh
 * ./gradlew :architecture-test:katachiResolveRole --arg path=feature/home/src/main/kotlin/HomeScreen.kt
 * ./gradlew :architecture-test:katachiResolveRole --arg path=app/Main.kt,README.md --arg format=json
 * ```
 *
 * ## Example 2: in code
 * ```kt
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.resolve.ResolveRole
 *
 * val answer = projectArchitecture
 *     .process(ResolveRole, ResolveRole.Args(path = listOf("feature/home/src/main/kotlin/HomeScreen.kt")))
 *     .getOrThrow()
 * println(answer)
 * ```
 *
 * @see ResolvedRoles
 */
@ExperimentalKatachiApi
public object ResolveRole : ArchitectureProcessor<ResolveRole.Args, ResolvedRoles> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<ResolvedRoles> =
        runProcessorCatching {
            val args = context.args
            val paths = args.path.filter { it.isNotBlank() }
            if (paths.isEmpty()) throw KatachiResolveRoleNoPathException()
            val walk = context.projectWalk
            val root = walk.projectRoot
            val resolver = RoleResolver(walk.resolvedEntries) { path ->
                catching { walk.fileSystem.isDirectory(root / path) }.getOrDefault(false)
            }
            val resolved = ResolvedRoles(
                paths = paths.map { resolver.resolve(projectRelativePathOf(it, root)) },
                projectRoot = root.value,
            )
            if (args.format == ResolveRoleFormat.Json) {
                writeResolvedRolesJson(args.output, resolved)
                context.log("Wrote ${fileUri(absolutePathOf(args.output))} ")
            }
            resolved
        }

    /**
     * The arguments of [ResolveRole]: the paths to ask about, and whether to write JSON too.
     *
     * ## Example 1: in code
     * ```kt
     * ResolveRole.Args(path = listOf("feature/home/src/main/kotlin/HomeScreen.kt"))
     * ```
     *
     * ## Example 2: on the command line
     * ```sh
     * ./gradlew :architecture-test:katachiResolveRole --arg path=feature/home/src/main/kotlin/HomeScreen.kt
     * ```
     *
     * ## Example 3: as a default in `build.gradle.kts`
     * ```kts
     * katachi {
     *     processors {
     *         args("resolveRole") {
     *             arg("format", "json")
     *         }
     *     }
     * }
     * ```
     *
     * A `--arg` of the same name wins over the build script.
     *
     * @constructor Takes the paths to ask about.
     */
    @Serializable
    public data class Args(
        /**
         * The paths to ask about: relative to the project root, absolute under it, or `file://`
         * URIs. At least one is required; `--arg path=` separates several with commas.
         */
        val path: List<String> = emptyList(),
        /** Whether to only print the answer, or also write it as JSON to `output`. */
        val format: ResolveRoleFormat = ResolveRoleFormat.Text,
        /**
         * The file `format=json` writes; unused otherwise.
         *
         * Relative to the working directory (under Gradle, the module directory), or absolute.
         */
        val output: String = DEFAULT_RESOLVED_ROLES_OUTPUT,
    )
}
