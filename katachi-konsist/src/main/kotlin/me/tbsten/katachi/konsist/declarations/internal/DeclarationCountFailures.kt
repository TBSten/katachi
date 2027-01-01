package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.dsl.FileConstraintReason

internal fun missingDeclarationFailure(finding: MissingDeclaration, path: String): FileConstraintFailure {
    val (rule, list) = finding.rule to finding.list
    val container = list.container
    return FileConstraintFailure(
        file = path,
        declaration = list.qualified(rule.name.written),
        line = null,
        reasons = buildList {
            add(FileConstraintReason(MISSING_HEADING, renderRule(rule) + inContainer(list)))
            if (rule.count != null) add(tooFewReason(rule, list))
            finding.found?.let { found ->
                add(FileConstraintReason("Found", renderFact(found) + (found.line?.let { " (line $it)" } ?: "")))
            }
        },
        howToFix = finding.found?.let { found -> foundFixes(found, rule) } ?: if (rule.count != null) {
            tooFewFixes(rule, list)
        } else {
            listOf(
                FileConstraintFix(if (container == null) "Declare it in this file" else "Declare it in ${renderContainer(container)}"),
                notRequiredFix(rule),
            )
        },
        ruleDeclaredAt = rule.declaredAt,
    )
}

internal fun missingAnythingElseFailure(finding: MissingAnythingElse, path: String): FileConstraintFailure {
    val (rule, list) = finding.rule to finding.list
    return FileConstraintFailure(
        file = path,
        declaration = list.qualified(nameOf(rule)),
        line = null,
        reasons = listOf(
            FileConstraintReason(MISSING_HEADING, renderAnythingElse(rule) + inContainer(list)),
            tooFewReason(rule, list),
        ),
        howToFix = tooFewFixes(rule, list),
        ruleDeclaredAt = rule.declaredAt,
    )
}

private fun tooFewReason(entry: DeclarationListEntry, list: DeclarationListContext): FileConstraintReason =
    FileConstraintReason(COUNT_HEADING, "${list.matchedBy(entry)} found, at least ${entry.minCount} expected")

private fun tooFewFixes(entry: DeclarationListEntry, list: DeclarationListContext): List<FileConstraintFix> = listOf(
    FileConstraintFix(
        "Declare ${entry.minCount - list.matchedBy(entry)} more of them " +
            (list.container?.let { "in ${renderContainer(it)}" } ?: "in this file"),
    ),
    FileConstraintFix("Or lower the minimum of the .count(...) at ${entry.declaredAt}"),
)

// What the baseline keys the failure by, so it leaves the count out: changing it must not make a recorded violation a new one.
private fun nameOf(entry: DeclarationListEntry): String = when (entry) {
    is DeclarationRule -> entry.name.written
    is AnythingElseRule -> renderAnythingElseLine(entry.alternatives, prohibited = false)
}

internal fun tooManyDeclarationsFailure(finding: TooManyDeclarations, path: String): FileConstraintFailure {
    val (entry, list) = finding.entry to finding.list
    val container = list.container
    val extra = finding.matches.size - finding.max
    return FileConstraintFailure(
        file = path,
        declaration = list.qualified(nameOf(entry)),
        // The first declaration past the limit, as the ones before it are within it.
        line = finding.matches[finding.max].line,
        reasons = listOf(
            FileConstraintReason(TOO_MANY_HEADING, renderEntry(entry) + inContainer(list)),
            FileConstraintReason(COUNT_HEADING, "${finding.matches.size} found, at most ${finding.max} allowed"),
            FileConstraintReason("Found", finding.matches.joinToString(", ") { it.name + (it.line?.let { line -> " (line $line)" } ?: "") }),
        ),
        howToFix = buildList {
            add(FileConstraintFix("Remove $extra of them from " + if (container == null) "this file" else renderContainer(container)))
            if (entry is AnythingElseRule) {
                add(FileConstraintFix("Or write a line of its own for what belongs here: a declaration another line allows is not counted"))
            }
            add(FileConstraintFix("Or raise the maximum of the .count(...) at ${entry.declaredAt}"))
        },
        ruleDeclaredAt = entry.declaredAt,
    )
}
