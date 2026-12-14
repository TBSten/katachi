package me.tbsten.katachi.intellij.uitest.pbt

import io.kotest.property.arbitrary.list
import me.tbsten.katachi.intellij.model.BranchModel
import me.tbsten.katachi.intellij.model.CapturePlace
import me.tbsten.katachi.intellij.model.FilePreviewModel
import me.tbsten.katachi.intellij.model.ParameterModel
import me.tbsten.katachi.intellij.model.TemplateDetailModel
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.model.TemplateSummaryModel
import me.tbsten.katachi.intellij.testing.module

// The TemplateModel a TemplateSpec of CatalogArbs.kt describes, as katachi would list it: its parameters, captures and branch.

private val ENUM_VALUES = listOf("A", "B", "C")

internal fun templateParameterOf(spec: ParamSpec): ParameterModel {
    val required = !spec.hasDefault
    return when (spec.type) {
        ParamType.Str -> {
            // A default reading another parameter, as `default = "${name}Item"` does in a definition.
            val default = if (!spec.hasDefault) null else if (spec.name == "name") "Name" else "\${name}Item"
            ParameterModel.StringParam(spec.name, "String", default, required, "\${${spec.name}}")
        }
        ParamType.Bool -> {
            val default = if (spec.hasDefault) "false" else null
            ParameterModel.BooleanParam(spec.name, "Boolean", default, required, default ?: "true")
        }
        ParamType.Int -> ParameterModel.IntParam(spec.name, "Int", if (spec.hasDefault) "1" else null, required, if (spec.hasDefault) "1" else "0")
        ParamType.Enum -> {
            val default = if (spec.hasDefault) "B" else null
            ParameterModel.EnumParam(spec.name, "Kind", default, required, default ?: "A", ENUM_VALUES)
        }
        ParamType.Unknown -> ParameterModel.UnknownParam(spec.name, "List<String>", null, required, "[]", kindName = "ListParameter")
    }
}

/**
 * The template [spec] describes, as katachi would list it. A real katachi lists exactly one file
 * per template; [spec.files] still varies the count here, since the plugin's own model does not
 * enforce that (nothing in [FilePreviewModel] or the code that reads `files[]` assumes one), and
 * exercising several keeps this PBT's coverage of that generic list-handling code.
 */
internal fun templateOf(index: Int, spec: TemplateSpec): TemplateModel {
    val simpleName = "R$index"
    val roleName = if (spec.group.isEmpty()) simpleName else "${spec.group}.$simpleName"
    val parameters = spec.params.map(::templateParameterOf)
    val captures = spec.captures.map(::captureOf)
    val stem = if (spec.params.any { it.name == "name" }) "\${name}" else simpleName
    val captureDirs = spec.captures.joinToString("") { "/\${${it.name}}" }
    val parameterNames = parameters.map { it.name }
    val captureNames = captures.map { it.name }
    val files = (0 until spec.files).map { i ->
        val fileName = "${stem}F$i.kt"
        val directory = "mod/src/${spec.group.ifEmpty { "root" }}$captureDirs"
        if (i == 0 && spec.unresolved) {
            FilePreviewModel("mod/src/**/$fileName", fileName, null, captureNames, parameterNames, "// $fileName")
        } else {
            FilePreviewModel("$directory/$fileName", fileName, "$directory/$fileName", captureNames, parameterNames, "// $fileName")
        }
    }
    val title = when (spec.title) {
        TitleKind.None -> null
        TitleKind.Short -> "タイトル$index"
        TitleKind.Long -> "とても長いタイトル".repeat(6) + index
    }
    val shownTitle = title ?: roleName
    val summary = TemplateSummaryModel(roleName, null, shownTitle, roleName, null, parameterNames, spec.previewFailed, captureNames)
    if (spec.previewFailed) return TemplateModel(summary, detail = null)
    val detail = TemplateDetailModel(
        template = roleName,
        id = null,
        title = shownTitle,
        roleName = roleName,
        summary = null,
        parameters = parameters,
        files = files,
        branches = listOfNotNull(branchOf(spec, parameters, files)),
        exampleCommand = "./gradlew katachiTemplate --arg template=$roleName",
        captures = captures,
    )
    return TemplateModel(summary, detail)
}

/** Where [spec] sits: its own directory level under the group's, or the `*` of `:feature:*`. */
private fun captureOf(spec: CaptureSpec): ParameterModel.CaptureParam = ParameterModel.CaptureParam(
    spec.name,
    listOf(
        if (spec.module) {
            CapturePlace(CapturePlace.KIND_MODULE, ":feature:*", 0, "\${${spec.name}}")
        } else {
            CapturePlace(CapturePlace.KIND_PATH, "mod/src/*/*/*.kt", 2, "\${${spec.name}}")
        },
    ),
)

private fun branchOf(spec: TemplateSpec, parameters: List<ParameterModel>, files: List<FilePreviewModel>): BranchModel? = when (spec.branch) {
    BranchKind.None -> null
    BranchKind.BoolRemoves -> parameters.filterIsInstance<ParameterModel.BooleanParam>().firstOrNull()?.let { controller ->
        BranchModel(
            parameterName = controller.name,
            value = if (controller.previewValue == "true") "false" else "true",
            addedFiles = emptyList(),
            removedFiles = files.drop(1).takeLast(1).map { it.fileName },
            addedParameters = emptyList(),
            removedParameters = parameters.filterIsInstance<ParameterModel.StringParam>().filter { it.name != "name" }.take(1).map { it.name },
        )
    }
    BranchKind.BoolAdds -> parameters.filterIsInstance<ParameterModel.BooleanParam>().firstOrNull()?.let { controller ->
        BranchModel(
            parameterName = controller.name,
            value = if (controller.previewValue == "true") "false" else "true",
            addedFiles = listOf("ExtraOf${controller.name}.kt"),
            removedFiles = emptyList(),
            addedParameters = listOf(ParameterModel.StringParam("extra", "String", null, true, "\${extra}")),
            removedParameters = emptyList(),
        )
    }
    BranchKind.EnumAdds -> parameters.filterIsInstance<ParameterModel.EnumParam>().firstOrNull()?.let { controller ->
        BranchModel(
            parameterName = controller.name,
            value = ENUM_VALUES.first { it != controller.previewValue },
            addedFiles = emptyList(),
            removedFiles = emptyList(),
            addedParameters = listOf(ParameterModel.IntParam("variant", "Int", "2", false, "2")),
            removedParameters = emptyList(),
        )
    }
}
