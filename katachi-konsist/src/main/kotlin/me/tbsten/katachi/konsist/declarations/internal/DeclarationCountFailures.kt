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
            if (rule.count != null) add(FileConstraintReason(COUNT_HEADING, "${finding.matched} found, at least ${rule.minCount} expected"))
            finding.found?.let { found ->
                add(FileConstraintReason("Found", renderFact(found) + (found.line?.let { " (line $it)" } ?: "")))
            }
        },
        howToFix = finding.found?.let { found -> foundFixes(found, rule) } ?: if (rule.count != null) {
            val more = rule.minCount - finding.matched
            listOf(
                FileConstraintFix(
                    "Declare $more more of them " + if (container == null) "in this file" else "in ${renderContainer(container)}",
                ),
                FileConstraintFix("Or lower the minimum of the .count(...) at ${rule.declaredAt}"),
            )
        } else {
            listOf(
                FileConstraintFix(if (container == null) "Declare it in this file" else "Declare it in ${renderContainer(container)}"),
                notRequiredFix(rule),
            )
        },
        ruleDeclaredAt = rule.declaredAt,
    )
}

internal fun tooManyDeclarationsFailure(finding: TooManyDeclarations, path: String): FileConstraintFailure {
    val (rule, list) = finding.rule to finding.list
    val container = list.container
    val extra = finding.matches.size - finding.max
    return FileConstraintFailure(
        file = path,
        declaration = list.qualified(rule.name.written),
        // The first declaration past the limit, as the ones before it are within it.
        line = finding.matches[finding.max].line,
        reasons = listOf(
            FileConstraintReason(TOO_MANY_HEADING, renderRule(rule) + inContainer(list)),
            FileConstraintReason(COUNT_HEADING, "${finding.matches.size} found, at most ${finding.max} allowed"),
            FileConstraintReason("Found", finding.matches.joinToString(", ") { it.name + (it.line?.let { line -> " (line $line)" } ?: "") }),
        ),
        howToFix = listOf(
            FileConstraintFix(
                "Remove $extra of them from " + if (container == null) "this file" else renderContainer(container),
            ),
            FileConstraintFix("Or raise the maximum of the .count(...) at ${rule.declaredAt}"),
        ),
        ruleDeclaredAt = rule.declaredAt,
    )
}
