package me.tbsten.katachi.ide.internal

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.Documented
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.Summary
import me.tbsten.katachi.dsl.Title
import me.tbsten.katachi.dsl.internal.DeclaredByGradle
import me.tbsten.katachi.dsl.internal.DeclaredFileConstraint
import me.tbsten.katachi.dsl.internal.ModuleIndex
import me.tbsten.katachi.dsl.internal.evaluateLayout
import me.tbsten.katachi.internal.catching
import me.tbsten.katachi.processor.internal.ProjectWalk
import me.tbsten.katachi.processor.internal.definitionErrorSiteOf
import me.tbsten.katachi.processor.internal.definitionErrorsOf
import me.tbsten.katachi.template.internal.TemplateDescriptionJson
import java.util.IdentityHashMap

internal class DefinitionJsonOptions(
    val maxMatchedFiles: Int,
    val explainDeclarations: Boolean,
    val maxExplainedFiles: Int,
    val katachiVersion: String,
    val generatedAt: String,
)

// A walk that cannot run does not fail the run (entries are the declared ones, problems says why); a wrong
// definition (KatachiDeclarationException) does, and then no JSON is written.
internal fun definitionJsonOf(
    walk: ProjectWalk,
    templates: TemplateDescriptionJson,
    options: DefinitionJsonOptions,
    previewFailures: TemplatePreviewFailures = TemplatePreviewFailures.None,
): DefinitionJson {
    val architecture = walk.architecture
    val problems = mutableListOf<DefinitionProblemJson>()
    val walked = catching { WalkedLayout(walk.resolvedEntries, walk.declaredFileConstraints) }
    val layout = walked.getOrElse { cause ->
        if (definitionErrorsOf(cause).isNotEmpty()) throw cause
        problems += DefinitionProblemJson(
            kind = DefinitionProblemKind.WalkFailed,
            message = "The project could not be walked, so no layout entry lists its files: ${oneLineOf(cause)}",
            detail = null,
        )
        declaredLayoutOf(architecture, problems)
    }
    val walkSucceeded = walked.isSuccess
    val explanations = DeclarationExplanations(walk, options.maxExplainedFiles, problems)
        .takeIf { walkSucceeded && options.explainDeclarations }
    // Every entry, the ones a module { } block injects included: `LayoutIndex.rolesOf` allows a file
    // by them, so the IDE's matching needs them to give the same answer. Each carries its `synthetic` / `place` flag.
    val entriesByRole = layout.entries.groupByIdentity { it.role }
    val constraintsByRole = layout.constraints.groupByIdentity { it.role }

    val roles = architecture.allRoles.map { role ->
        val entries = entriesByRole[role].orEmpty()
        val files = if (walkSucceeded) walk.filesOf(role) else null
        RoleJson(
            qualifiedName = role.qualifiedName,
            name = role.name,
            groupPath = role.groupPath,
            title = role[Title],
            summary = role[Summary],
            documented = role[Documented],
            declaredAt = siteOf(role.declaredAt),
            layout = entries.mapIndexed { index, entry -> layoutEntryJsonOf(index, entry, files, options.maxMatchedFiles) },
            constraints = constraintsByRole[role].orEmpty().map { declared ->
                constraintJsonOf(declared, entries, explanations?.of(declared))
            },
            declaredByGradle = role[DeclaredByGradle] == true,
        )
    }
    explanations?.reportTruncation()
    templatePreviewProblemsOf(templates, previewFailures).forEach { problems += it }

    return DefinitionJson(
        schemaVersion = DEFINITION_SCHEMA_VERSION,
        katachiVersion = options.katachiVersion,
        generatedAt = options.generatedAt,
        projectRoot = if (walkSucceeded) walk.projectRootPath else null,
        architecture = architectureJsonOf(architecture),
        groups = architecture.allGroups.map(::groupJsonOf),
        roles = roles,
        templates = templates,
        problems = problems,
    )
}

private class WalkedLayout(val entries: List<LayoutEntry>, val constraints: List<DeclaredFileConstraint>)

private fun declaredLayoutOf(architecture: Architecture, problems: MutableList<DefinitionProblemJson>): WalkedLayout {
    val evaluation = catching { architecture.evaluateLayout(ModuleIndex.unresolved(architecture.moduleResolver)) }
        .getOrNull() ?: return WalkedLayout(emptyList(), emptyList())
    if (evaluation.readsModuleList) {
        problems += DefinitionProblemJson(
            kind = DefinitionProblemKind.ModulesNotListed,
            message = "A wildcard module key was left unexpanded, since the modules of the project could not be listed.",
            detail = null,
        )
    }
    return WalkedLayout(evaluation.entries, evaluation.fileConstraints)
}

internal class TemplatePreviewFailures(
    val templates: Map<String, Throwable>,
    val templateSets: Map<String, Throwable>,
) {
    companion object {
        val None: TemplatePreviewFailures = TemplatePreviewFailures(emptyMap(), emptyMap())
    }
}

private fun templatePreviewProblemsOf(
    templates: TemplateDescriptionJson,
    failures: TemplatePreviewFailures,
): List<DefinitionProblemJson> {
    val previewed = templates.details.mapTo(HashSet()) { it.template }
    val previewedSets = templates.templateSetDetails.mapTo(HashSet()) { it.templateSet }
    val templateProblems = templates.templates.filterNot { it.template in previewed }.map { summary ->
        val failure = failures.templates[summary.template]
        DefinitionProblemJson(
            kind = DefinitionProblemKind.TemplatePreviewFailed,
            message = "The template could not be previewed, so it has no detail; katachiTemplates --arg template= says why.",
            detail = summary.template,
            declaredAt = failure?.let(::problemSiteOf),
            exception = failure?.javaClass?.name,
        )
    }
    val setProblems = templates.templateSets.filterNot { it.templateSet in previewedSets }.map { summary ->
        val failure = failures.templateSets[summary.templateSet]
        DefinitionProblemJson(
            kind = DefinitionProblemKind.TemplateSetPreviewFailed,
            message = "The template set could not be previewed, so it has no detail; katachiTemplates --arg template= says why.",
            detail = summary.templateSet,
            declaredAt = failure?.let(::problemSiteOf),
            exception = failure?.javaClass?.name,
        )
    }
    return templateProblems + setProblems
}

internal fun problemSiteOf(failure: Throwable): DeclarationSiteJson? =
    definitionErrorSiteOf(failure)?.let(::siteOf)

internal fun siteOf(site: DeclarationSite): DeclarationSiteJson? =
    if (site == DeclarationSite.Unknown) null else DeclarationSiteJson(fileName = site.fileName, line = site.lineNumber)

internal fun oneLineOf(cause: Throwable): String {
    val message = cause.message?.lineSequence()?.firstOrNull()?.trim().orEmpty()
    val type = cause::class.simpleName ?: cause::class.java.name
    return if (message.isEmpty()) type else "$type: $message"
}

// Role declares no equals, so group by identity.
private fun <T> List<T>.groupByIdentity(keyOf: (T) -> Role): Map<Role, List<T>> {
    val grouped = IdentityHashMap<Role, MutableList<T>>()
    for (item in this) grouped.getOrPut(keyOf(item)) { mutableListOf() } += item
    return grouped
}
