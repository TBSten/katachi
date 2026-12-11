package me.tbsten.katachi.intellij.preview

import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.ScreenPhase
import me.tbsten.katachi.intellij.presentation.applyFormIntent

/**
 * One state of the screen spec, rendered tall and narrow (docked right, 300px) and wide and short
 * (docked at the bottom), each in light and dark.
 */
internal data class Scenario(
    val name: String,
    val state: KatachiScreenState,
    val narrowHeight: Int = 640,
    val wideHeight: Int = 420,
    /** A part pressed open before drawing: a candidate popup or a row's `⋯` menu. */
    val open: ScenarioOpen? = null,
)

/** What a [Scenario] presses before it is drawn, to show a popup that is open. */
internal sealed interface ScenarioOpen {
    /** The popup of the candidate field [field] (pressed at its chevron). */
    data class Candidates(val field: FieldId) : ScenarioOpen

    /** The `⋯` menu of the row [template]. */
    data class RowMenu(val template: TemplateId) : ScenarioOpen
}

internal const val NARROW_WIDTH = 300
internal const val WIDE_WIDTH = 900

internal val arch = previewModule()
internal val archA = previewModule(":arch-a")
internal val archB = previewModule(":arch-b")

/** Applies intents through the same transitions as the plugin, so the states are reachable ones. */
internal fun KatachiScreenState.then(vararg intents: KatachiIntent): KatachiScreenState =
    intents.fold(this) { state, intent -> applyFormIntent(state, intent) ?: error("not a form intent: $intent") }

internal fun ready(vararg snapshots: DescriptionSnapshot) =
    KatachiScreenState(phase = ScreenPhase.Ready, modules = snapshots.map { it.module }, snapshots = snapshots.toList())

internal fun check(template: TemplateModel, module: KatachiModule = arch) =
    KatachiIntent.ToggleCheck(idOf(module, template))

internal fun input(
    template: TemplateModel,
    parameter: String,
    value: String,
    module: KatachiModule = arch,
) = KatachiIntent.Input(FieldId(idOf(module, template), parameter), value)

/** The main list of the spec's wireframe: Repository and Service checked, `name` linked. */
internal val sampleList: KatachiScreenState =
    ready(snapshot(arch, dataSource, repository, useCase, service))
        .then(check(repository), input(repository, "name", "User"), check(service))
