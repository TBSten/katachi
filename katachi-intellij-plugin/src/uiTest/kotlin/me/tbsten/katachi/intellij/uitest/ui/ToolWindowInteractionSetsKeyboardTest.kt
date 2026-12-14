package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.presentation.JapaneseKatachiStrings
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertTrue
import org.junit.Test

/** Template set rows that collided, and checking set rows with the keyboard. */
@OptIn(ExperimentalTestApi::class)
class ToolWindowInteractionSetsKeyboardTest : ToolWindowInteractionSetsTestBase() {
    @Test
    fun `衝突した組の行はチェックできず理由が表示される`() = runComposeUiTest {
        openToolWindow()
        onNodeWithTag(KatachiTestTags.check(broken)).assertIsNotEnabled()

        onNodeWithTag(KatachiTestTags.check(broken)).performClick()
        settle()
        onNodeWithTag(KatachiTestTags.check(broken)).assertIsOff()
        assertTrue(broken !in harness.state.form.selected)

        onNodeWithTag(KatachiTestTags.moreMenu(broken)).performClick()
        settle()
        onNodeWithText(JapaneseKatachiStrings.showCause).performClick()
        settle()
        onNodeWithText("[FAILED] misc/Broken").assertExists()
    }

    @Test
    fun `キーボードだけで組の行へ移りスペースでチェックし左で畳み右で開く`() = runComposeUiTest {
        openToolWindow()
        val order = shownRowIds()
        onNodeWithTag(KatachiTestTags.SEARCH).requestFocus()
        var focused = KatachiTestTags.SEARCH
        for (id in order.take(order.indexOf(starter) + 1)) {
            onNodeWithTag(focused).performKeyInput { pressKey(Key.DirectionDown) }
            settle()
            focused = KatachiTestTags.check(id)
        }
        onNodeWithTag(KatachiTestTags.check(starter)).assertIsFocused()

        onNodeWithTag(KatachiTestTags.check(starter)).performKeyInput { pressKey(Key.Spacebar) }
        settle()
        onNodeWithTag(KatachiTestTags.check(starter)).assertIsOn()
        assertTrue(fieldShown(starter, "name"))

        onNodeWithTag(KatachiTestTags.check(starter)).performKeyInput { pressKey(Key.DirectionLeft) }
        settle()
        assertTrue("左で畳む", !fieldShown(starter, "name"))
        onNodeWithTag(KatachiTestTags.check(starter)).performKeyInput { pressKey(Key.DirectionRight) }
        settle()
        assertTrue("右で開く", fieldShown(starter, "name"))
        onNode(hasTestTag(KatachiTestTags.setBadge(starter)), useUnmergedTree = true).assert(hasText("set"))
    }
}
