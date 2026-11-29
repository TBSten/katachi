package me.tbsten.katachi.intellij.presentation.dialog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import me.tbsten.katachi.intellij.data.generate.TargetState
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.entry.GenerateDialogRequest
import me.tbsten.katachi.intellij.testing.FakeCaptureSeedPort
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.booleanParam
import me.tbsten.katachi.intellij.testing.branch
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.enumParam
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.intParam
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.newMenuDirectory
import me.tbsten.katachi.intellij.testing.stringParam
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.ui.dialog.PropertiesGenerateDialogStrings

abstract class DialogUiMapperTestBase {
    internal val archA = module(":arch-a")

    internal val archB = module(":arch-b")

    internal val english = PropertiesGenerateDialogStrings.english()

    internal val japanese = PropertiesGenerateDialogStrings.japanese()

    internal val edt = ManualDispatcher()

    internal val background = ManualDispatcher()

    internal var targetState: TargetState = TargetState.Absent

    internal val component = ModuleTemplate(
        archA,
        template(
            "ui.Component",
            title = "Component",
            summary = "A screen part",
            parameters = listOf(
                stringParam("name"),
                stringParam("label", default = "\${name}"),
                intParam("columns", default = "2"),
                enumParam("kind", listOf("Compose", "View"), default = null),
                booleanParam("withImpl"),
                stringParam("implSuffix", default = "Impl"),
            ),
            files = listOf(file("x.kt", path = null, pattern = "feature/\${feature}/\${name}Component.kt")),
            branches = listOf(branch("withImpl", "false", removedParameters = listOf("implSuffix"))),
            captures = listOf(capture("feature")),
        ),
    )

    internal val other = ModuleTemplate(archB, template("ui.Screen", files = listOf(file("x.kt", path = null, pattern = "app/\${name}Screen.kt"))))

    internal fun dialog(templates: List<ModuleTemplate> = listOf(component)): GenerateDialogViewModel = GenerateDialogViewModel(
        scope = CoroutineScope(edt + Job()),
        request = GenerateDialogRequest(newMenuDirectory("feature/home"), component.id, mapOf("feature" to "home")),
        candidates = templates,
        seeds = FakeCaptureSeedPort(),
        checkTarget = { targetState },
        rootOf = { module: KatachiModule -> module.linkedRootPath },
        checkContext = background,
        settle = {},
    )

    internal fun GenerateDialogViewModel.settled(): GenerateDialogState {
        while (edt.pending + background.pending > 0) {
            edt.runAll()
            background.runAll()
        }
        return state.value
    }

    internal fun GenerateDialogViewModel.type(name: String, value: String) = apply { dispatch(GenerateDialogIntent.Input(name, value)) }

    internal fun fieldsOf(vm: GenerateDialogViewModel, strings: PropertiesGenerateDialogStrings = english) = dialogUiStateOf(vm.state.value, strings).fields.associateBy { it.id.parameterName }

    // ---- L-S: capture の候補 (ide-review-screens 3.5) ----

    internal fun featureField(state: GenerateDialogState, strings: PropertiesGenerateDialogStrings = english): FieldUi.Text =
        dialogFieldsUiOf(state, strings).filterIsInstance<FieldUi.Text>().first { it.id.parameterName == "feature" }
}
