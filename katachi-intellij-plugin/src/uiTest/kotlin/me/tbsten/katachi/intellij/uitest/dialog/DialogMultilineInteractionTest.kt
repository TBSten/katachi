package me.tbsten.katachi.intellij.uitest.dialog

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertEquals
import org.junit.Test

/** Multi-line fields, Cmd+Enter, and many parameters in the dialog. */
@OptIn(ExperimentalTestApi::class)
class DialogMultilineInteractionTest : DialogInteractionTestBase() {
    // covers: 論点1, 論点2
    @Test
    fun `複数行の切り替えを押すと text area になり Enter は改行で生成せず Cmd+Enter で生成する`() = runComposeUiTest {
        val host = DialogHost(listOf(repository), initial = repository)
        show(host)
        val entity = FieldId(repository.id, "entity")
        onNodeWithTag(field(repository, "name")).performTextInput("User")
        onNodeWithTag(KatachiTestTags.multiline(entity)).assert(hasContentDescription("Multiple Lines")).performClick()
        waitForIdle()
        onNodeWithTag(KatachiTestTags.multiline(entity)).assert(hasContentDescription("Single Line"))
        assertEquals(listOf("input:name=User", "multiline:entity"), host.calls)

        onNodeWithTag(field(repository, "entity")).performTextInput("line1")
        press(field(repository, "entity"), Key.Enter)
        // The Enter made a new line: it did not generate.
        assertEquals(0, host.generated.size)
        onNodeWithTag(field(repository, "entity")).performTextInput("line2")
        waitForIdle()
        assertEquals("line1\nline2", host.valueOf("entity"))

        onNodeWithTag(field(repository, "entity")).performKeyInput { keyDown(Key.CtrlLeft); pressKey(Key.Enter); keyUp(Key.CtrlLeft) }
        waitForIdle()
        assertEquals(1, host.generated.size)
        assertEquals(listOf("name" to "User", "entity" to "line1\nline2"), host.generated.single()?.args?.filter { it.first in setOf("name", "entity") })

        // Back to one line: the toggle shows the first action again.
        onNodeWithTag(KatachiTestTags.multiline(entity)).performClick()
        waitForIdle()
        onNodeWithTag(KatachiTestTags.multiline(entity)).assert(hasContentDescription("Multiple Lines"))
    }

    // covers: 論点2
    @Test
    fun `Cmd+Enter は必須が埋まるまで何もせず 1行の欄でも生成の要求を出す`() = runComposeUiTest {
        val host = DialogHost(listOf(repository), initial = repository)
        show(host)
        onNodeWithTag(field(repository, "name")).performKeyInput { keyDown(Key.MetaLeft); pressKey(Key.Enter); keyUp(Key.MetaLeft) }
        waitForIdle()
        assertEquals(emptyList<String>(), host.calls)

        onNodeWithTag(field(repository, "name")).performTextInput("User")
        onNodeWithTag(field(repository, "entity")).performTextInput("Account")
        waitForIdle()
        onNodeWithTag(field(repository, "name")).performKeyInput { keyDown(Key.MetaLeft); pressKey(Key.Enter); keyUp(Key.MetaLeft) }
        waitForIdle()
        assertEquals(1, host.generated.size)
    }

    // covers: 論点1
    @Test
    fun `別のテンプレートに切り替えると複数行にした欄は1行に戻る`() = runComposeUiTest {
        val host = DialogHost(listOf(screen, repository), initial = repository)
        show(host)
        onNodeWithTag(KatachiTestTags.multiline(FieldId(repository.id, "entity"))).performClick()
        waitForIdle()
        pick(KatachiTestTags.DIALOG_TEMPLATE, "ui.Screen › ui.Screen")
        pick(KatachiTestTags.DIALOG_TEMPLATE, "data.Repository › data.Repository")
        onNodeWithTag(KatachiTestTags.multiline(FieldId(repository.id, "entity"))).assert(hasContentDescription("Multiple Lines"))
    }

    // covers: 論点1
    @Test
    fun `作るファイルは未入力の capture を山かっこで見せ 打つと値に置き換わる`() = runComposeUiTest {
        val host = DialogHost(listOf(repository), initial = repository)
        show(host)
        assertEquals("data/<name>Repository.kt", pathText())
        onNodeWithTag(field(repository, "name")).performTextInput("User")
        waitForIdle()
        assertEquals("data/UserRepository.kt", pathText())
    }

    // covers: 論点1
    @Test
    fun `パラメータが多数でも全部の欄が出て低い窓ではスクロールして末尾の欄に打てる`() = runComposeUiTest {
        val host = DialogHost(listOf(many), initial = many)
        show(host, height = 300)
        (1..8).forEach { onNodeWithTag(field(many, "field$it")).assertExists() }
        onNodeWithTag(field(many, "field8")).performScrollTo().performTextInput("last")
        waitForIdle()
        assertEquals("last", host.valueOf("field8"))
    }
}
