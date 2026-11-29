package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.data.detect.SyncedModule
import me.tbsten.katachi.intellij.data.detect.SyncedProject
import me.tbsten.katachi.intellij.data.detect.SyncedRoot
import me.tbsten.katachi.intellij.data.gradle.GradleRunRequest
import me.tbsten.katachi.intellij.data.placement.PlacementIndexState
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeIdeEffects
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.module
import org.junit.After

abstract class EnsureLoadedViewModelTestBase {
    internal val dispatcher = ManualDispatcher()

    internal val scope = CoroutineScope(dispatcher + Job())

    internal val fs = FakeFileSystem()

    internal val effects = FakeIdeEffects()

    internal val archA = module(":arch-a")

    internal val archB = module(":arch-b")

    internal var synced: SyncedProject = syncedWith(archA)

    internal var autoLoad = true

    internal var loadGate: CompletableDeferred<Unit>? = null

    /** Writes each requested module's fixture JSON, after [loadGate] when set. */
    internal val runner = FakeGradleTaskRunner(fs) { request, _ -> FakeRun(writes = writesOf(request), gate = loadGate) }

    internal val vm = KatachiToolWindowViewModel(scope, { synced }, runner, fs, effects, ioDispatcher = dispatcher, loadsWithoutUser = { autoLoad })

    @After
    fun tearDown() {
        scope.cancel()
    }

    internal fun syncedWith(vararg modules: KatachiModule): SyncedProject = SyncedProject.Synced(
        listOf(SyncedRoot(ROOT, "project", modules.map { SyncedModule(it.gradlePath, it.directory, setOf(KatachiModule.TEMPLATES_JSON_TASK), "0.3.0") })),
    )

    internal fun writesOf(request: GradleRunRequest): Map<java.nio.file.Path, String> = request.tasks.associate { invocation ->
        val module = module(invocation.taskPath.substringBeforeLast(':'))
        module.templateDescriptionJson to ContractFixtures.json(module.directory.fileName.toString())
    }

    internal fun send(vararg intents: KatachiIntent) {
        intents.forEach(vm::dispatch)
        dispatcher.runAll()
    }

    internal fun indexState(): PlacementIndexState =
        placementIndexStateOf(PlacementIndexSource.of(vm.state.value, vm.loadStarted.value)) { TemplatePlacementIndex.EMPTY }
}
