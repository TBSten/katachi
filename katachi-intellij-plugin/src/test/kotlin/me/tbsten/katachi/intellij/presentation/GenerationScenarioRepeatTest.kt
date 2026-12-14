package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.generate.OpenAfterGeneration
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Opening the results, and generating a second time. */
class GenerationScenarioRepeatTest : GenerationScenarioTestBase() {
    @Test
    fun `開かない設定なら結果に開いた印を付けず全部開く設定なら書いたファイル全部に付ける`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.fillRepository()
        s.effects.openSetting = OpenAfterGeneration.None
        s.generate()
        assertTrue(s.effects.opened.isEmpty())
        assertEquals(listOf("UserRepository.kt 新規", "UserRepositoryImpl.kt 新規"), s.resultFileNames(s.repository))

        s.dispatch(KatachiIntent.ContinueGenerating)
        s.input(s.repository, "name", "Order")
        s.effects.openSetting = OpenAfterGeneration.All
        s.generate()
        assertEquals(listOf("OrderRepository.kt 新規 ← 開いた", "OrderRepositoryImpl.kt 新規 ← 開いた"), s.resultFileNames(s.repository))
    }

    @Test
    fun `2回目の生成は前回の書き込みではなく今回の予想パスを自分の書き込みとして扱う`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.fillRepository()
        s.generate()
        s.dispatch(KatachiIntent.ContinueGenerating)
        s.input(s.repository, "name", "Order")
        s.generate()
        assertTrue(s.vm.isOwnWrite(s.dataDir.resolve("OrderRepository.kt")))
        assertFalse(s.vm.isOwnWrite(s.arch.directory.resolve("src/test/kotlin/Architecture.kt")))
    }
}
