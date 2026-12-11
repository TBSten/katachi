package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.detect.SyncedModule
import me.tbsten.katachi.intellij.data.detect.SyncedProject
import me.tbsten.katachi.intellij.data.detect.SyncedRoot
import me.tbsten.katachi.intellij.model.GenerationFailure
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ROOT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tool window while loading: unsupported projects, sync, search and unexpected exceptions. */
class KatachiToolWindowViewModelLoadingTest : KatachiToolWindowViewModelTestBase() {
    @Test
    fun `Gradleでない同期前未導入古い版はGradleを走らせずに空状態にする`() = runBlocking {
        val cases = listOf(
            SyncedProject.NotGradle to EmptyReason.NotGradle,
            SyncedProject.NotSynced to EmptyReason.NotSynced,
            SyncedProject.Synced(listOf(SyncedRoot(ROOT, "p", listOf(SyncedModule(":app", ROOT, setOf("build", "help"), null))))) to EmptyReason.NotInstalled(),
            SyncedProject.Synced(listOf(SyncedRoot(ROOT, "p", listOf(SyncedModule(":arch", ROOT, setOf("katachiTemplates"), "0.2.0"))))) to EmptyReason.Outdated("0.2.0"),
        )
        for ((project, reason) in cases) {
            synced = project
            val vm = viewModel()
            vm.dispatch(KatachiIntent.Opened)
            assertEquals(ScreenPhase.Empty(reason), vm.await { it.phase is ScreenPhase.Empty }.phase)
        }
        assertEquals(0, runner.requests.size)
    }

    @Test
    fun `同期が終わったら探し直して見つかれば読み込む`() = runBlocking {
        val found = synced
        synced = SyncedProject.NotSynced
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        assertEquals(ScreenPhase.Empty(EmptyReason.NotSynced), vm.await { it.phase is ScreenPhase.Empty }.phase)
        synced = found
        vm.dispatch(KatachiIntent.SyncCompleted)
        assertEquals(7, vm.await { it.phase == ScreenPhase.Ready && it.loading == null }.rows.size)
    }

    @Test
    fun `検索しても選択と入力は残りフッターの対象はチェック中の全行のまま`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Search("usecase"))
        val searching = vm.state.value
        assertEquals(listOf(false, true), searchTemplates(searching.rows, searching.searchQuery, searching.form).map { it.isOutsideSearch }.sorted())
        assertNull(searching.generateBlocker)
        vm.dispatch(KatachiIntent.Search(""))
        assertEquals("User", vm.state.value.form.inputOf(FieldId(repository, "name")))
    }

    @Test
    fun `読み込みで想定外の例外が出ても読み込み中のまま残さずエラーにする`() = runBlocking {
        loadThrows = IllegalStateException("boom")
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        val error = vm.await { it.phase is ScreenPhase.LoadError }
        assertNull(error.loading)
        val details = ((error.phase as? ScreenPhase.LoadError)?.failure as? LoadFailure.Gradle)?.failure?.details
        assertEquals(listOf("IllegalStateException: boom"), details)
    }

    @Test
    fun `生成で想定外の例外が出ても生成中のまま残さず失敗の結果にする`() = runBlocking {
        generate = { throw IllegalStateException("boom") }
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        val finished = vm.finished()
        val failed = finished.report.items.single().result as? GenerationItemResult.Failed
        assertEquals(GenerationFailure.NotReached(GradleFailure.Other(listOf("IllegalStateException: boom"))), failed?.failure)
        assertEquals("katachi: before generating (リポジトリ)", finished.localHistoryLabel)
    }

    @Test
    fun `読み込みを待っている生成を止めるとフォームに戻り読み込み後も生成しない`() = runBlocking {
        fs.write(json, ContractFixtures.json("arch-a"))
        loadGate = CompletableDeferred()
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        runner.reachedGate.await()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        vm.dispatch(KatachiIntent.CancelGeneration)
        assertNull(vm.state.value.generation)

        loadGate?.complete(Unit)
        vm.await { it.loading == null }
        assertEquals(1, runner.requests.size)
        assertNull(vm.state.value.generation)
    }

    @Test
    fun `生成で書いたファイルは自分の書き込みとして定義の変更から外せる`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        vm.finished()
        assertTrue(vm.isOwnWrite(data.resolve("UserRepository.kt")))
        assertFalse(vm.isOwnWrite(arch.directory.resolve("src/test/kotlin/Architecture.kt")))
    }

    @Test
    fun `パスに使えない文字を入力しても落ちない`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository(name = "Us\u0000er")
        assertEquals("Us\u0000er", vm.state.value.form.inputOf(FieldId(repository, "name")))
    }
}
