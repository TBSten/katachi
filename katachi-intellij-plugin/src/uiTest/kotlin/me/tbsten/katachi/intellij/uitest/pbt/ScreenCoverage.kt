package me.tbsten.katachi.intellij.uitest.pbt

import me.tbsten.katachi.intellij.presentation.BodyUi
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.GenerationState
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.KatachiUiState
import me.tbsten.katachi.intellij.presentation.ListItemUi
import me.tbsten.katachi.intellij.presentation.RowBodyUi

// What a ScreenMachine step reached, counted into its coverage report (ScreenMachine.reached): by kind of step and of state.

/** Counts the intents of a step and what the state after it holds. */
internal fun MutableMap<String, Int>.countReached(intents: List<KatachiIntent>, after: KatachiScreenState) {
    fun count(key: String) = merge(key, 1, Int::plus)
    intents.forEach { count("intent:${it::class.simpleName}") }
    count("phase:${after.phase::class.simpleName}")
    after.generation?.let { count("generation:${it::class.simpleName}") }
    (after.generation as? GenerationState.Running)?.let { running ->
        running.conflict?.let { count("conflict dialog") }
        if (running.waitingForLoad) count("generation waiting for a load")
    }
    (after.generation as? GenerationState.Finished)?.report?.items?.forEach { count("result:${it.result::class.simpleName}") }
    if (after.loading != null) count("loading")
    if (after.loadErrorBanner != null) count("load error banner")
    if (after.modules.size >= 2) count("two or more modules")
    if (after.searchQuery.isNotBlank()) count("searching")
    if (after.view.highlight != null && after.rows.any { it.id == after.view.highlight.templateId }) count("highlighted row in the list")
}

/** Counts what the capture fields' candidates reached on the drawn [ui]. */
internal fun MutableMap<String, Int>.countCandidatesReached(state: KatachiScreenState, ui: KatachiUiState, intents: List<KatachiIntent>) {
    fun count(key: String) = merge(key, 1, Int::plus)
    val fields = ((ui.body as? BodyUi.Listing)?.list?.items.orEmpty()).filterIsInstance<ListItemUi.Row>()
        .flatMap { (it.row.body as? RowBodyUi.Form)?.form?.fields.orEmpty() }.filterIsInstance<FieldUi.Text>()
    if (fields.any { it.suggestions != null }) count("candidates shown")
    if (fields.any { it.suggestions?.newDirectoryNote != null }) count("new-directory note shown")
    if (state.captureCandidates.isNotEmpty()) count("candidates in the state")
    if (intents.any { it is KatachiIntent.FocusSearch }) count("focus search")
    if (intents.any { it is KatachiIntent.ToggleModule }) count("module band toggled")
}
