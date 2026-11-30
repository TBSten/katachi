package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationModel
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.model.RuleRef

/**
 * The ◆'s hover text: `katachi: <roles>[ — <what allowed it>][ (stale)]`, and when the definition could not be read again
 * a second line saying why (design 2.2, 2.6), in the IDE's language ([GutterStrings]).
 */
internal object GutterTooltips {
    fun of(roles: List<RoleMark>, stale: Boolean, reloadFailure: LoadFailure?, strings: GutterStrings): String {
        val names = roles.joinToString(", ") { it.role.qualifiedName }
        val explanation = roles.firstNotNullOfOrNull { it.explanation }?.let { " — ${describe(it, strings)}" }.orEmpty()
        val staleMark = if (stale && explanation.isNotEmpty()) strings.staleSuffix else ""
        val failure = reloadFailure?.let { "\n" + strings.reloadFailed(summary(it, strings)) }.orEmpty()
        return "katachi: $names$explanation$staleMark$failure"
    }

    /** One line (no line break, at most [SUMMARY_LIMIT] characters) on why a read of the definition failed. Gradle's own line is quoted as it is. */
    fun summary(failure: LoadFailure, strings: GutterStrings): String = when (failure) {
        is LoadFailure.Gradle -> when (val gradle = failure.failure) {
            is GradleFailure.CompilationFailed -> strings.failureCompilation
            is GradleFailure.TaskNotFound -> strings.failureTaskNotFound
            is GradleFailure.ArchitectureNotSet -> strings.failureArchitectureNotSet
            is GradleFailure.ProcessorRejected -> strings.failureProcessorRejected
            is GradleFailure.DefinitionRejected -> strings.failureDefinitionRejected
            is GradleFailure.Other -> oneLine(gradle.details.firstOrNull { it.isNotBlank() }) ?: strings.failureGradle
        }
        is LoadFailure.JsonMissing -> strings.failureJsonMissing
        is LoadFailure.MalformedJson -> strings.failureJsonMalformed
        is LoadFailure.IncompatibleJson -> strings.failureJsonIncompatible
        LoadFailure.Cancelled -> strings.failureCancelled
    }

    private fun oneLine(text: String?): String? =
        text?.trim()?.replace(Regex("\\s+"), " ")?.take(SUMMARY_LIMIT)?.takeIf { it.isNotEmpty() }

    private const val SUMMARY_LIMIT = 120

    fun describe(explanation: BoundExplanation, strings: GutterStrings): String = when (explanation) {
        BoundExplanation.NotComputed -> strings.notComputed
        is BoundExplanation.Explained -> {
            val declaration = explanation.declaration
            when (val verdict = declaration.verdict) {
                DeclarationVerdict.Allowed, DeclarationVerdict.AllowedByAnythingElse ->
                    strings.allowedBy(rules(declaration.rules, strings)) + membersRejected(declaration, strings)
                DeclarationVerdict.Prohibited -> strings.prohibitedBy(rules(declaration.rules, strings))
                DeclarationVerdict.Mismatched ->
                    strings.mismatched(rules(declaration.rules, strings)) + declaration.difference?.let { ": $it" }.orEmpty()
                DeclarationVerdict.Unexpected -> strings.unexpected
                is DeclarationVerdict.Unknown -> strings.judgedByNewer(verdict.jsonName)
            }
        }
    }

    /** `, 1 member is rejected by the check` when the declaration is allowed but a member of it is not; nothing otherwise. */
    fun membersRejected(declaration: DeclarationModel, strings: GutterStrings): String {
        val count = declaration.violatingMemberCount
        return if (count == 0) "" else ", ${strings.membersRejected(count)}"
    }

    /** The first line that decided, where it was written, and how many more did: `class HealthService (ServiceRole.kt:80) +1`. */
    fun rules(rules: List<RuleRef>, strings: GutterStrings): String {
        val first = rules.firstOrNull() ?: return strings.unrecordedRule
        val site = first.declaredAt?.let { " (${it.fileName}:${it.line})" }.orEmpty()
        val more = if (rules.size > 1) " +${rules.size - 1}" else ""
        return "${first.text}$site$more"
    }
}
