package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import me.tbsten.katachi.intellij.data.detect.SyncedModule
import me.tbsten.katachi.intellij.data.detect.SyncedProject
import me.tbsten.katachi.intellij.data.detect.SyncedRoot
import me.tbsten.katachi.intellij.data.gradle.GradleRunRequest
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeIdeEffects
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.module

abstract class KatachiToolWindowViewModelTestBase {
    internal val fs = FakeFileSystem()

    internal val effects = FakeIdeEffects()

    internal val arch = module(":arch-a")

    internal val json = arch.templateDescriptionJson

    internal val repository = TemplateId(arch.id, "data.Repository")

    internal val useCase = TemplateId(arch.id, "domain.UseCase")

    internal val data = ROOT.resolve("data/src/main/kotlin/com/example/data")

    internal var synced: SyncedProject = SyncedProject.Synced(
        listOf(SyncedRoot(ROOT, "project", listOf(SyncedModule(":arch-a", arch.directory, setOf("katachiInternalTemplatesJson"), "0.3.0")))),
    )

    /** Loads write [loadJson] (after [loadGate], when set); generations answer with [generate]. */
    internal var loadJson: String? = ContractFixtures.json("arch-a")

    internal var loadGate: CompletableDeferred<Unit>? = null

    internal var loadOutcome: FakeRun? = null

    internal var loadThrows: Exception? = null

    internal var generate: (Int) -> FakeRun = { FakeRun(ContractFixtures.outputLines("new", ROOT)) }

    internal var generations = 0

    internal val runner = FakeGradleTaskRunner(fs) { request, _ -> answer(request) }

    internal fun answer(request: GradleRunRequest): FakeRun =
        if (request.taskNames.first().endsWith("katachiInternalTemplatesJson")) {
            loadThrows?.let { throw it }
            loadOutcome ?: FakeRun(writes = listOfNotNull(loadJson?.let { json to it }).toMap(), gate = loadGate)
        } else {
            generate(generations++)
        }

    internal fun CoroutineScope.viewModel() = KatachiToolWindowViewModel(this, { synced }, runner, fs, effects)

    internal suspend fun KatachiToolWindowViewModel.await(predicate: (KatachiScreenState) -> Boolean): KatachiScreenState =
        withTimeout(5_000) { state.first(predicate) }

    internal suspend fun KatachiToolWindowViewModel.loaded(): KatachiScreenState {
        dispatch(KatachiIntent.Opened)
        return await { it.phase == ScreenPhase.Ready && it.loading == null }
    }

    internal fun KatachiToolWindowViewModel.fillRepository(name: String = "User") {
        dispatch(KatachiIntent.ToggleCheck(repository))
        dispatch(KatachiIntent.Input(FieldId(repository, "name"), name))
    }

    internal suspend fun KatachiToolWindowViewModel.finished(): GenerationState.Finished =
        await { it.generation is GenerationState.Finished }.generation as? GenerationState.Finished ?: throw AssertionError()
}
