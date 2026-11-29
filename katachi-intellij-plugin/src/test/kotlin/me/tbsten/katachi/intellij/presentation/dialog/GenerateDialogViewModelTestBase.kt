package me.tbsten.katachi.intellij.presentation.dialog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import me.tbsten.katachi.intellij.data.generate.TargetState
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.model.ParameterModel
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import me.tbsten.katachi.intellij.presentation.entry.GenerateDialogRequest
import me.tbsten.katachi.intellij.testing.FakeCaptureSeedPort
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.enumParam
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.modulePlacedTemplate
import me.tbsten.katachi.intellij.testing.newMenuDirectory
import me.tbsten.katachi.intellij.testing.stringParam
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.ui.dialog.PropertiesGenerateDialogStrings
import java.nio.file.Path

abstract class GenerateDialogViewModelTestBase {
    internal val archA = module(":arch-a")

    internal val archB = module(":arch-b")

    internal val screen = ModuleTemplate(archA, patterned("ui.Screen", "feature/\${feature}/ui/\${name}Screen.kt", "feature", "name"))

    internal val viewModel = ModuleTemplate(
        archA,
        patterned("ui.ViewModel", "feature/\${feature}/ui/\${name}ViewModel.kt", "feature", "name", parameters = listOf(enumParam("scope", listOf("Screen", "App")))),
    )

    internal val repository = ModuleTemplate(archA, patterned("data.Repository", "data/src/\${name}Repository.kt", "name", parameters = listOf(stringParam("entity"))))

    internal val component = ModuleTemplate(
        archA,
        patterned("ui.Component", "feature/\${feature}/src/kotlin/feature/<feature>/\${name}.kt", "feature", "name"),
    )

    internal val otherScreen = ModuleTemplate(archB, patterned("ui.Screen", "app/\${name}Screen.kt", "name"))

    internal val seeds = FakeCaptureSeedPort()

    internal val edt = ManualDispatcher()

    internal val background = ManualDispatcher()

    internal var settle: suspend () -> Unit = {}

    internal val existing = mutableMapOf<Path, TargetState>()

    internal val checks = mutableListOf<Path?>()

    internal val listed = mutableListOf<Path>()

    internal val disk = mutableMapOf<Path, List<String>>()

    internal fun patterned(role: String, pattern: String, vararg captures: String, parameters: List<ParameterModel> = emptyList()): TemplateModel =
        template(role, parameters = parameters, files = listOf(file("x.kt", path = null, pattern = pattern)), captures = captures.map { capture(it) })

    internal fun dialog(
        initial: ModuleTemplate = screen,
        origin: EntryOrigin = newMenuDirectory("feature/home/ui"),
        initialSeeds: Map<String, String> = mapOf("feature" to "home"),
        templates: List<ModuleTemplate> = listOf(screen, viewModel, repository),
    ): GenerateDialogViewModel = GenerateDialogViewModel(
        scope = CoroutineScope(edt + Job()),
        request = GenerateDialogRequest(origin, initial.id, initialSeeds),
        candidates = templates,
        seeds = seeds,
        checkTarget = { target ->
            checks += target
            target?.let { existing[it] } ?: TargetState.Absent
        },
        rootOf = { module: KatachiModule -> module.linkedRootPath },
        checkContext = background,
        settle = { settle() },
        candidateLister = { directory ->
            listed.add(directory)
            disk[directory].orEmpty()
        },
    )

    /** Runs the EDT and the background until both are idle: the debounced check has answered. */
    internal fun GenerateDialogViewModel.settled(): GenerateDialogState {
        while (edt.pending + background.pending > 0) {
            edt.runAll()
            background.runAll()
        }
        return state.value
    }

    internal fun GenerateDialogViewModel.featureCandidates(): List<String>? =
        state.value.captureCandidates.entries.singleOrNull { it.key.parameterName == "feature" }?.value?.values

    internal fun GenerateDialogViewModel.type(name: String, value: String): GenerateDialogViewModel = apply { dispatch(GenerateDialogIntent.Input(name, value)) }

    internal fun GenerateDialogState.field(name: String): GenerateDialogField = fields.first { it.name == name }

    /** [component], as a katachi that writes `modulePlacements` describes it: :feature:settings lives under apps/. */
    internal val placedComponent = ModuleTemplate(
        archA,
        modulePlacedTemplate(
            roleName = "ui.Component",
            pattern = "feature/\${feature}/src/kotlin/feature/<feature>/<feature>\${name}.kt",
            modules = mapOf(
                "home" to ("feature/home" to "feature/home/src/kotlin/feature/home/Home\${name}.kt"),
                "settings" to ("apps/settings-screen" to "apps/settings-screen/src/kotlin/feature/settings/Settings\${name}.kt"),
            ),
        ),
    )

    internal fun GenerateDialogViewModel.textField(name: String): FieldUi.Text =
        dialogFieldsUiOf(state.value, PropertiesGenerateDialogStrings.english()).filterIsInstance<FieldUi.Text>().first { it.id.parameterName == name }
}
