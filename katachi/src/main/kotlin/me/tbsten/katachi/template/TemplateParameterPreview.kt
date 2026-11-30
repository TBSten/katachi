package me.tbsten.katachi.template

import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * One parameter of a [TemplateDetail]: what it accepts, and the value the preview gave it.
 *
 * ## Example 1: the parameters `katachiTemplate` has to be given
 * ```kt
 * val detail = projectArchitecture.process(
 *     DescribeTemplates,
 *     DescribeTemplates.Args(template = "data.Repository.repository"),
 * ).getOrThrow()
 * (detail as? TemplateDetail)?.parameters.orEmpty().filter { it.isRequired }.map { it.name }
 * ```
 *
 * @see TemplateDetail
 */
@ExperimentalKatachiApi
@Serializable
public class TemplateParameterPreview internal constructor(
    /** The name, which is also its `--arg` name. */
    public val name: String,
    /** Which of `stringParameter()` and its siblings declared it. */
    public val kind: TemplateParameterKind,
    /** `String`, `Boolean`, `Int`, or the enum's simple name. */
    public val typeName: String,
    /** The default as `--arg` would spell it, or `null` when there is none. */
    public val default: String?,
    /** Every value accepted, where the list is short enough to print: Boolean and enum. */
    public val acceptedValues: List<String>,
    /** Whether a run of the template has to be given this parameter: it has no default. */
    public val isRequired: Boolean,
    /** The value the preview filled in: `${name}` for a String, a real value otherwise. */
    public val previewValue: String,
    /** Why the preview chose [previewValue][TemplateParameterPreview.previewValue]. */
    public val previewValueSource: PreviewValueSource,
) {
    /** `TemplateParameterPreview(<name>: <type> = <previewValue>)`. */
    override fun toString(): String = "TemplateParameterPreview($name: $typeName = $previewValue)"
}

/**
 * One named wildcard of a template, as a run takes it: a `capture("...")` in its declared path.
 *
 * A name used in several places is listed once per place, so that where a value lands can be read
 * from the list. Its preview value, where one appears in [TemplateDetail.files], is `${name}`, as
 * a String parameter's is.
 *
 * ## Example 1: the `--arg` names a run has to add for the directories
 * ```kt
 * val detail = projectArchitecture.process(
 *     DescribeTemplates,
 *     DescribeTemplates.Args(template = "feature.Screen"),
 * ).getOrThrow()
 * (detail as? TemplateDetail)?.captures.orEmpty().map { it.name }.distinct()
 * ```
 *
 * @see TemplateDetail
 * @see TemplateSummary
 */
@ExperimentalKatachiApi
@Serializable
public class TemplateCapturePreview internal constructor(
    /** The name, which is also its `--arg` name. */
    public val name: String,
    /** What kind of wildcard it names. */
    public val kind: TemplateCaptureKind,
    /**
     * Where it sits: the file pattern, with a `*` standing for it.
     */
    public val pattern: String,
    /**
     * Which `/`-separated level of [pattern][TemplateCapturePreview.pattern] it is, 0-based.
     */
    public val position: Int,
    /**
     * The pattern of the segment this capture sits in, such as `${fileName}Screen.kt`.
     *
     * `${name}` stands for each plain capture, and `<name.transform>` for each derived one.
     */
    public val segment: String,
    /** Which `*` of its level this occurrence is, 0-based, for a [TemplateCaptureKind.PathCapture]. */
    public val wildcardIndex: Int = 0,
    /**
     * The naming conversion of a derived occurrence, such as `"pascalCase"`; `null` for a plain one.
     *
     * A derived occurrence takes no `--arg` of its own: its value comes from the plain capture of the same [name][TemplateCapturePreview.name].
     */
    public val transform: String? = null,
) {
    /** `TemplateCapturePreview(<name> at <pattern>[<position>])`. */
    override fun toString(): String = "TemplateCapturePreview($name at $pattern[$position])"
}

/**
 * Which kind of named wildcard a [TemplateCapturePreview] is.
 *
 * `capture("...")` is the only kind for now. The enum stays so that the JSON keeps its `kind` field and a later kind can be added.
 *
 * ## Example 1: the captures that name a directory level
 * ```kt
 * detail.captures.filter { it.kind == TemplateCaptureKind.PathCapture }
 * ```
 */
@ExperimentalKatachiApi
@Serializable
public enum class TemplateCaptureKind {
    /** `capture("...")`: a directory level, which a run may create. */
    PathCapture,
}

/**
 * Which kind of template parameter a [TemplateParameterPreview] is.
 *
 * ## Example 1: the parameters that decide a branch
 * ```kt
 * detail.parameters.filter {
 *     it.kind == TemplateParameterKind.BooleanParameter || it.kind == TemplateParameterKind.EnumParameter
 * }
 * ```
 */
@ExperimentalKatachiApi
@Serializable
public enum class TemplateParameterKind {
    /** `stringParameter()`. */
    StringParameter,

    /** `booleanParameter()`. */
    BooleanParameter,

    /** `intParameter()`. */
    IntParameter,

    /** `enumParameter()`. */
    EnumParameter,
}

/**
 * Why a preview filled a parameter with the value it did.
 *
 * ## Example 1: the parameters whose value the preview made up
 * ```kt
 * detail.parameters.filter { it.previewValueSource == PreviewValueSource.StandIn }
 * ```
 */
@ExperimentalKatachiApi
@Serializable
public enum class PreviewValueSource {
    /** A String parameter, filled with `${name}` to show where its value goes. */
    Placeholder,

    /** A Boolean, Int or enum parameter, filled with its declared default. */
    Default,

    /** A Boolean, Int or enum parameter without a default: `true`, `0`, or the first entry. */
    StandIn,
}
