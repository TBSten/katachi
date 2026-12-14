package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tool window while generating: failures, cancelling, retries and loading. */
class KatachiToolWindowViewModelGenerationTest : KatachiToolWindowViewModelTestBase() {
    @Test
    fun `失敗したら結果を出し残りをやり直すで両方の行を残す`() = runBlocking {
        // Both rows share the module (:arch-a), so they now run together as one item (design draft
        // section 6): the whole build succeeds or fails as one, not "row 0 then row 1".
        generate = { FakeRun(ContractFixtures.outputLines("unknown-arg", ROOT), GradleRunOutcome.Failed) }
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.ToggleCheck(useCase))
        vm.dispatch(KatachiIntent.Generate)
        val finished = vm.finished()
        val failure = finished.report.items.single().result as? GenerationItemResult.Failed
        assertTrue(failure != null)

        vm.dispatch(KatachiIntent.RetryRemaining)
        val back = vm.state.value
        assertNull(back.generation)
        assertEquals(setOf(repository, useCase), back.form.selected.toSet())
        assertEquals("User", back.form.inputOf(FieldId(repository, "name")))
    }

    @Test
    fun `生成中のキャンセルで実行中の件を中断にする`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        generate = { FakeRun(gate = gate) }
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        runner.reachedGate.await()
        assertEquals(BusyState.Generating, vm.state.value.busy)

        vm.dispatch(KatachiIntent.CancelGeneration)
        val finished = vm.finished()
        assertTrue(finished.report.items.single().result is GenerationItemResult.Interrupted)
        assertEquals(1, runner.cancelled)
    }

    @Test
    fun `生成中は再読み込みと入力を受け付けない`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        generate = { FakeRun(ContractFixtures.outputLines("new", ROOT), gate = gate) }
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        runner.reachedGate.await()
        vm.dispatch(KatachiIntent.Reload)
        vm.dispatch(KatachiIntent.Input(FieldId(repository, "name"), "Other"))
        assertEquals(2, runner.requests.size)
        assertEquals("User", vm.state.value.form.inputOf(FieldId(repository, "name")))
        gate.complete(Unit)
        vm.finished()
        Unit
    }

    @Test
    fun `キャッシュありの読み込み中に押した生成は読み込みの完了を待ってから始める`() = runBlocking {
        fs.write(json, ContractFixtures.json("arch-a"))
        loadGate = CompletableDeferred()
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        runner.reachedGate.await()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        val waiting = vm.state.value.generation as? GenerationState.Running
        assertEquals(true, waiting?.waitingForLoad)
        assertEquals(1, runner.requests.size)

        loadGate?.complete(Unit)
        vm.finished()
        assertEquals(2, runner.requests.size)
        assertEquals(listOf("save", "save", "label", "refresh", "open", "notifyGenerated"), effects.log)
    }

    @Test
    fun `結果から続けて生成に戻るとStringの欄だけ空になる`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Input(FieldId(repository, "withImpl"), "false"))
        vm.dispatch(KatachiIntent.Generate)
        vm.finished()
        vm.dispatch(KatachiIntent.ContinueGenerating)
        val form = vm.state.value.form
        assertEquals(listOf(repository), form.selected)
        assertEquals(mapOf("withImpl" to "false"), form.inputsOf(repository))
    }

    @Test
    fun `キャッシュが無いまま読み込みに失敗したらエラー画面にする`() = runBlocking {
        loadOutcome = FakeRun(ContractFixtures.outputLines("compile-failure", ROOT), GradleRunOutcome.Failed)
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        val error = vm.await { it.phase is ScreenPhase.LoadError }.phase as? ScreenPhase.LoadError
        assertTrue(((error?.failure as? LoadFailure.Gradle)?.failure) is GradleFailure.CompilationFailed)
    }

    @Test
    fun `キャッシュがあれば読み込みに失敗しても一覧を出したまま帯にする`() = runBlocking {
        fs.write(json, ContractFixtures.json("arch-a"))
        loadOutcome = FakeRun(ContractFixtures.outputLines("task-not-found", ROOT), GradleRunOutcome.Failed)
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        val state = vm.await { it.loadErrorBanner != null }
        assertEquals(ScreenPhase.Ready, state.phase)
        assertTrue(((state.loadErrorBanner as? LoadFailure.Gradle)?.failure) is GradleFailure.TaskNotFound)
    }

    @Test
    fun `キャッシュ無しの読み込みを止めたら止めたことをエラーとして出す`() = runBlocking {
        loadGate = CompletableDeferred()
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        runner.reachedGate.await()
        vm.dispatch(KatachiIntent.CancelLoad)
        val stopped = vm.await { it.phase is ScreenPhase.LoadError }
        assertEquals(LoadFailure.Cancelled, (stopped.phase as? ScreenPhase.LoadError)?.failure)
    }

    @Test
    fun `テンプレートが0件なら空状態にする`() = runBlocking {
        loadJson = """{"templates": [], "details": []}"""
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        assertEquals(ScreenPhase.Empty(EmptyReason.NoTemplates), vm.await { it.phase is ScreenPhase.Empty }.phase)
    }
}
