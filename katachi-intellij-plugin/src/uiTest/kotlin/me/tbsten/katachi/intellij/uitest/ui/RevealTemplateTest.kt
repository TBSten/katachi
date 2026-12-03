package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.uitest.pbt.contractJsonOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * [View template] of an editor notification, drawn (C2, design "検証の計画" ジャンプ・強調): the
 * three patterns of the plan, headless. The real ViewModel runs over [ScenarioHarness]'s fakes on a
 * [ManualDispatcher], the notification's decision is the pure one E1 calls, and the real
 * Composables draw the list. "In view" is measured: the highlighted header's bounds lie inside the
 * list's viewport, and no module band pinned to the top covers them.
 */
@OptIn(ExperimentalTestApi::class)
class RevealTemplateTest : RevealTemplateTestBase() {
    // covers: 検証の計画 ジャンプ・強調 (a)、10章 9
    @Test
    fun `複数のテンプレートが当たるファイルから見ると索引の並びで最初のテンプレートだけが強調され見える位置に来る`() = runComposeUiTest {
        harness.loadJson = contractJsonOf(catalog)
        openToolWindow()
        assertFalse(isInView(anyKotlin.summary.title))

        val (target, matchCount) = viewTemplateTargetOf("data/UserRepository.kt")
        assertEquals(2, matchCount)
        assertEquals(idOf(anyKotlin), target)
        dispatch(KatachiIntent.RevealTemplate(target))
        waitForIdle()

        assertHighlightedInView(anyKotlin.summary.title)
        onNodeWithTag(KatachiTestTags.HIGHLIGHTED).assert(!hasAnyDescendant(hasText(repository.summary.title)))
    }

    // covers: 検証の計画 ジャンプ・強調 (b)
    @Test
    fun `ツールウィンドウが無いまま通知から見てもあとで開いたツールウィンドウでその行が強調され見える位置に来る`() = runComposeUiTest {
        harness.loadJson = contractJsonOf(catalog)
        // The notification loaded the list without the tool window (issue 11), then [View template].
        dispatch(KatachiIntent.EnsureLoaded)
        val (target, _) = viewTemplateTargetOf("data/UserRepository.kt")
        dispatch(KatachiIntent.RevealTemplate(target))

        openToolWindow()

        assertHighlightedInView(anyKotlin.summary.title)
    }

    // covers: 検証の計画 ジャンプ・強調 (b)
    @Test
    fun `一覧を読み込む前に強調を頼んでもツールウィンドウを開いて読み込んだ後にその行が見える位置に来る`() = runComposeUiTest {
        harness.loadJson = contractJsonOf(catalog)
        dispatch(KatachiIntent.RevealTemplate(idOf(repository)))

        openToolWindow()

        assertHighlightedInView(repository.summary.title)
    }

    // covers: 検証の計画 ジャンプ・強調 (c)
    @Test
    fun `スクロールの外にある行を下へ上へと続けて頼むとどちらもビューポートの内側に来て固定のモジュール見出しに隠れない`() = runComposeUiTest {
        val other = module(":arch-b")
        harness.addModule(other, contractJsonOf(fillers("k", 30)))
        harness.loadJson = contractJsonOf(catalog)
        openToolWindow()
        val bands = listOf(arch.gradlePath, other.gradlePath)
        val rows = fillers("g", 36)

        // Down to a row below the list, then up to one a few rows above the top edge: the list
        // scrolls only as far as it must, and the first module's band is pinned over the top then.
        dispatch(KatachiIntent.RevealTemplate(idOf(rows[30])))
        waitForIdle()
        assertHighlightedInView(rows[30].summary.title, bands)
        dispatch(KatachiIntent.RevealTemplate(idOf(rows[22])))
        waitForIdle()
        assertHighlightedInView(rows[22].summary.title, bands)

        val last = fillers("k", 30).last()
        dispatch(KatachiIntent.RevealTemplate(idOf(last, other)))
        waitForIdle()
        assertHighlightedInView(last.summary.title, bands)

        // Back up to the middle of the first module, far above the list.
        val first = rows[20]
        dispatch(KatachiIntent.RevealTemplate(idOf(first)))
        waitForIdle()
        assertFalse(isInView(last.summary.title))
        assertHighlightedInView(first.summary.title, bands)
    }

    // covers: 検証の計画 ジャンプ・強調 (c)
    @Test
    fun `畳んだモジュールと検索で隠れた行を頼むと開いて検索が空になりその行が見える位置に来る`() = runComposeUiTest {
        val other = module(":arch-b")
        harness.addModule(other, contractJsonOf(fillers("k", 30)))
        harness.loadJson = contractJsonOf(catalog)
        openToolWindow()
        dispatch(KatachiIntent.ToggleModule(other.id), KatachiIntent.Search("g1."))
        waitForIdle()

        val target = fillers("k", 30)[20]
        dispatch(KatachiIntent.RevealTemplate(idOf(target, other)))
        waitForIdle()

        assertEquals("", harness.state.searchQuery)
        assertHighlightedInView(target.summary.title, listOf(arch.gradlePath, other.gradlePath))
    }
}
