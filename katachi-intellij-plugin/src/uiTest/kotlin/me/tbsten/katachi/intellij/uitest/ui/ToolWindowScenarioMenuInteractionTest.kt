package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.presentation.JapaneseKatachiStrings
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Clearing the search with Esc, and opening a definition from a row's menu. */
@OptIn(ExperimentalTestApi::class)
class ToolWindowScenarioMenuInteractionTest : ToolWindowScenarioInteractionTestBase() {
    @Test
    fun `検索欄に Repo と打ってEscを押すと検索語が空になり全行が出る`() = runComposeUiTest {
        val host = Host(loaded())
        show(host)
        val row = KatachiTestTags.check(viewModel)
        onNodeWithTag(row).assertExists()

        onNodeWithTag(KatachiTestTags.SEARCH).performTextInput("Repo")
        waitForIdle()
        assertEquals("Repo", host.state.searchQuery)
        onNodeWithTag(row).assertDoesNotExist()

        press(KatachiTestTags.SEARCH, Key.Escape)
        assertEquals("", host.state.searchQuery)
        onNodeWithTag(KatachiTestTags.SEARCH).assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")))
        onNodeWithTag(row).assertExists()
    }

    @Test
    fun `定義モデルがある行の三点から定義を開くと偽のIDEにRoleの宣言位置が届く`() = runComposeUiTest {
        val effects = RecordingEffects()
        val host = Host(loaded(definitionOf = { true }), effects)
        show(host)
        onNodeWithTag(KatachiTestTags.check(viewModel)).performClick()
        waitForIdle()

        onNodeWithTag(KatachiTestTags.moreMenu(viewModel)).performClick()
        waitForIdle()
        onNodeWithText(JapaneseKatachiStrings.openDefinition).performClick()
        waitForIdle()

        assertTrue(host.sent.contains(KatachiIntent.OpenDefinition(viewModel)))
        assertEquals(listOf(Triple(":arch-a", "feature.ViewModel", DeclarationSiteRef("ViewModelRole.kt", 1))), effects.opened.toList())
    }

    @Test
    fun `定義モデルが無い行の三点には定義を開くの項目が無い`() = runComposeUiTest {
        val effects = RecordingEffects()
        val host = Host(loaded(definitionOf = { false }), effects)
        show(host)
        onNodeWithTag(KatachiTestTags.check(viewModel)).performClick()
        waitForIdle()

        // The row has a menu (it holds "copy the command"), and it opens: only then does a missing item mean something.
        onNodeWithTag(KatachiTestTags.moreMenu(viewModel)).assertExists()
        onNodeWithTag(KatachiTestTags.moreMenu(viewModel)).performClick()
        waitForIdle()
        onNodeWithText(JapaneseKatachiStrings.copyCommand).assertExists()
        assertTrue(onAllNodes(hasText(JapaneseKatachiStrings.openDefinition)).fetchSemanticsNodes().isEmpty())
        assertNull(effects.opened.firstOrNull())
    }
}
