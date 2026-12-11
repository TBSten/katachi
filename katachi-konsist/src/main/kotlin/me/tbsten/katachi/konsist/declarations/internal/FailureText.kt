package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.FileConstraintAllowedList
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.dsl.FileConstraintReason

// A failure's `declaration` is what the baseline keys it by, so it never holds a line number.

internal const val NOT_ALLOWED_HEADING: String = "Not allowed"

internal const val MISSING_HEADING: String = "Missing"

internal const val TOO_MANY_HEADING: String = "Too many"

internal const val COUNT_HEADING: String = "Count"

private val NOTHING_WRITTEN_NOTE: FileConstraintReason = FileConstraintReason(
    "Note",
    "ktFileContent { } wrote no line for this file, so nothing is allowed in it " +
        "(a condition in the block, such as if (fileName ...), may have left it out)",
)

internal fun failuresOf(findings: List<KtFileFinding>, path: String, rules: FileRules): List<FileConstraintFailure> {
    val opened = mutableListOf<OpeningKey>()
    return findings.mapIndexed { index, finding ->
        val key = openingKeyOf(finding, rules)
        val opening = key == null || opened.none { it.sameAs(key) }
        if (key != null && opening) opened += key
        val failure = failureOf(finding, path, rules, opening)
        if (index == 0 && rules.isEmpty) failure.copy(reasons = failure.reasons + NOTHING_WRITTEN_NOTE) else failure
    }
}

private class OpeningKey(val lines: Any, val containers: List<String>) {
    fun sameAs(other: OpeningKey): Boolean = lines === other.lines && containers == other.containers
}

private fun openingKeyOf(finding: KtFileFinding, rules: FileRules): OpeningKey? = when (finding) {
    is UnexpectedDeclaration -> OpeningKey(finding.list.rules, finding.list.containers.map { it.name })
    is UnexpectedImport -> OpeningKey(rules.imports, emptyList())
    else -> null
}

private fun failureOf(finding: KtFileFinding, path: String, rules: FileRules, opening: Boolean): FileConstraintFailure = when (finding) {
    is UnexpectedDeclaration -> unexpectedDeclarationFailure(finding, path, opening)
    is ProhibitedDeclaration -> prohibitedDeclarationFailure(finding, path)
    is MismatchedDeclaration -> mismatchedDeclarationFailure(finding, path)
    is MissingDeclaration -> missingDeclarationFailure(finding, path)
    is TooManyDeclarations -> tooManyDeclarationsFailure(finding, path)
    is UnexpectedImport -> unexpectedImportFailure(finding, path, rules.declaredAt, nothingWritten = rules.imports.isEmpty(), opening)
    is ProhibitedImport -> prohibitedImportFailure(finding, path)
    is UnexpectedPackage -> unexpectedPackageFailure(finding, path, rules.declaredAt)
    is ProhibitedPackage -> prohibitedPackageFailure(finding, path)
    is UnexpectedFileAnnotation -> unexpectedFileAnnotationFailure(finding, path, rules.declaredAt)
    is ProhibitedFileAnnotation -> prohibitedFileAnnotationFailure(finding, path)
    is MissingActual -> missingActualFailure(finding, path)
}

private fun unexpectedDeclarationFailure(finding: UnexpectedDeclaration, path: String, opening: Boolean): FileConstraintFailure {
    val (fact, list) = finding.fact to finding.list
    val site = list.rules.declaredAt
    val container = list.container
    val fixes = buildList {
        if (opening) {
            nothingWrittenFix(list)?.let(::add)
            if (list.rules.allowsOnlyByNot()) add(onlyNotLinesFix("declarations", site, "allow(anythingElse)"))
        }
        // Renaming is only offered for the file's own declarations: a member is more often in the
        // wrong place than misnamed, and the remaining fixes say so. A name that is a pattern
        // (`*Action`, `{Alpha,Beta}`) is no name to rename to.
        if (container == null) {
            finding.unclaimed.singleOrNull()
                ?.takeIf { rule -> !rule.name.hasWildcard && rule.shapes.any { it.kind == fact.kind } }
                ?.let { add(FileConstraintFix("Rename it to ${it.name.written}")) }
        }
        list.rules.anythingElse.firstOrNull { it.allowsOnlyVisibilities() }?.let { rule ->
            val visibility = rule.alternatives.first().modifiers.single().keyword
            add(FileConstraintFix("Make it $visibility: ${renderAnythingElse(rule)} is allowed here"))
        }
        // A property of the primary constructor cannot be moved out of its class, and neither can an override: it is
        // the class's answer to a member of its supertype.
        when {
            container == null -> add(FileConstraintFix("Move it to a file of another role"))
            !fact.inConstructor && ModifierName.Override !in fact.modifiers ->
                add(FileConstraintFix("Move it out of ${renderContainer(container)}"))
        }
        add(
            when {
                container == null -> allowItFix(site, allowLineOf(fact))
                // One line to paste, so that two members of a class line without { } go into one { }.
                list.rules.withoutBody -> FileConstraintFix(
                    "Allow it in the { } of the line at $site, giving the line one if it has none:",
                    code = listOf(allowLineOf(fact)),
                )
                else -> FileConstraintFix("Allow it in the { } of the line at $site:", code = listOf(allowLineOf(fact)))
            },
        )
    }
    return FileConstraintFailure(
        file = path,
        declaration = list.qualified(fact),
        line = fact.line,
        reasons = listOf(FileConstraintReason(NOT_ALLOWED_HEADING, renderFact(fact) + inContainer(list))),
        allowed = FileConstraintAllowedList(headingOf(list), allowedEntriesOf(list)),
        howToFix = fixes,
        ruleDeclaredAt = site,
    )
}

private fun prohibitedDeclarationFailure(finding: ProhibitedDeclaration, path: String): FileConstraintFailure {
    val (fact, rule) = finding.fact to finding.rule
    return FileConstraintFailure(
        file = path,
        declaration = finding.list.qualified(fact),
        line = fact.line,
        reasons = listOf(
            FileConstraintReason(NOT_ALLOWED_HEADING, renderFact(fact) + inContainer(finding.list)),
            FileConstraintReason("Prohibited by", renderRule(rule)),
        ),
        howToFix = listOf(
            FileConstraintFix("Remove it or rename it"),
            exceptFixWithCode(
                "If it is fine here, exclude it from the prohibited line at ${rule.declaredAt}:",
                ".except(${namePatternLiteral(fact.name)})",
            ),
        ),
        ruleDeclaredAt = rule.declaredAt,
    )
}

private fun mismatchedDeclarationFailure(finding: MismatchedDeclaration, path: String): FileConstraintFailure {
    val (fact, rule) = finding.fact to finding.rule
    val expected = renderRule(rule)
    return FileConstraintFailure(
        file = path,
        declaration = finding.list.qualified(fact),
        line = fact.line,
        reasons = listOf(
            FileConstraintReason(NOT_ALLOWED_HEADING, renderFact(fact) + inContainer(finding.list)),
            FileConstraintReason("Expected", expected),
            FileConstraintReason("Differs in", finding.differences.joinToString("; ")),
        ),
        howToFix = extraModifierFixes(rule, fact) + listOf(
            FileConstraintFix("Change the declaration to: ${renderRuleAsDeclaration(rule)}"),
            FileConstraintFix("Or change the line at ${rule.declaredAt} if the declaration is right"),
        ),
        ruleDeclaredAt = rule.declaredAt,
    )
}

private fun headingOf(list: DeclarationListContext): String =
    list.container?.let { "Allowed members of ${renderContainer(it)}" } ?: "Allowed here"

private fun allowedEntriesOf(list: DeclarationListContext): List<String> = list.rules.entries.mapNotNull { entry ->
    when (entry) {
        is DeclarationRule -> when {
            entry.prohibited -> null
            list.isMissing(entry) -> "${renderRule(entry)}  (missing)"
            else -> renderRule(entry)
        }
        is AnythingElseRule -> renderAnythingElse(entry)
    }
}

internal fun inContainer(list: DeclarationListContext): String = list.container?.let { " in ${renderContainer(it)}" }.orEmpty()

private fun AnythingElseRule.allowsOnlyVisibilities(): Boolean = alternatives.all { set ->
    set.annotations.isEmpty() && set.modifiers.size == 1 && set.modifiers.single() in ModifierName.VISIBILITIES
}
