package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.presentation.CandidateList
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tool window operated the way a user does, one column of operations per test (plan ide-review-screens 4.3, the list side):
 * a candidate picked with the mouse and with the keys, a new value, Esc in its order, a module band moved with the keys, Esc in
 * the search field, and the row menu's "Open Definition". Every test goes through the real Composables.
 */
@OptIn(ExperimentalTestApi::class)
class ToolWindowScenarioInteractionTest : ToolWindowScenarioInteractionTestBase() {
    @Test
    fun `行をチェックして三角を押し候補をクリックすると欄に入りポップアップが閉じ生成が押せる`() = runComposeUiTest {
        val host = Host(loaded())
        openForm(host)
        onNodeWithTag(KatachiTestTags.GENERATE).assertIsNotEnabled()

        clickChevron(featureTag)
        assertTrue(listOf("home", "settings", "profile").all { candidateShown(it) })
        onNodeWithTag(KatachiTestTags.candidate(feature, "settings")).performClick()
        waitForIdle()

        assertEquals("settings", host.state.form.inputOf(feature))
        assertFalse(candidateShown("settings"))
        onNodeWithTag(KatachiTestTags.GENERATE).assertIsEnabled()
    }

    @Test
    fun `se と打つとポップアップは settings だけになりそのまま Enter を押すと settings が入る`() = runComposeUiTest {
        val host = Host(loaded())
        openForm(host)
        inputOf(featureTag).requestFocus()
        pressInput(featureTag, Key.DirectionDown)
        inputOf(featureTag).performTextInput("se")
        waitForIdle()
        assertTrue(candidateShown("settings"))
        assertFalse(candidateShown("home"))
        assertFalse(candidateShown("profile"))

        // The open popup highlights the first candidate it lists: with the one left, Enter takes it.
        pressInput(featureTag, Key.Enter)

        assertEquals("settings", host.state.form.inputOf(feature))
        assertFalse(candidateShown("settings"))
        assertFalse("開いている間のEnterは生成しない", host.generated)
    }

    @Test
    fun `候補に無い profile を打つと新しいディレクトリの注意が出て生成が押せる`() = runComposeUiTest {
        val host = Host(loaded(candidates = CandidateList(listOf("home", "settings"), directoryPattern = "feature/{value}")))
        openForm(host)
        inputOf(featureTag).performTextInput("profile")
        waitForIdle()

        onNodeWithTag(KatachiTestTags.newDirectoryNote(feature))
            .assert(hasText("feature/profile は新しいディレクトリになります"))
        onNodeWithTag(KatachiTestTags.GENERATE).assertIsEnabled()
    }

    @Test
    fun `ポップアップを開いてEscで閉じフォーカスは欄に残りもう一度Escでフォーカスは行に移る`() = runComposeUiTest {
        val host = Host(loaded())
        openForm(host)
        inputOf(featureTag).requestFocus()
        pressInput(featureTag, Key.DirectionDown)
        assertTrue(candidateShown("home"))

        pressInput(featureTag, Key.Escape)
        assertFalse(candidateShown("home"))
        inputOf(featureTag).assertIsFocused()

        pressInput(featureTag, Key.Escape)
        onNodeWithTag(KatachiTestTags.check(viewModel)).assertIsFocused()
        assertFalse(host.generated)
    }

    @Test
    fun `定義が2つあるとき検索欄から下で帯へ入り左で畳み下で次の帯へ移りEnterで開く`() = runComposeUiTest {
        val archB = module(":arch-b")
        val host = Host(loaded(modules = listOf(arch, archB)))
        show(host)
        val bandA = KatachiTestTags.moduleBand(arch.id)
        val bandB = KatachiTestTags.moduleBand(archB.id)
        onNodeWithTag(KatachiTestTags.SEARCH).requestFocus()

        press(KatachiTestTags.SEARCH, Key.DirectionDown)
        onNodeWithTag(bandA).assertIsFocused()
        press(bandA, Key.DirectionLeft)
        assertTrue(arch.id in host.state.view.collapsedModules)

        press(bandA, Key.DirectionDown)
        onNodeWithTag(bandB).assertIsFocused()
        press(bandB, Key.DirectionLeft)
        assertTrue(archB.id in host.state.view.collapsedModules)

        press(bandB, Key.Enter)
        assertTrue("Enter で次の帯が開く", archB.id !in host.state.view.collapsedModules)
        assertTrue("先に畳んだ帯はそのまま", arch.id in host.state.view.collapsedModules)
        onNodeWithTag(bandB).assertIsFocused()
    }
}
