@file:JvmName("AssertKt")
@file:JvmMultifileClass

package me.tbsten.katachi.check

import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.check.internal.reportWithTrailer
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.internal.RealFileSystem

/**
 * How many blocks `assert()` prints when neither the test nor `-Dkatachi.maxViolations` says
 * otherwise.
 *
 * ## Example 1: show twice as many blocks as `assert()` shows by default
 * ```kt
 * projectArchitecture.assert(maxViolations = DEFAULT_MAX_VIOLATIONS * 2)
 * ```
 */
public const val DEFAULT_MAX_VIOLATIONS: Int = 10

/**
 * The failure `assert()` throws.
 *
 * It extends [AssertionError] and nothing else, so JUnit 4, JUnit 5 and kotest all treat it
 * as a failed test without katachi depending on any of them.
 *
 * ## Example 1: Inspecting the violations after catching the failure
 *
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert()
 * }
 * val paths = failure.violations.map { it.path }
 * ```
 */
public class KatachiArchitectureAssertionError internal constructor(
    /**
     * Every violation of the run, including the ones the message left out. With a baseline,
     * what it held back is not here, and its stale entries are.
     */
    public val violations: List<Violation>,
    maxViolations: Int,
    projectRoot: FsPath? = null,
    trailer: List<String> = emptyList(),
) : AssertionError(violations.reportWithTrailer(maxViolations, projectRoot, trailer))

/**
 * Checks the project against this definition and fails the calling test if anything is off.
 *
 * One call, one test: the report holds every violation, so one run is enough to see them all.
 * This overload runs [LayoutCheck] alone; the overload taking checks runs those on the same walk.
 *
 * ## Example 1: Writing the one test that checks the project
 *
 * Write one test that calls `assert()`. That is the only thing a project adopting katachi
 * has to write.
 *
 * ```kt
 * class ProjectArchitectureTest {
 *     @Test
 *     fun `the project matches its declaration`() {
 *         projectArchitecture.assert()
 *     }
 * }
 * ```
 *
 * ## Example 2: show every violation without touching the test
 *
 * The message is cut to [DEFAULT_MAX_VIOLATIONS] blocks unless the test says otherwise, and the
 * test does not have to: with katachi's Gradle plugin applied, a `-D` on the Gradle command
 * line reaches the test JVM. `all` shows every block; a whole number shows that many.
 *
 * ```sh
 * ./gradlew test -Dkatachi.maxViolations=all
 * ```
 *
 * ## Example 3: the same without the Gradle plugin
 *
 * A test JVM does not see the `-D` of the Gradle command line by itself, so hand it on.
 *
 * ```kt
 * tasks.test {
 *     providers.systemProperty("katachi.maxViolations").orNull?.let { systemProperty("katachi.maxViolations", it) }
 * }
 * ```
 *
 * @param maxViolations the combined budget the message's error blocks and warning blocks
 *   share. `null` (the default) takes it from `-Dkatachi.maxViolations` -- `all`, or a whole
 *   number of 0 or more -- and from [DEFAULT_MAX_VIOLATIONS] when that is not given either. A
 *   value written here wins over the `-D`, which is then noted on standard error. The rest are
 *   counted on their section's own last line, and this is about the message only — the check
 *   always looks at everything.
 * @throws KatachiArchitectureAssertionError when the check found anything that fails it.
 * @throws me.tbsten.katachi.dsl.KatachiProjectRootNotFoundException when no project root is found
 *   above the working directory.
 * @throws me.tbsten.katachi.dsl.KatachiGitUnavailableException when `files = gitTracked()` and
 *   the project is in a git repository (a `.git` at the project root or above it), but git
 *   cannot be run or does not answer for it.
 * @featured
 */
public fun Architecture.assert(maxViolations: Int? = null): Unit {
    assertWith(RealFileSystem(), emptyList(), maxViolations)
}
