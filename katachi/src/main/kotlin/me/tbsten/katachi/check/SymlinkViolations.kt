package me.tbsten.katachi.check

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.Role

/**
 * Something other than the symbolic link a role declared with `symlink()` is at its path.
 *
 * Most often a copy: an editor, an archive or `git` on Windows wrote a plain file where the link
 * was, and the two copies now drift apart. [found][SymlinkMismatch.found] says what is there. A
 * link that does not exist at all is a [MissingFile].
 *
 * A path without a wildcard is reported even when another declaration allows what is there. Under
 * a wildcard, a file another declaration allows is that declaration's file.
 *
 * ## Example 1: list what is in place of the links
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * failure.violations.filterIsInstance<SymlinkMismatch>().map { it.path to it.found }
 * ```
 *
 * ## Example 2: list the links that point to the wrong place
 * ```kt
 * failure.violations.filterIsInstance<SymlinkMismatch>()
 *     .filter { it.found == SymlinkMismatchFound.OtherTarget }
 *     .map { "${it.path}: ${it.actualTarget}, not ${it.expectedTarget}" }
 * ```
 */
public class SymlinkMismatch internal constructor(
    override val path: String,
    /** The role that declared the link. */
    public val role: Role,
    /** Where in the `layout { }` block it was declared. */
    public val declaredAt: DeclarationSite,
    /** What is at [path][SymlinkMismatch.path] in place of the declared link. */
    public val found: SymlinkMismatchFound,
    /** The `to` of the declaration, as written, or `null` when it accepts any target. */
    public val expectedTarget: String?,
    /**
     * Where the link points, relative to the project root when it is inside the project and
     * absolute otherwise. `null` when [path][SymlinkMismatch.path] is no link.
     */
    public val actualTarget: String?,
) : Violation {
    override val kind: ViolationKind get() = ViolationKind.Unexpected
    override val severity: Severity get() = Severity.Error
    override val label: String get() = "SymlinkMismatch"
    /** `[<label>] <path>`, for a log line or a test failure message. */
    override fun toString(): String = "[$label] $path"
}

/**
 * What a [SymlinkMismatch] found in place of the declared link.
 *
 * ## Example 1: count the links that were replaced by a copy
 * ```kt
 * failure.violations.filterIsInstance<SymlinkMismatch>().count {
 *     it.found == SymlinkMismatchFound.PlainFile || it.found == SymlinkMismatchFound.Directory
 * }
 * ```
 */
public enum class SymlinkMismatchFound {
    /** A plain file. */
    PlainFile,

    /** A directory. */
    Directory,

    /** A link that points where it should, with nothing there. */
    BrokenLink,

    /** A link that points somewhere other than the declaration says, whether or not anything is there. */
    OtherTarget,
}
