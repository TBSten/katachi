package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertEquals
import org.junit.Test

/** The generate button stays disabled until the required fields are filled. */
@OptIn(ExperimentalTestApi::class)
class ToolWindowGenerateButtonInteractionTest : ToolWindowInteractionTestBase() {
    @Test
    fun `必須が埋まるまで生成は押せず埋めて押すと生成が届く`() = runComposeUiTest {
        val host = Host(loaded())
        show(host)
        onNodeWithTag(KatachiTestTags.check(repository)).performClick()
        waitForIdle()
        onNodeWithTag(KatachiTestTags.GENERATE).assertIsNotEnabled()
        onNodeWithTag(KatachiTestTags.field(repositoryName)).performTextInput("User")
        waitForIdle()
        onNodeWithTag(KatachiTestTags.GENERATE).assertIsEnabled().performClick()
        waitForIdle()
        assertEquals(KatachiIntent.Generate, host.sent.last())
    }
}
