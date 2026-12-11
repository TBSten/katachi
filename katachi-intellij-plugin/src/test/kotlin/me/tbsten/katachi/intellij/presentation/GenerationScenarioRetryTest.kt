package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.GenerationItemResult
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.cast
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Retrying, cancelling and settling collisions one generation after another. */
class GenerationScenarioRetryTest : GenerationScenarioTestBase() {
    @Test
    fun `キャンセルしたあと残りをやり直すと新しいセッションで最後まで走り中断は持ち越さない`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.fillRepository()
        val gate = CompletableDeferred<Unit>()
        s.katachi.override = { _, index -> if (index == 0) FakeRun(gate = gate) else null }
        s.dispatch(KatachiIntent.Generate)
        s.runner.reachedGate.await()
        s.dispatch(KatachiIntent.CancelGeneration)
        s.finished()
        assertEquals(RowLeadUi.Status(RowStatus.Interrupted), s.row(s.repository).lead)
        assertEquals(1, s.runner.cancelled)

        s.dispatch(KatachiIntent.RetryRemaining)
        assertEquals(listOf(s.repository), s.state.form.selected)
        assertEquals(true, s.formFooter().generateEnabled)
        val second = s.generate()
        assertTrue(second.report.items.single().result is GenerationItemResult.Generated)
        assertEquals(RowLeadUi.Status(RowStatus.Done), s.row(s.repository).lead)
        assertEquals(1, s.runner.cancelled)
        assertEquals(2, s.katachi.runs.size)
    }

    @Test
    fun `読み込みを待つ生成を止めてすぐ押し直すと読み込みのあとに1回だけ生成する`() = runBlocking {
        val s = ScenarioHarness(this)
        s.fs.write(s.arch.templateDescriptionJson, ContractFixtures.json("arch-a"))
        s.loadGate = CompletableDeferred()
        s.dispatch(KatachiIntent.Opened)
        s.runner.reachedGate.await()
        s.fillRepository()
        s.dispatch(KatachiIntent.Generate, KatachiIntent.CancelGeneration, KatachiIntent.Generate)
        assertEquals("読み込みの完了を待っています…", s.ui().footer.cast<FooterUi.Generating>().label)

        s.loadGate?.complete(Unit)
        s.finished()
        s.settle()
        assertEquals(1, s.katachi.runs.size)
        assertEquals(RowLeadUi.Status(RowStatus.Done), s.row(s.repository).lead)
    }

    @Test
    fun `衝突で書かずに次へを選んだあと続けて同じ名前で生成するとまた聞かれる`() = runBlocking {
        val s = ScenarioHarness(this)
        s.fs.write(ROOT.resolve("data/src/main/kotlin/com/example/data/UserRepository.kt"), "// mine")
        s.open()
        s.fillRepository()
        var seen: KatachiScreenState? = null
        s.effects.conflictAnswer = {
            seen = s.state
            ConflictChoice.SkipAndContinue
        }
        s.generate()
        val running = seen?.generation.cast<GenerationState.Running>()
        assertEquals(GenerationRowStatus.AwaitingConflict, running.statuses[s.repository])
        assertEquals(RowLeadUi.Status(RowStatus.Skipped), s.row(s.repository).lead)
        assertEquals(listOf("UserRepository.kt スキップ"), s.resultFileNames(s.repository))
        assertTrue(s.effects.opened.isEmpty())

        s.dispatch(KatachiIntent.ContinueGenerating)
        s.input(s.repository, "name", "User")
        s.generate()
        assertEquals(2, s.effects.log.count { it == "conflict" })
        assertEquals(2, s.katachi.runs.size)
    }

    @Test
    fun `衝突で上書きしたあと続けて同じ名前で生成すると上書きしたファイルともまた衝突する`() = runBlocking {
        val s = ScenarioHarness(this)
        s.fs.write(ROOT.resolve("data/src/main/kotlin/com/example/data/UserRepository.kt"), "// mine")
        s.open()
        s.fillRepository()
        val questions = mutableListOf<ConflictQuestion>()
        s.effects.conflictAnswer = { questions += it; ConflictChoice.Overwrite }
        s.generate()
        assertEquals(listOf("UserRepository.kt 上書き ← 開いた", "UserRepositoryImpl.kt 新規"), s.resultFileNames(s.repository))

        s.dispatch(KatachiIntent.ContinueGenerating)
        s.input(s.repository, "name", "User")
        s.generate()
        assertEquals(listOf(1, 2), questions.map { it.existing.size })
        assertEquals(listOf("UserRepository.kt 上書き ← 開いた", "UserRepositoryImpl.kt 上書き"), s.resultFileNames(s.repository))
    }

    @Test
    fun `衝突でここで止めたあと残りをやり直すと同じ行がもう一度衝突を聞き上書きできる`() = runBlocking {
        val s = ScenarioHarness(this)
        // A row of a second module (design draft section 6): same-module rows now run together, so
        // "one item stops at a conflict, the other is deferred without one" needs two modules.
        val archB = module(":arch-b")
        s.addModule(archB, ContractFixtures.json("arch-b"))
        s.fs.write(ROOT.resolve("data/src/main/kotlin/com/example/data/UserRepository.kt"), "// mine")
        s.open()
        s.fillRepository()
        val archBRepository = TemplateId(archB.id, "data.Repository")
        s.check(archBRepository)
        s.input(archBRepository, "name", "3")
        val answers = ArrayDeque(listOf(ConflictChoice.Stop, ConflictChoice.Overwrite))
        s.effects.conflictAnswer = { answers.removeFirst() }
        s.generate()
        assertEquals(RowLeadUi.Status(RowStatus.Stopped), s.row(s.repository).lead)
        assertEquals(RowLeadUi.Status(RowStatus.NotRun), s.row(archBRepository).lead)

        s.dispatch(KatachiIntent.RetryRemaining)
        assertEquals(setOf(s.repository, archBRepository), s.state.form.selected.toSet())
        s.generate()
        assertEquals(RowLeadUi.Status(RowStatus.Done), s.row(s.repository).lead)
        assertEquals(RowLeadUi.Status(RowStatus.Done), s.row(archBRepository).lead)
        assertEquals("2 件を生成しました", s.resultFooter().summary)
        assertTrue(answers.isEmpty())
    }

    @Test
    fun `既存ファイルの扱いを途中で変えると次の生成はその扱いで走り結果の画面では変えられない`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.fillRepository()
        s.generate()
        s.dispatch(KatachiIntent.SetOnExisting(OnExistingChoice.Overwrite))
        assertEquals(OnExistingChoice.Fail, s.state.form.onExisting)

        s.dispatch(KatachiIntent.ContinueGenerating, KatachiIntent.SetOnExisting(OnExistingChoice.Skip))
        s.input(s.repository, "name", "User")
        assertNull(s.formFooter().overwriteWarning)
        s.generate()
        assertEquals("skip", s.lastArgs()["onExisting"])
        assertEquals(RowLeadUi.Status(RowStatus.Skipped), s.row(s.repository).lead)
        assertEquals(listOf("UserRepository.kt スキップ", "UserRepositoryImpl.kt スキップ"), s.resultFileNames(s.repository))

        s.dispatch(KatachiIntent.ContinueGenerating, KatachiIntent.SetOnExisting(OnExistingChoice.Overwrite))
        s.input(s.repository, "name", "User")
        assertEquals(2, s.formFooter().onExistingIndex)
        assertEquals("既存ファイルを確認なしで置き換えます", s.formFooter().overwriteWarning)
        s.generate()
        assertEquals("overwrite", s.lastArgs()["onExisting"])
        assertEquals(listOf("UserRepository.kt 上書き ← 開いた", "UserRepositoryImpl.kt 上書き"), s.resultFileNames(s.repository))
        assertEquals(0, s.effects.log.count { it == "conflict" })
    }
}
