package me.tbsten.katachi.template

import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * What [DescribeTemplates] answers: the list of templates, or the detail of one.
 *
 * Without `--arg template=` the answer is a [TemplateList]; with it, a [TemplateDetail], or a
 * [TemplateSetDetail] when it names a template set.
 *
 * ## Example 1: tell the answers apart
 * ```kt
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.DescribeTemplates
 * import me.tbsten.katachi.template.TemplateDetail
 * import me.tbsten.katachi.template.TemplateList
 * import me.tbsten.katachi.template.TemplateSetDetail
 *
 * when (val answer = projectArchitecture.process(DescribeTemplates, DescribeTemplates.Args()).getOrThrow()) {
 *     is TemplateList -> answer.templates.map { it.template }
 *     is TemplateDetail -> answer.files.map { it.fileName }
 *     is TemplateSetDetail -> answer.members.map { it.template }
 * }
 * ```
 *
 * @see DescribeTemplates
 */
@ExperimentalKatachiApi
public sealed interface TemplateDescription

/**
 * Every `.template { }` and `.templateSet { }` declared, in declaration order.
 *
 * ## Example 1: the specifiers of every template
 * ```kt
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.DescribeTemplates
 * import me.tbsten.katachi.template.TemplateList
 *
 * val list = projectArchitecture.process(DescribeTemplates, DescribeTemplates.Args()).getOrThrow()
 * (list as? TemplateList)?.templates?.map { it.template }
 * ```
 *
 * @see TemplateSummary
 */
@ExperimentalKatachiApi
public class TemplateList internal constructor(
    /** One entry per declared template. Empty when no declaration has one. */
    public val templates: List<TemplateSummary>,
    /** One entry per declared `"name".templateSet { }`, in declaration order. Empty when there is none. */
    public val templateSets: List<TemplateSetSummary> = emptyList(),
) : TemplateDescription {
    /** `<n> templates`, the count alone. */
    override fun toString(): String =
        if (templates.size == 1) "1 template" else "${templates.size} templates"
}

/**
 * One line of a [TemplateList]: which template, what it is, and what it takes.
 *
 * ## Example 1: the templates that take no parameter at all
 * ```kt
 * val list = projectArchitecture.process(DescribeTemplates, DescribeTemplates.Args()).getOrThrow()
 * (list as? TemplateList)?.templates.orEmpty().filter { it.parameterNames.isEmpty() }
 * ```
 *
 * @see TemplateList
 */
@ExperimentalKatachiApi
@Serializable
public class TemplateSummary internal constructor(
    /** The complete specifier `--arg template=` accepts for this template: this list's own key. */
    public val template: String,
    /** This template's `id`, or `null` for the one template of a role that declares no other. */
    public val id: String?,
    /**
     * `.template { }`'s own `title`, falling back to [id][TemplateSummary.id], then to the role's
     * `title`.
     */
    public val title: String,
    /** The role this template belongs to, qualified, `.` separated. */
    public val roleName: String,
    /** The role's `summary`, or `null` when it declares none. */
    public val summary: String?,
    /** This template's parameters when previewed, in declaration order. */
    public val parameterNames: List<String>,
    /** This template's named wildcards, which a run also takes as `--arg`. See [TemplateCapturePreview]. */
    public val captures: List<TemplateCapturePreview>,
    /**
     * Whether this template's preview could not be built, such as when a capture and a parameter share a name.
     *
     * The template is still listed and may still run; describing it alone says why.
     */
    public val conflict: Boolean,
) {
    /** `TemplateSummary(<template>)`. */
    override fun toString(): String = "TemplateSummary($template)"
}

/**
 * One template explained: its parameters, and the file it produces with them filled in by
 * stand-in values.
 *
 * ## How the parameters are filled in
 *
 * A String parameter is filled with a placeholder spelling its own name, `${name}`, so the
 * contents show where each value goes. A Boolean, Int or enum parameter cannot hold one, so it is
 * given its default, or -- when it has none -- `true`, `0` or its first entry. Which value each
 * parameter took is [TemplateParameterPreview.previewValue].
 *
 * ## Example 1: the path the template would write
 * ```kt
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.DescribeTemplates
 * import me.tbsten.katachi.template.TemplateDetail
 *
 * val detail = projectArchitecture.process(
 *     DescribeTemplates,
 *     DescribeTemplates.Args(template = "data.Repository.repository"),
 * ).getOrThrow()
 * (detail as? TemplateDetail)?.files?.single()?.let { it.path ?: it.fileName }
 * ```
 *
 * @see TemplateParameterPreview
 * @see TemplateFilePreview
 * @see TemplateBranch
 */
@ExperimentalKatachiApi
@Serializable
public class TemplateDetail internal constructor(
    /** The complete specifier `--arg template=` accepts for this template. */
    public val template: String,
    /** This template's `id`, or `null` for the one template of a role that declares no other. */
    public val id: String?,
    /**
     * `.template { }`'s own `title`, falling back to [id][TemplateDetail.id], then to the role's
     * `title`.
     */
    public val title: String,
    /** The role this template belongs to, qualified, `.` separated. */
    public val roleName: String,
    /** The role's `summary`, or `null` when it declares none. */
    public val summary: String?,
    /** The parameters this template declares with the preview's values, in declaration order. */
    public val parameters: List<TemplateParameterPreview>,
    /** The file this template produces with the preview's values; always one entry. */
    public val files: List<TemplateFilePreview>,
    /** The other Boolean and enum values that change this template's content or its parameters. */
    public val branches: List<TemplateBranch>,
    /** A `./gradlew katachiTemplate ...` command that generates this template, ready to paste. */
    public val exampleCommand: String,
    /** This template's named wildcards, which a run also takes as `--arg`. See [TemplateCapturePreview]. */
    public val captures: List<TemplateCapturePreview>,
) : TemplateDescription {
    /** `Template <template>: <n> parameters`. */
    override fun toString(): String = "Template $template: ${parameters.size} parameters"
}
