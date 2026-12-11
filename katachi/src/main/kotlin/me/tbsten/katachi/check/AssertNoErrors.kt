@file:JvmName("AssertKt")
@file:JvmMultifileClass

package me.tbsten.katachi.check

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.internal.assertWith
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.processor.ArchitectureProcessor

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
