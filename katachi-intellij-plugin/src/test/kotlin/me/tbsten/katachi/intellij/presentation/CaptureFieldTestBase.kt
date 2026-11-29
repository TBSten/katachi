package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.ParameterModel
import me.tbsten.katachi.intellij.testing.capture

abstract class CaptureFieldTestBase {
    internal val feature = capture("feature")

    // ---- L-S: capture の候補 (ide-review-screens 3.5) ----

    internal val homeAndSettings = CandidateList(listOf("home", "settings"), directoryPattern = "feature/{value}")

    internal fun suggestions(
        candidates: CandidateList?,
        input: String?,
        parameter: ParameterModel.CaptureParam = feature,
        error: String? = null,
    ) = suggestionsOf(parameter, candidates, input, error, JapaneseKatachiStrings)
}
