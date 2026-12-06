package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.model.ModulePlacementModel
import me.tbsten.katachi.intellij.model.TemplateDetailModel
import me.tbsten.katachi.intellij.model.TemplateModel
import java.nio.file.Path

internal fun parseTemplateDescriptionJson(text: String, file: Path): List<TemplateModel> =
    parseTemplateDescriptionJson(parseJsonText(text, file), file)

internal fun parseTemplateDescriptionJson(document: JsonValue, file: Path): List<TemplateModel> {
    val root = JsonReader(document, "$", file)
    val summaries = root.array("templates").map { it.summary() }.distinctBy { it.template }
    val placements = root.optionalArray("modulePlacements").map { it.modulePlacement() }.distinctBy { it.first }.toMap()
    val details = root.array("details").map { it.detail() }.distinctBy { it.template }
        .map { detail -> placements[detail.template]?.let { detail.placedIn(it) } ?: detail }
        .associateBy { it.template }
    val templateRows = summaries.map { TemplateModel(summary = it, detail = details[it.template]) }
    return templateRows + templateSetRowsOf(root, placements)
}

private fun templateSetRowsOf(root: JsonReader, placements: Map<String, ModulePlacementModel>): List<TemplateModel> {
    val summaries = root.optionalArray("templateSets").map { it.setSummary() }.distinctBy { it.specifier }
    val details = root.optionalArray("templateSetDetails").map { it.setDetail() }.distinctBy { it.specifier }.associateBy { it.specifier }
    return summaries.map { summary -> templateSetRow(summary, details[summary.specifier], placements) }
}

private fun TemplateDetailModel.placedIn(placement: ModulePlacementModel): TemplateDetailModel = copy(
    files = files.map { file -> if (file.path == null) file.copy(modulePlacement = placement) else file },
    captures = captures.map { capture ->
        val index = placement.captureNames.indexOf(capture.name)
        if (index < 0) capture else capture.copy(existingModules = placement.modules.mapNotNull { it.values.getOrNull(index) }.distinct())
    },
)
