package me.tbsten.katachi.test.check.baseline

import kotlin.random.Random
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.UncheckedCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.BaselineKey
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.test.check.architectureOf

/*
 * The model of BaselineOperationSequenceSpec, widened to what a real project mixes: two check
 * classes and the layout check, violations keyed by path and by declaration, warnings, runs of
 * only some checks, runs where a check throws, and one check class split over two assert calls.
 */

internal enum class SeenKind { Todo, Unsatisfied, Warning }

/** A violation "the project" has, reported by check [check] (0 or 1). */
internal data class Seen(val check: Int, val kind: SeenKind, val path: String, val name: String, val line: Int)

private val constraintRole: Role = architectureOf { "domain".group { "UseCase".role { } } }.allRoles.single()

private val checkNames = listOf(SCRIPTED, OTHER_SCRIPTED)

private val sourcePaths = listOf("a.kt", "b.kt", "c/d.kt")

private val layoutFiles = listOf("x.md", "y.md", "z.md")

internal sealed interface Step {
    data class Add(val found: Seen) : Step
    data class Fix(val index: Int) : Step
    data class Shift(val index: Int, val line: Int) : Step
    data class Touch(val file: String) : Step
    data class Run(val mode: String, val checks: Set<Int>, val broken: Boolean) : Step
    data class Split(val seed: Int) : Step
}

internal fun randomStep(random: Random): Step = when (random.nextInt(10)) {
    0, 1, 2 -> Step.Add(
        Seen(
            check = random.nextInt(2),
            kind = SeenKind.entries.random(random),
            path = sourcePaths.random(random),
            name = listOf("Helper", "Other").random(random),
            line = random.nextInt(1, 50),
        ),
    )
    3 -> Step.Fix(random.nextInt(100))
    4 -> Step.Shift(random.nextInt(100), random.nextInt(1, 50))
    5 -> Step.Touch(layoutFiles.random(random))
    6 -> Step.Split(random.nextInt())
    else -> Step.Run(
        mode = listOf("update", "prune", "normal", "normal").random(random),
        checks = listOf(setOf(0), setOf(1), setOf(0, 1)).random(random),
        broken = random.nextInt(6) == 0,
    )
}

internal fun Seen.violation(): Violation = when (kind) {
    SeenKind.Todo -> ForeignViolation(path, label = "TodoRule")
    SeenKind.Warning -> ForeignViolation(path, label = "WarnRule", severity = Severity.Warning)
    SeenKind.Unsatisfied -> UnsatisfiedFileConstraint(
        path = path,
        declaration = name,
        line = line,
        role = constraintRole,
        constraintName = "is public",
        layoutPath = null,
        declaredAt = DeclarationSite("UseCaseRole.kt", 12),
    )
}

internal fun Seen.key(): BaselineKey? = when (kind) {
    SeenKind.Todo -> BaselineKey(check = checkNames[check], rule = "TodoRule", path = path)
    SeenKind.Unsatisfied -> BaselineKey(
        check = checkNames[check],
        rule = "UnsatisfiedFileConstraint",
        path = path,
        role = constraintRole.qualifiedName,
        constraint = "is public",
        declaration = name,
    )
    SeenKind.Warning -> null
}

private fun Seen.describe(): String = "[${violation().label}] $path"

private fun layoutKey(file: String) = BaselineKey(check = LAYOUT, rule = "UnexpectedFile", path = file)

internal sealed interface Verdict {
    object Green : Verdict { override fun toString() = "Green" }
    object NotFound : Verdict { override fun toString() = "NotFound" }
    data class Failed(val reported: List<String>) : Verdict
}

/** Everything that "the project" is at one moment. */
internal class Project {
    val found = mutableListOf<Seen>()
    val files = sortedSetOf<String>()

    /** Every item a run of [checks] sees: its description, and its key when it has one. */
    fun items(checks: Set<Int>): List<Pair<String, BaselineKey?>> =
        files.map { "[UnexpectedFile] $it" to layoutKey(it) } +
            found.filter { it.check in checks }.map { it.describe() to it.key() }
}

private fun counts(items: List<Pair<String, BaselineKey?>>): Map<BaselineKey, Int> =
    items.mapNotNull { it.second }.groupingBy { it }.eachCount()

private fun ranNames(checks: Set<Int>): Set<String> = checks.map { checkNames[it] }.toSet() + LAYOUT

/** The model's verdict for an ordinary run of [checks] against [ledger]. */
internal fun baselineMultiCheckSequenceExpectedRun(ledger: Map<BaselineKey, Int>, project: Project, checks: Set<Int>, broken: Boolean): Verdict {
    val items = project.items(checks)
    val found = counts(items)
    val errors = mutableListOf<String>()
    val reported = mutableListOf<String>()
    for ((description, key) in items) {
        if (key == null) {
            reported += description
        } else if (found.getValue(key) > (ledger[key] ?: 0)) {
            reported += description
            errors += description
        }
    }
    if (!broken) {
        for ((key, allowed) in ledger) {
            val count = found[key] ?: 0
            if (key.check in ranNames(checks) && count < allowed) {
                val stale = "[StaleBaselineEntry] ${key.path} ${key.rule} $allowed $count"
                reported += stale
                errors += stale
            }
        }
    }
    return if (errors.isEmpty() && !broken) Verdict.Green else Verdict.Failed(reported.sorted())
}

private fun describe(violations: List<Violation>): List<String> = violations
    .filterNot { it is UncheckedCheck }
    .map { if (it is StaleBaselineEntry) "[StaleBaselineEntry] ${it.path} ${it.rule} ${it.allowed} ${it.found}" else "[${it.label}] ${it.path}" }
    .sorted()
