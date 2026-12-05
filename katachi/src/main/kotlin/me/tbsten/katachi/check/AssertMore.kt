@file:JvmName("AssertKt")
@file:JvmMultifileClass

package me.tbsten.katachi.check

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.processor.ArchitectureProcessor

/**
 * [assert] with more checks than the layout one, all on the same walk of the project.
 *
 * [LayoutCheck] runs whether or not it is in the arguments, and passing it anyway changes
 * nothing: it is not run twice, so no violation is counted twice.
 *
 * A check that throws, or answers with a `Result.failure` other than a
 * [KatachiArchitectureAssertionError], does not end the run: it becomes one [UncheckedCheck]
 * naming the check and what it threw, and every other check still reports what it found.
 * `VirtualMachineError`, `LinkageError`, `InterruptedException` and `AssertionError` thrown out
 * of a check are never caught, and pass straight through.
 *
 * ## Example 1: run a check of your own alongside the layout check, in the one test
 * ```kt
 * class ProjectArchitectureTest {
 *     @Test
 *     fun `the project matches its declaration`() {
 *         projectArchitecture.assert(FileConstraintCheck())
 *     }
 * }
 * ```
 *
 * ## Example 2: several checks, and a longer report
 * ```kt
 * projectArchitecture.assert(FileConstraintCheck(), TodoCheck(), maxViolations = 20)
 * ```
 *
 * @param maxViolations the combined budget the message's error blocks and warning blocks
 *   share. `null` (the default) takes it from `-Dkatachi.maxViolations` -- `all`, or a whole
 *   number of 0 or more -- and from [DEFAULT_MAX_VIOLATIONS] when that is not given either. A
 *   value written here wins over the `-D`, which is then noted on standard error. The rest are
 *   counted on their section's own last line, and this is about the message only — the check
 *   always looks at everything.
 * @throws KatachiArchitectureAssertionError when anything that ran found something that fails
 *   it, a check that threw included.
 * @throws me.tbsten.katachi.dsl.KatachiProjectRootNotFoundException when no project root is found
 *   above the working directory.
 * @throws me.tbsten.katachi.dsl.KatachiGitUnavailableException when `files = gitTracked()` and
 *   the project is in a git repository (a `.git` at the project root or above it), but git
 *   cannot be run or does not answer for it.
 */
@ExperimentalKatachiApi
public fun Architecture.assert(
    check: ArchitectureProcessor<Unit, List<Violation>>,
    vararg more: ArchitectureProcessor<Unit, List<Violation>>,
    maxViolations: Int? = null,
): Unit {
    assertWith(RealFileSystem(), listOf(check) + more, maxViolations)
}

/**
 * Like [assert], and also hands back every violation of the run, warnings included, when it does
 * not throw.
 *
 * It throws exactly where [assert] throws, with the same message, and prints the same warnings
 * to standard error. A test that wants to fail on errors **and** look at the warnings calls
 * this once instead of walking the project twice. Each call looks at the project as it is now.
 *
 * Keep [assert] for a test function written with an expression body
 * (`fun test() = projectArchitecture.assert()`): with this function there, the test would
 * return a `List`, and JUnit does not run a test method that returns a value.
 *
 * ## Example 1: fail on errors, then require that there are no warnings either
 * ```kt
 * class ProjectArchitectureTest {
 *     @Test
 *     fun `the project matches its declaration, warnings included`() {
 *         projectArchitecture.assertNoErrors(FileConstraintCheck()) shouldBe emptyList()
 *     }
 * }
 * ```
 *
 * @param maxViolations the combined budget the message's error blocks and warning blocks
 *   share, as for [assert]: written here, else `-Dkatachi.maxViolations`, else
 *   [DEFAULT_MAX_VIOLATIONS].
 * @throws KatachiArchitectureAssertionError when the check found anything that fails it.
 * @throws me.tbsten.katachi.dsl.KatachiProjectRootNotFoundException when no project root is found
 *   above the working directory.
 * @throws me.tbsten.katachi.dsl.KatachiGitUnavailableException when `files = gitTracked()` and
 *   the project is in a git repository (a `.git` at the project root or above it), but git
 *   cannot be run or does not answer for it.
 * @return every violation of the run, sorted as the report sorts them: only warnings, or
 *   nothing, since any error throws instead.
 * @see assert
 * @see List.assertNoErrors
 */
@ExperimentalKatachiApi
public fun Architecture.assertNoErrors(maxViolations: Int? = null): List<Violation> =
    assertWith(RealFileSystem(), emptyList(), maxViolations)

/**
 * `assertNoErrors()` with more checks than the layout one, all on the same walk of the project.
 *
 * [LayoutCheck] runs whether or not it is in the arguments, exactly as for
 * `assert(check, vararg more)`.
 *
 * ## Example 1: one walk for the constraints, the errors and the warnings
 * ```kt
 * val warnings = projectArchitecture.assertNoErrors(FileConstraintCheck(), TodoCheck())
 * warnings.map { it.label } shouldNotContain "AmbiguousLayout"
 * ```
 *
 * @param maxViolations the combined budget the message's error blocks and warning blocks
 *   share, as for [assert]: written here, else `-Dkatachi.maxViolations`, else
 *   [DEFAULT_MAX_VIOLATIONS].
 * @throws KatachiArchitectureAssertionError when anything that ran found something that fails
 *   it, a check that threw included.
 * @throws me.tbsten.katachi.dsl.KatachiProjectRootNotFoundException when no project root is found
 *   above the working directory.
 * @throws me.tbsten.katachi.dsl.KatachiGitUnavailableException when `files = gitTracked()` and
 *   the project is in a git repository (a `.git` at the project root or above it), but git
 *   cannot be run or does not answer for it.
 * @return every violation of the run: only warnings, or nothing, since any error throws instead.
 */
@ExperimentalKatachiApi
public fun Architecture.assertNoErrors(
    check: ArchitectureProcessor<Unit, List<Violation>>,
    vararg more: ArchitectureProcessor<Unit, List<Violation>>,
    maxViolations: Int? = null,
): List<Violation> = assertWith(RealFileSystem(), listOf(check) + more, maxViolations)
