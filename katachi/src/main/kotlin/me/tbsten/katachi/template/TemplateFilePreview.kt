package me.tbsten.katachi.template

import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * The one file of a [TemplateDetail]: where it would land, and what it would hold.
 *
 * ## Example 1: where the template's file would land
 * ```kt
 * val file = detail.files.single()
 * println("${file.path} (${file.content.lines().size} lines)")
 * ```
 *
 * @see TemplateDetail
 */
@ExperimentalKatachiApi
@Serializable
public class TemplateFilePreview internal constructor(
    /** The declared pattern, `/` separated, with every capture written as `${name}`. */
    public val pattern: String,
    /** The file name, with the preview's values filled in: `${name}Repository.kt`. */
    public val fileName: String,
    /**
     * Where the file would land, relative to the project root.
     *
     * A directory `capture("...")` names is shown as `${name}`.
     */
    public val path: String,
    /** This template's captures that appear on [pattern][TemplateFilePreview.pattern], by name. */
    public val captures: List<String>,
    /** This template's parameters, by name. */
    public val parameters: List<String>,
    /** The contents, with the preview's values filled in. */
    public val content: String,
) {
    /** `TemplateFilePreview(<path>)`. */
    override fun toString(): String = "TemplateFilePreview($path)"
}

/**
 * Another value of one Boolean or enum parameter, and how it changes this template's content or
 * the parameters it declares.
 *
 * Found by changing that one parameter and keeping the preview's values for the rest. A value
 * that changes neither is not a branch.
 *
 * ## Example 1: what `--arg withImpl=false` adds or drops
 * ```kt
 * detail.branches.filter { it.parameterName == "withImpl" && it.value == "false" }.flatMap { it.addedParameters }
 * ```
 *
 * @see TemplateDetail
 */
@ExperimentalKatachiApi
@Serializable
public class TemplateBranch internal constructor(
    /** The parameter whose value was changed. */
    public val parameterName: String,
    /** The value it was changed to, as `--arg` spells it. */
    public val value: String,
    /**
     * File names produced with [value][TemplateBranch.value] and not with the preview's value.
     *
     * Usually empty, since a template produces one file.
     */
    public val addedFiles: List<String>,
    /**
     * The mirror image of [addedFiles][TemplateBranch.addedFiles]: file names produced with the
     * preview's value and not with [value][TemplateBranch.value].
     */
    public val removedFiles: List<String>,
    /**
     * Parameters declared with [value][TemplateBranch.value] and not with the preview's value.
     *
     * Such as one written inside `if (withImpl) { }`, previewed the way [TemplateDetail.parameters] are.
     */
    public val addedParameters: List<TemplateParameterPreview>,
    /**
     * Names of the parameters declared with the preview's value and not with
     * [value][TemplateBranch.value].
     */
    public val removedParameters: List<String>,
) {
    /** `TemplateBranch(<parameterName>=<value>)`. */
    override fun toString(): String = "TemplateBranch($parameterName=$value)"
}
