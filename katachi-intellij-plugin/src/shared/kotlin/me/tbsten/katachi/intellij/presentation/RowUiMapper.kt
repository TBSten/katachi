package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.KatachiModule

/**
 * The list's entries: module bands (two or more modules only, E-05), a group header before each
 * group's rows, and the rows the search leaves (E-16). The rows come in [templatesOf]'s order,
 * which keeps each group together, so a header shows once; root roles come first, without one.
 * A nested group's header is its whole path, `domain › model`, not indented (spec 02 "見出し").
 */
internal fun listItemsOf(state: KatachiScreenState, strings: KatachiStrings): List<ListItemUi> {
    val hits = searchTemplates(state.rows, state.searchQuery, state.form)
    val modules = state.snapshots.map { it.module }.distinctBy { it.id }
    val showModules = modules.size >= 2
    val showRoots = modules.map { it.linkedRootPath }.distinct().size >= 2
    val searching = state.searchQuery.isNotBlank()
    return buildList {
        for (module in modules) {
            val moduleHits = hits.filter { it.row.module.id == module.id }
            if (showModules) {
                if (searching && moduleHits.isEmpty()) continue
                val all = state.rows.filter { it.module.id == module.id }
                add(
                    ListItemUi.ModuleHeader(
                        moduleId = module.id,
                        title = moduleTitleOf(module, showRoots),
                        counter = "${all.count { state.form.isSelected(it.id) }}/${all.size}",
                        isCollapsed = module.id in state.view.collapsedModules,
                    ),
                )
                if (module.id in state.view.collapsedModules) continue
            }
            var group: String? = null
            for (hit in moduleHits) {
                val groupPath = hit.row.template.groupPath
                if (groupPath != group && groupPath.isNotEmpty()) {
                    add(ListItemUi.GroupHeader("group:${module.linkedRootPath}:${module.gradlePath}:$groupPath", groupTitleOf(groupPath)))
                }
                group = groupPath
                add(ListItemUi.Row(rowUiOf(hit, state, strings)))
            }
        }
    }
}

/** `domain.model` as `domain › model`: where a nested group sits, without indenting it. */
internal fun groupTitleOf(groupPath: String): String = groupPath.split('.').joinToString(" › ")

private fun moduleTitleOf(module: KatachiModule, showRoot: Boolean): String =
    if (showRoot) "${module.rootName} › ${module.gradlePath}" else module.gradlePath

private fun rowUiOf(hit: SearchHit, state: KatachiScreenState, strings: KatachiStrings): TemplateRowUi {
    val row = hit.row
    val generation = state.generation
    val base = baseRowOf(hit, state, strings)
    return when (generation) {
        null -> base
        is GenerationState.Running -> if (row.id in generation.rows) runningRowOf(base, row, generation, state, strings) else base.frozen()
        is GenerationState.Finished -> {
            val item = generation.report.items.firstOrNull { row.id in it.templateIds }
            if (item == null) base.frozen() else resultRowOf(base, row, item.result, generation, state, strings)
        }
    }
}

internal fun resultStatusOf(result: GenerationItemResult): RowStatus = when (result) {
    is GenerationItemResult.Generated -> RowStatus.Done
    is GenerationItemResult.Skipped -> RowStatus.Skipped
    is GenerationItemResult.Failed -> RowStatus.Failed
    is GenerationItemResult.StoppedAtConflict -> RowStatus.Stopped
    is GenerationItemResult.Interrupted -> RowStatus.Interrupted
    GenerationItemResult.NotRun -> RowStatus.NotRun
}
