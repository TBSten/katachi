package me.tbsten.katachi.intellij.model

/**
 * `modulePlacements[]` of the JSON for one template: the module key its file sits below, and every
 * existing module that key's captures can pick, with where the file lands there.
 */
internal data class ModulePlacementModel(
    /** The key, every capture written `*`: `":feature:*"`. */
    val modulePattern: String,
    /** The names of the key's `*`s, in order. */
    val captureNames: List<String>,
    /** The existing modules the key matches; empty when none does. */
    val modules: List<ModuleChoiceModel>,
) {
    /** The module [inputs] pick, or `null` when a capture has no value yet or the values name no module. */
    fun choiceFor(inputs: Map<String, String>): ModuleChoiceModel? {
        val values = captureNames.map { inputs[it] ?: return null }
        return modules.firstOrNull { it.values == values }
    }
}

/** One existing module of a [ModulePlacementModel]. */
internal data class ModuleChoiceModel(
    /** The values of [ModulePlacementModel.captureNames] that pick it, in order. */
    val values: List<String>,
    /** `":feature:home"`. */
    val modulePath: String,
    /** Its directory relative to the project root, `/` separated (katachi's `ModuleResolver`: not always the conventional one). */
    val directory: String,
    /** Where the file lands in it, relative to the project root; the other captures still `${name}`. */
    val path: String,
)

/** What changes when one parameter takes [value] instead of its preview value. */
internal data class BranchModel(
    val parameterName: String,
    val value: String,
    val addedFiles: List<String>,
    val removedFiles: List<String>,
    val addedParameters: List<ParameterModel>,
    val removedParameters: List<String>,
)

/** Why a template row cannot be checked. */
internal sealed interface TemplateUnavailability {
    /** `conflict: true` in the summary and no matching entry in `details[]`: the preview failed (E-07). */
    data object PreviewFailed : TemplateUnavailability

    /** A parameter has a `kind` this plugin does not know (E-36). */
    data class UnknownParameterKind(val kindNames: List<String>) : TemplateUnavailability
}

/**
 * What makes a [TemplateModel] row a template set (`"X".templateSet { }`): the members it generates,
 * in the order they were declared. The row's own parameters are the set's, not the members'.
 */
internal data class TemplateSetModel(
    /** The set's own name, without its group: `NewFeature` of `feature.NewFeature`. */
    val name: String,
    val members: List<TemplateSetMemberModel>,
)

/**
 * One member of a [TemplateSetModel]: the template it runs, how that template's arguments are
 * filled, and the files it writes. [files] already speak in the set's parameter names (their
 * [FilePreviewModel.pattern] is the file's `path`), so they can be shown beside the set's fields.
 */
internal data class TemplateSetMemberModel(
    /** The complete specifier of the member's template. */
    val template: String,
    val title: String,
    val args: List<SetArgModel>,
    val files: List<FilePreviewModel>,
)

/**
 * One argument the set passes to a member. [isCapture] tells a capture of the member's role from a
 * parameter of the member's template; [parameter] is the set's parameter whose value it is, `null`
 * when the set fixes it (a literal or an expression of its own).
 */
internal data class SetArgModel(
    val name: String,
    val isCapture: Boolean,
    val previewValue: String,
    val parameter: String?,
)

/**
 * A template of the list: its summary, and its detail when the preview succeeded. A template set is
 * one row too ([set] is not `null`): selecting, linking, validating and generating treat it like a
 * template whose specifier is the set's.
 */
internal data class TemplateModel(
    val summary: TemplateSummaryModel,
    val detail: TemplateDetailModel?,
    val set: TemplateSetModel? = null,
) {
    /** The complete specifier `--arg template=` accepts for this template. */
    val template: String get() = summary.template
    val roleName: String get() = summary.roleName

    /** `.template { }`'s own title, falling back to `id`, then to the role's title: the row's name. */
    val title: String get() = summary.title

    /** Everything before the last `.` of [roleName]; empty for a top level role. */
    val groupPath: String get() = roleName.substringBeforeLast('.', missingDelimiterValue = "")

    val unavailability: TemplateUnavailability?
        get() {
            if (summary.conflict || detail == null) return TemplateUnavailability.PreviewFailed
            val unknown = allParametersOf(detail).filterIsInstance<ParameterModel.UnknownParam>()
            return if (unknown.isEmpty()) null else TemplateUnavailability.UnknownParameterKind(unknown.map { it.kindName }.distinct())
        }

    val isAvailable: Boolean get() = unavailability == null
}

/**
 * Every field [detail] can show: its captures first (they decide where the files go), then the
 * preview's own parameters, then those that only branches add, each name once.
 */
internal fun allParametersOf(detail: TemplateDetailModel): List<ParameterModel> {
    val byName = LinkedHashMap<String, ParameterModel>()
    for (capture in detail.captures) byName.putIfAbsent(capture.name, capture)
    for (parameter in detail.parameters) byName.putIfAbsent(parameter.name, parameter)
    for (branch in detail.branches) {
        for (parameter in branch.addedParameters) byName.putIfAbsent(parameter.name, parameter)
    }
    return byName.values.toList()
}
