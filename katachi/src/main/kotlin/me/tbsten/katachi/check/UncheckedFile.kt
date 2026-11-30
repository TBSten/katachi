package me.tbsten.katachi.check

/**
 * A file the check failed at, so nothing is known about it.
 *
 * The check keeps going past one of these, so only this one path is lost; the rest of the
 * report is still complete.
 *
 * ## Example 1: list the files a run could not look at
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * failure.violations.filterIsInstance<UncheckedFile>().map { it.path }
 * ```
 *
 * ## Example 2: read what went wrong before reporting it as a katachi bug
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * failure.violations.filterIsInstance<UncheckedFile>().forEach {
 *     println("${it.path}: ${it.cause}")
 * }
 * ```
 */
public class UncheckedFile internal constructor(
    override val path: String,
    /** What was thrown while the file was being checked. */
    public val cause: Throwable,
) : Violation {
    override val kind: ViolationKind get() = ViolationKind.Failed
    override val severity: Severity get() = Severity.Error
    override val label: String get() = "UncheckedFile"
    /** `[<label>] <path>`, for a log line or a test failure message. */
    override fun toString(): String = "[$label] $path"
}

/**
 * What a directory was being read for when it threw, and therefore what was lost with it.
 *
 * A run reads a directory twice, once to find the Gradle modules and once to check the layout,
 * and the two failures lose different things.
 *
 * ## Example 1: tell an unreadable directory from one whose modules went unfound
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * failure.violations.filterIsInstance<UncheckedDirectory>().map { it.reason } shouldBe
 *     listOf(UncheckedDirectoryReason.NotWalked)
 * ```
 */
public enum class UncheckedDirectoryReason {
    /** The walk failed at the directory, so nothing below it was checked. */
    NotWalked,

    /**
     * The search for Gradle modules failed at the directory, so a module wildcard may match fewer
     * modules than the project has.
     *
     * What the layout check found below it is unaffected.
     */
    ModulesNotDiscovered,
}

/**
 * A directory the check failed at, so part of what it would have said is unknown.
 *
 * Reported instead of everything inside it, the way [UnexpectedDirectory] is; its siblings are
 * unaffected. [reason][UncheckedDirectory.reason] says how much was lost.
 *
 * ## Example 1: list the directories a run could not look into
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * failure.violations.filterIsInstance<UncheckedDirectory>().map { it.path }
 * ```
 *
 * ## Example 2: read what went wrong before reporting it as a katachi bug
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * failure.violations.filterIsInstance<UncheckedDirectory>().forEach {
 *     println("${it.path} (${it.reason}): ${it.cause}")
 * }
 * ```
 */
public class UncheckedDirectory internal constructor(
    override val path: String,
    /** Which of the two readings of the directory failed. See [UncheckedDirectoryReason]. */
    public val reason: UncheckedDirectoryReason,
    /** What was thrown while the directory was being checked. */
    public val cause: Throwable,
) : Violation {
    override val kind: ViolationKind get() = ViolationKind.Failed
    override val severity: Severity get() = Severity.Error
    override val label: String get() = "UncheckedDirectory"
    /** `[<label>] <path>`, for a log line or a test failure message. */
    override fun toString(): String = "[$label] $path"
}
