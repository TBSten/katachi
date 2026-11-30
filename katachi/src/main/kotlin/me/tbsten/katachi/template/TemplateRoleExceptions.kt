package me.tbsten.katachi.template

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * `--arg template=` named something no template answers to.
 *
 * Usually a typo, a renamed role or id, or a group left out of a qualified name. The message lists
 * the specifiers the definition declares; [GenerateCodeFromTemplate.Args.template] says how a
 * specifier is read.
 *
 * ## Example 1: catch a misspelt specifier
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiUnknownTemplateException
 *
 * val arch = architecture { "domain".group { "UseCase".role { } } }
 * val thrown = shouldThrow<KatachiUnknownTemplateException> {
 *     arch.process(GenerateCodeFromTemplate, GenerateCodeFromTemplate.Args(template = listOf("UseCse"))).getOrThrow()
 * }
 * thrown.declaredTemplates shouldBe emptyList()
 * ```
 *
 * @see GenerateCodeFromTemplate
 * @see DescribeTemplates
 */
@ExperimentalKatachiApi
public class KatachiUnknownTemplateException internal constructor(
    /** The specifier `--arg template=` carried, as written. */
    public val specifier: String,
    /** Every specifier the definition declares, sorted. */
    public val declaredTemplates: List<String>,
    /** Every template set the definition declares, sorted. Empty when it declares none. */
    public val declaredTemplateSets: List<String> = emptyList(),
) : KatachiDeclarationException(
    message = buildString {
        appendLine("""Unknown template "$specifier".""")
        appendLine(
            "--arg template= names the template to run or describe, by role.id (or role alone " +
                "for a role with one template), and this definition declares no template of " +
                "that name.",
        )
        if (declaredTemplates.isEmpty() && declaredTemplateSets.isEmpty()) {
            append("This definition declares no template at all.")
        } else if (declaredTemplates.isEmpty()) {
            appendLine("This definition declares no template, only template sets:")
            for (set in declaredTemplateSets) appendLine("  $set")
            append("Pass one of them.")
        } else {
            appendLine("Declared templates:")
            for (template in declaredTemplates) appendLine("  $template")
            if (declaredTemplateSets.isNotEmpty()) {
                appendLine("Declared template sets:")
                for (set in declaredTemplateSets) appendLine("  $set")
            }
            append("Pass one of them.")
        }
    },
)

/**
 * `--arg template=` named something more than one template answers to.
 *
 * Reached two ways: a specifier that leaves its group out and its role has more than one template,
 * and a specifier read two ways at once -- `feature.Screen` as either the role `Screen` of group
 * `feature`, or the id `Screen` of a role `feature` (see [GenerateCodeFromTemplate.Args.template]). Either
 * way, [candidates][KatachiAmbiguousTemplateException.candidates] is what to choose from: every one
 * of them is a specifier `--arg template=` accepts on its own.
 *
 * ## Example 1: catch a role name that no longer picks one template
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiAmbiguousTemplateException
 *
 * val thrown = shouldThrow<KatachiAmbiguousTemplateException> {
 *     projectArchitecture.process(
 *         GenerateCodeFromTemplate,
 *         GenerateCodeFromTemplate.Args(template = listOf("Repository")),
 *     ).getOrThrow()
 * }
 * thrown.candidates shouldBe listOf("data.Repository.repository", "data.Repository.repositoryImpl")
 * ```
 *
 * @see GenerateCodeFromTemplate
 * @see DescribeTemplates
 */
@ExperimentalKatachiApi
public class KatachiAmbiguousTemplateException internal constructor(
    /** The specifier `--arg template=` carried, as written. */
    public val specifier: String,
    /**
     * Every template [specifier][KatachiAmbiguousTemplateException.specifier] could mean, each a
     * complete `--arg template=` specifier, sorted.
     */
    public val candidates: List<String>,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("""Template specifier "$specifier" names ${candidates.size} templates.""")
        for (candidate in candidates) appendLine("  $candidate")
        appendLine(
            "A specifier that leaves its group out reaches a role only while its plain name " +
                "picks one templated role, and a role reaches a template on its own only while " +
                "it has one -- picking one of several here would make the command line mean " +
                "more than one thing.",
        )
        append("""Pass one of the specifiers above, such as `--arg template=${candidates.first()}`.""")
    },
)
