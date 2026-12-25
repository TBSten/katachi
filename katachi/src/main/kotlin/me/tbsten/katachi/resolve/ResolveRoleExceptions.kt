package me.tbsten.katachi.resolve

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiCheckException
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri

/**
 * [ResolveRole] was run without a path to ask about.
 *
 * ## Example 1: a run that names no path
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.resolve.KatachiResolveRoleNoPathException
 * import me.tbsten.katachi.resolve.ResolveRole
 *
 * shouldThrow<KatachiResolveRoleNoPathException> {
 *     projectArchitecture.process(ResolveRole, ResolveRole.Args()).getOrThrow()
 * }
 * ```
 *
 * @see ResolveRole
 */
@ExperimentalKatachiApi
public class KatachiResolveRoleNoPathException internal constructor() : KatachiDeclarationException(
    message = buildString {
        appendLine("katachiResolveRole was given no path to resolve.")
        appendLine("It answers which roles' layout { } allows a path, so it needs at least one.")
        append(
            "Pass one relative to the project root with `--arg path=<path>`, or several separated " +
                "by commas: `--arg path=<path>,<path>`.",
        )
    },
)

/**
 * A path given to [ResolveRole] lies outside the project root, where no `layout { }` reaches.
 *
 * ## Example 1: a path that climbs out of the project
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.resolve.KatachiResolveRolePathOutsideProjectException
 * import me.tbsten.katachi.resolve.ResolveRole
 *
 * val failure = shouldThrow<KatachiResolveRolePathOutsideProjectException> {
 *     projectArchitecture.process(ResolveRole, ResolveRole.Args(path = listOf("../other/Main.kt"))).getOrThrow()
 * }
 * println("${failure.path} is not under ${failure.projectRoot}")
 * ```
 *
 * @see ResolveRole
 */
@ExperimentalKatachiApi
public class KatachiResolveRolePathOutsideProjectException internal constructor(
    /** The path, exactly as `--arg path=` spelled it. */
    public val path: String,
    /** The absolute path of the project root the path was read against. */
    public val projectRoot: String,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("--arg path=$path is outside the project root ${fileUri(projectRoot)} .")
        appendLine("Roles are declared for the paths under the project root, so no layout { } can allow it.")
        append("Pass a path relative to the project root, or an absolute path under it.")
    },
)

/**
 * [ResolveRole] could not write its JSON file.
 *
 * Nothing about the definition or the path is wrong: the directory could not be created, the
 * disk is full, or the path names a directory. The file that was there before, if any, is left
 * as it was.
 *
 * ## Example 1: say where a failing run was writing
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.resolve.KatachiResolveRoleIoException
 * import me.tbsten.katachi.resolve.ResolveRole
 * import me.tbsten.katachi.resolve.ResolveRoleFormat
 *
 * val failure = shouldThrow<KatachiResolveRoleIoException> {
 *     projectArchitecture.process(
 *         ResolveRole,
 *         ResolveRole.Args(path = listOf("README.md"), format = ResolveRoleFormat.Json, output = "/nowhere/roles.json"),
 *     ).getOrThrow()
 * }
 * println("could not write ${failure.output}")
 * ```
 *
 * @see ResolveRole
 */
@ExperimentalKatachiApi
public class KatachiResolveRoleIoException internal constructor(
    /** The file being written, exactly as `--arg output=` spelled it. */
    public val output: String,
    cause: Throwable,
) : KatachiCheckException(
    message = buildString {
        appendLine("Cannot write the resolved roles to ${fileUri(absolutePathOf(output))} .")
        appendLine("The filesystem refused it: ${cause::class.simpleName}: ${cause.message}")
        append(
            "Check that --arg output= names a file this process may write. A relative path is " +
                "resolved against the directory the processor was started in, which under " +
                "Gradle is the module the task belongs to.",
        )
    },
    cause = cause,
)
