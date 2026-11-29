package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.testing.ScenarioHarness

abstract class SearchScenarioTestBase {
    internal val all = listOf("data.Repository", "domain.UseCase", "ui.Screen", "misc.Broken", "misc.Future", "misc.NoArgs", "misc.Label")

    internal fun ScenarioHarness.shownRoles() = rowIds().map { it.template }

    /** Types [text] one character at a time, as the search field reports it. */
    internal fun ScenarioHarness.type(text: String, from: String = state.searchQuery) {
        text.indices.forEach { dispatch(KatachiIntent.Search(from + text.substring(0, it + 1))) }
    }
}
