package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.*
import me.tbsten.katachi.check.DEFAULT_MAX_VIOLATIONS
import me.tbsten.katachi.dsl.files.FsPath

internal const val STEP: String = "  "

/**
 * The violations, written out for the standard output of a test.
 *
 * ASCII only, one block per violation, every path a `file:///...` URI, and the counts on the
 * first line. The text has three shapes:
 * - **Any error present** — the usual failure report (summary, error blocks, the error
 *   truncation line, the sentences saying what could not be checked), and — if there are any —
 *   a Warning section appended after it.
 * - **No errors, but warnings** — the Warning section alone. Nothing failed, so there is no
 *   failure summary to hang it under.
 * - **Neither** — an empty string.
 *
 *
 * @param maxViolations how many error and warning blocks this writes out, together. When both
 *   severities are present, warnings take at least one block and at most a quarter; the summary
 *   counts every error either way.
 * @param projectRoot what the violations' relative paths are resolved against to print them as
 *   `file:///...` URIs. `null` prints them as the violations carry them, relative to the root.
 */
internal fun List<Violation>.report(
    maxViolations: Int = DEFAULT_MAX_VIOLATIONS,
    projectRoot: FsPath? = null,
): String {
    val errors = filter { it.severity == Severity.Error }
    val warnings = filter { it.severity == Severity.Warning }
    if (errors.isEmpty() && warnings.isEmpty()) return ""

    val budget = maxViolations.coerceAtLeast(0)
    // Warnings draw from the same budget as errors, not a budget of their own: a report may
    // never spell out more than `maxViolations` blocks in total. When one severity is absent,
    // the other gets the whole budget, exactly as any single-severity list always has. When
    // both are present, warnings take a slice capped at a quarter of the budget — never fewer
    // than one block, so a report full of errors cannot crowd every warning out, and never
    // more than there are warnings to show — and errors take the rest.
    val warningBudget = when {
        budget <= 0 -> 0
        errors.isEmpty() -> minOf(warnings.size, budget)
        else -> minOf(warnings.size, maxOf(1, budget / 4))
    }
    val errorBudget = budget - warningBudget
    // One wrong directory name fails every file under it; they share a block so they do not spend the whole budget.
    val (errorBlocks, errorGroups) = errors.sharingBlocks()
    val shownErrors = shownIndicesOf(errorBlocks, errorBudget).map { errorBlocks[it] }
    val shownWarnings = shownIndicesOf(warnings, warningBudget).map { warnings[it] }

    return buildString {
        if (errors.isNotEmpty()) {
            append(summaryLine(errors, warnings.size))
            for (violation in shownErrors) {
                append("\n\n")
                val sharing = (violation as? CaptureMismatch)?.let { errorGroups[it] }.orEmpty()
                append((blockOf(violation, projectRoot?.value) + sharedFilesLines(sharing, projectRoot?.value)).joinToString("\n"))
            }
            truncationLine(errorBlocks, shownErrors, noun = "", withBreakdown = true)?.let {
                append("\n\n$it\n$STEP$TRUNCATION_HINT")
            }
            // After the truncation line, and outside it: these are the only sentences saying
            // the result is partial, and a reader who does not see them is entitled to believe
            // every path, constraint and check was looked at. Cutting them away with the
            // blocks would make the report lie.
            for (line in uncheckedLines(errors)) append("\n\n$line")
        }
        if (warnings.isNotEmpty()) {
            if (errors.isNotEmpty()) append("\n\n")
            append(warningHeading(warnings.size))
            for (violation in shownWarnings) {
                append("\n\n")
                append(blockOf(violation, projectRoot?.value).joinToString("\n"))
            }
            truncationLine(warnings, shownWarnings, noun = " warnings", withBreakdown = false)
                ?.let { append("\n\n$it\n$STEP$TRUNCATION_HINT") }
        }
    }
}

internal fun List<Violation>.reportWithTrailer(
    maxViolations: Int,
    projectRoot: FsPath?,
    trailer: List<String>,
): String {
    val report = report(maxViolations, projectRoot)
    if (trailer.isEmpty()) return report
    return if (report.isEmpty()) trailer.joinToString("\n") else report + "\n\n" + trailer.joinToString("\n")
}

private fun shownIndicesOf(violations: List<Violation>, max: Int): List<Int> {
    val indicesByKind = violations.indices.groupBy { violations[it].kind }
    val quota = ViolationKind.entries.associateWith { 0 }.toMutableMap()
    var budget = max

    for (kind in ViolationKind.entries) {
        if (budget <= 0) break
        if (indicesByKind[kind].isNullOrEmpty()) continue
        quota[kind] = 1
        budget--
    }

    while (budget > 0) {
        var grew = false
        for (kind in ViolationKind.entries) {
            if (budget <= 0) break
            val available = indicesByKind[kind]?.size ?: 0
            val current = quota.getValue(kind)
            if (current < available) {
                quota[kind] = current + 1
                budget--
                grew = true
            }
        }
        // Every present kind is fully shown; a larger max cannot add more.
        if (!grew) break
    }

    return ViolationKind.entries
        .flatMap { kind -> indicesByKind[kind].orEmpty().take(quota.getValue(kind)) }
        .sorted()
}

// The warning count stays outside the per-kind breakdown, which explains why the run failed.
private fun summaryLine(errors: List<Violation>, warningCount: Int): String {
    val counted = ViolationKind.entries
        .map { kind -> kind to errors.count { it.kind == kind } }
        .filter { (_, count) -> count > 0 }
        .joinToString(", ") { (kind, count) -> "$kind: $count" }
    val total = "${errors.size} ${if (errors.size == 1) "violation" else "violations"}"
    val base = if (counted.isEmpty()) "Katachi check failed: $total" else "Katachi check failed: $total ($counted)"
    return if (warningCount > 0) {
        "$base, $warningCount ${if (warningCount == 1) "warning" else "warnings"}"
    } else {
        base
    }
}

// The second sentence stays the same for any count, on purpose.
private fun warningHeading(count: Int): String {
    val noun = if (count == 1) "warning" else "warnings"
    return "Katachi check found $count $noun. Warnings never fail the check."
}

private fun truncationLine(
    all: List<Violation>,
    shown: List<Violation>,
    noun: String,
    withBreakdown: Boolean
): String? {
    val hiddenByKind = ViolationKind.entries
        .associateWith { kind -> all.count { it.kind == kind } - shown.count { it.kind == kind } }
        .filterValues { it > 0 }
    val hidden = hiddenByKind.values.sum()
    if (hidden <= 0) return null
    // A breakdown only earns its place when more than one kind is hiding something; with a
    // single kind hidden it would just repeat the count already on this line.
    val breakdown = if (withBreakdown && hiddenByKind.size > 1) {
        ": " + hiddenByKind.entries.joinToString(", ") { "${it.key} ${it.value}" }
    } else {
        ""
    }
    return "Showing first ${shown.size}$noun ($hidden more$breakdown)"
}

private fun uncheckedLines(violations: List<Violation>): List<String> = buildList {
    val files = violations.count { it is UncheckedFile }
    val directories = violations.count { it is UncheckedDirectory }
    val paths = files + directories
    if (paths > 0) {
        val noun = when {
            directories == 0 -> if (files == 1) "file" else "files"
            files == 0 -> if (directories == 1) "directory" else "directories"
            else -> "paths"
        }
        add("$paths $noun could not be checked.")
    }
    val constraints = violations.count { it is UncheckedFileConstraint }
    if (constraints > 0) {
        add("$constraints ${if (constraints == 1) "constraint" else "constraints"} could not be evaluated.")
    }
    val checks = violations.count { it is UncheckedCheck }
    if (checks > 0) add("$checks ${if (checks == 1) "check" else "checks"} could not be run.")
}
