package me.tbsten.katachi.check

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiCheckException
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * The baseline file could not be written.
 *
 * ## Example 1: read which file could not be written
 * ```kt
 * shouldThrow<KatachiBaselineWriteException> { projectArchitecture.assert() }.file
 * ```
 */
@ExperimentalKatachiApi
public class KatachiBaselineWriteException internal constructor(
    /** The file, as a `file:///...` URI. */
    public val file: String,
    cause: Throwable,
) : KatachiCheckException(
    message = """
        Could not write the baseline file $file: ${cause::class.qualifiedName}: ${cause.message?.lineSequence()?.firstOrNull().orEmpty()}
        Check that the directory exists and is writable, then run the update again.
    """.trimIndent(),
    cause = cause,
)

/**
 * One check class ran more than once in this test run against the same baseline file and found
 * different violations.
 *
 * The baseline files a check's entries under its class name alone, so two runs finding
 * different things would take turns deleting each other's entries. The later run throws this
 * before it writes anything.
 *
 * It happens when two `assert(...)` calls pass the same check class configured differently, or
 * when two definitions with different layouts name the same baseline file.
 *
 * ## Example 1: see which check was run two ways
 * ```kt
 * shouldThrow<KatachiBaselineCheckConflictException> { otherArchitecture.assert() }.check
 * ```
 */
@ExperimentalKatachiApi
public class KatachiBaselineCheckConflictException internal constructor(
    /** The fully qualified class name the check's entries are filed under. */
    public val check: String,
    /** The baseline file, as a `file:///...` URI. */
    public val file: String,
    /** Where `baseline(...)` was called for the definition of the later run. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = """
        Check $check ran more than once in this test run against baseline file $file, declared at $declaredAt, and found different violations.
        The baseline files a check's entries under its class name alone, so each run would report the other runs' entries as stale, and an update or a prune by one would delete them.
        This happens when two assert(...) calls pass the check configured differently, or when two definitions with different layouts share one baseline file.
        Pass every configuration of the check to a single assert(...) call, or give each definition a baseline file of its own with baseline("...").
    """.trimIndent(),
)
