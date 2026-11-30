package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.generate.OpenAfterGeneration
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

class KatachiToolWindowViewModelTest : KatachiToolWindowViewModelTestBase() {
    @Test
    fun `開くと保存してから定義モジュールのJSONを読み込み一覧にする`() = runBlocking {
        val vm = viewModel()
        val state = vm.loaded()
        assertEquals(7, state.rows.size)
        assertEquals(listOf(":arch-a:katachiInternalTemplatesJson"), runner.requests.single().taskNames)
        assertEquals(listOf("save"), effects.log)
    }

    @Test
    fun `二度目に開いても読み込み直さない`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.dispatch(KatachiIntent.Opened)
        assertEquals(1, runner.requests.size)
    }

    @Test
    fun `キャッシュを先に出して裏で更新し更新中も一覧を操作できる`() = runBlocking {
        fs.write(json, ContractFixtures.json("arch-b"))
        loadGate = CompletableDeferred()
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        val refreshing = vm.await { it.loading != null }
        assertEquals(listOf("data.Repository"), refreshing.rows.map { it.template.roleName })
        assertEquals(false, refreshing.loading?.isInitial)
        assertEquals(ScreenPhase.Ready, refreshing.phase)

        runner.reachedGate.await()
        vm.dispatch(KatachiIntent.ToggleCheck(repository))
        assertEquals(listOf(repository), vm.state.value.form.selected)

        loadGate?.complete(Unit)
        val updated = vm.await { it.loading == null }
        assertEquals(7, updated.rows.size)
    }

    @Test
    fun `キャッシュが無ければ初回の読み込み中として全面に進み具合を出す`() = runBlocking {
        loadGate = CompletableDeferred()
        val vm = viewModel()
        vm.dispatch(KatachiIntent.Opened)
        val loading = vm.await { it.loading != null }
        assertEquals(true, loading.loading?.isInitial)
        assertEquals(BusyState.InitialLoading, loading.busy)
        loadGate?.complete(Unit)
        vm.await { it.loading == null }
        Unit
    }

    @Test
    fun `再読み込みで消えたテンプレートのチェックを外し残った入力は残す`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.ToggleCheck(useCase))

        loadJson = ContractFixtures.json("arch-a").replace("\"domain.UseCase\"", "\"domain.Renamed\"")
        vm.dispatch(KatachiIntent.Reload)
        val reloaded = vm.await { it.removedTemplates.isNotEmpty() }
        assertEquals(listOf(useCase), reloaded.removedTemplates)
        assertEquals(listOf(repository), reloaded.form.selected)
        assertEquals("User", reloaded.form.inputOf(FieldId(repository, "name")))
        assertEquals(listOf("save", "save"), effects.log)
    }

    @Test
    fun `チェックと入力から生成し保存とラベルのあとに書いたファイルを反映して最初の1つを開く`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        val finished = vm.finished()

        assertEquals("katachi: before generating (リポジトリ)", finished.localHistoryLabel)
        assertEquals(listOf("save", "save", "label", "refresh", "open", "notifyGenerated"), effects.log)
        assertEquals(listOf(data.resolve("UserRepository.kt")), effects.opened)
        assertEquals(2, effects.refreshed.size)
        val args = runner.requests.last().tasks.single().args
        assertEquals(listOf("template" to "data.Repository", "onExisting" to "fail", "name" to "User"), args)
    }

    @Test
    fun `IDEがラベルを付けられなかった生成は結果にラベルを出さずに完了する`() = runBlocking {
        effects.labelPut = false
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        val finished = vm.finished()

        assertNull(finished.localHistoryLabel)
        assertEquals(listOf("save", "save", "label", "refresh", "open", "notifyGenerated"), effects.log)
    }

    @Test
    fun `IDEがファイルを開けなかった生成は失敗にならず開いたファイルだけを結果に出す`() = runBlocking {
        effects.openSetting = OpenAfterGeneration.All
        effects.openable = { false }
        val vm = viewModel()
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        val finished = vm.finished()

        assertEquals(emptyList<Path>(), finished.openedFiles)
        assertTrue(finished.report.isComplete)
    }

    @Test
    fun `生成できない状態で生成を押しても何もしない`() = runBlocking {
        val vm = viewModel()
        vm.loaded()
        vm.dispatch(KatachiIntent.ToggleCheck(repository))
        vm.dispatch(KatachiIntent.Generate)
        assertNull(vm.state.value.generation)
        assertEquals(1, runner.requests.size)
    }

    @Test
    fun `衝突したら確認待ちを出して答えを待ち上書きで再実行する`() = runBlocking {
        generate = { index -> if (index == 0) FakeRun(ContractFixtures.outputLines("conflict", ROOT), GradleRunOutcome.Failed) else FakeRun(ContractFixtures.outputLines("overwrite", ROOT)) }
        val vm = viewModel()
        var seenWhileAsking: KatachiScreenState? = null
        effects.conflictAnswer = {
            seenWhileAsking = vm.state.value
            ConflictChoice.Overwrite
        }
        vm.loaded()
        vm.fillRepository()
        vm.dispatch(KatachiIntent.Generate)
        val finished = vm.finished()

        val running = seenWhileAsking?.generation as? GenerationState.Running ?: throw AssertionError()
        assertEquals(GenerationRowStatus.AwaitingConflict, running.statuses[repository])
        assertEquals(listOf(repository), running.conflict?.templateIds)
        assertTrue(finished.report.isComplete)
        assertEquals(3, runner.requests.size)
    }
}
