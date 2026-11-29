package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.testing.DEFINITION_INSTANT
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.setMember
import me.tbsten.katachi.intellij.testing.setTemplate
import me.tbsten.katachi.intellij.testing.template

abstract class TemplateSetRowsTestBase {
    internal val arch = module(":arch-a")

    internal val other = module(":arch-b")

    internal val newFeature = setTemplate(
        "feature.NewFeature",
        listOf(
            setMember("feature.Screen", "Screen", "feature/\${feature}/ui/\${feature}Screen.kt"),
            setMember("feature.ViewModel", "ViewModel", "feature/\${feature}/ui/\${feature}ViewModel.kt"),
        ),
        title = "新しい機能",
    )

    internal val plainA = template("data.Repository")

    internal val plainB = template("domain.UseCase")

    internal val setRow = ModuleTemplate(arch, newFeature)

    internal val repoRow = ModuleTemplate(arch, plainA)

    internal val useCaseRow = ModuleTemplate(arch, plainB)

    internal fun stateOf(vararg rows: ModuleTemplate, form: FormState = FormState()) = KatachiScreenState(
        phase = ScreenPhase.Ready,
        modules = listOf(arch),
        snapshots = listOf(DescriptionSnapshot(arch, "0.3.0", rows.map { it.template }, DEFINITION_INSTANT)),
        form = form,
    )

    internal fun uiRowOf(state: KatachiScreenState, row: ModuleTemplate, strings: KatachiStrings = JapaneseKatachiStrings): TemplateRowUi =
        listItemsOf(state, strings).filterIsInstance<ListItemUi.Row>().first { it.row.id == row.id }.row
}
