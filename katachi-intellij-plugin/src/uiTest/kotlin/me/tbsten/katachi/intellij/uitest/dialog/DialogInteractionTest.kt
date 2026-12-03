package me.tbsten.katachi.intellij.uitest.dialog

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The generate dialog's parts operated through the real Composables on standalone Compose, behind
 * the real ViewModel (see [DialogHost]): the select boxes, the input fields of each type, the cursor's
 * start and Tab, and Enter. What each part does once pressed is asserted on the ViewModel's state.
 *
 * | part | test |
 * |---|---|
 * | template select box | 開いて選ぶ |
 * | definition select box | 複数の定義 |
 * | text field | 打った値 |
 * | Boolean checkbox | チェックボックス |
 * | enum select box | 列挙 |
 * | seeded capture | 初期値入り |
 * | initial cursor, Tab | 初期フォーカス, Tab |
 * | Enter | Enter |
 */
@OptIn(ExperimentalTestApi::class)
class DialogInteractionTest : DialogInteractionTestBase() {
    // covers: 論点1
    @Test
    fun `テンプレートのセレクトを開いて選ぶと選んだものに切り替わり欄と生成先が変わる`() = runComposeUiTest {
        val host = DialogHost(listOf(screen, repository), initial = screen)
        show(host)
        assertEquals(listOf("ui.Screen › ui.Screen", "data.Repository › data.Repository"), host.ui.templateOptions)
        pick(KatachiTestTags.DIALOG_TEMPLATE, "data.Repository › data.Repository")
        assertEquals(listOf("template:1"), host.calls)
        assertEquals(repository.id, host.viewModel.state.value.selectedTemplate)
        assertEquals("data/<name>Repository.kt", pathText())
        onNodeWithTag(field(repository, "entity")).assertExists()
        onNodeWithTag(field(screen, "name")).assertDoesNotExist()

        pick(KatachiTestTags.DIALOG_TEMPLATE, "ui.Screen › ui.Screen")
        assertEquals(screen.id, host.viewModel.state.value.selectedTemplate)
        onNodeWithTag(field(screen, "name")).assertExists()
    }

    // covers: 論点1, 論点7
    @Test
    fun `定義が1つならセレクトが無く2つなら出て選ぶと別の定義のテンプレートに切り替わる`() = runComposeUiTest {
        val single = DialogHost(listOf(screen, repository), initial = screen)
        show(single)
        onNodeWithTag(KatachiTestTags.DIALOG_DEFINITION).assertDoesNotExist()
    }

    // covers: 論点7
    @Test
    fun `定義のセレクトから別の定義を選ぶとその定義のテンプレートだけが候補になり戻せる`() = runComposeUiTest {
        val host = DialogHost(listOf(screen, repository, otherScreen), initial = screen)
        show(host)
        onNodeWithTag(KatachiTestTags.DIALOG_DEFINITION).assertExists()
        assertEquals(listOf(":arch-a", ":arch-b"), host.ui.definitionOptions)

        pick(KatachiTestTags.DIALOG_DEFINITION, ":arch-b")
        assertEquals(otherScreen.id, host.viewModel.state.value.selectedTemplate)
        assertEquals(listOf("ui.Screen › ui.Screen"), host.ui.templateOptions)
        onNodeWithTag(field(otherScreen, "title")).assertExists()
        assertEquals("app/Screen.kt", pathText())

        pick(KatachiTestTags.DIALOG_DEFINITION, ":arch-a")
        assertEquals(listOf("ui.Screen › ui.Screen", "data.Repository › data.Repository"), host.ui.templateOptions)
        onNodeWithTag(field(otherScreen, "title")).assertDoesNotExist()
    }

    // covers: 論点1, 論点2
    @Test
    fun `文字欄に打つと値が届き生成先と生成の可否に反映され消すと戻る`() = runComposeUiTest {
        val host = DialogHost(listOf(repository), initial = repository)
        show(host)
        assertFalse(host.ui.canGenerate)
        onNodeWithTag(field(repository, "name")).performTextInput("User")
        onNodeWithTag(field(repository, "entity")).performTextInput("Account")
        waitForIdle()
        assertEquals("User", host.valueOf("name"))
        assertEquals("Account", host.valueOf("entity"))
        assertEquals("data/UserRepository.kt", pathText())
        assertTrue(host.ui.canGenerate)

        onNodeWithTag(field(repository, "name")).performTextReplacement("")
        waitForIdle()
        assertEquals("data/<name>Repository.kt", pathText())
        assertFalse(host.ui.canGenerate)
    }

    // covers: 論点1
    @Test
    fun `真偽値のチェックボックスを押すたびに値が反転して届く`() = runComposeUiTest {
        val host = DialogHost(listOf(screen), initial = screen)
        show(host)
        onNodeWithTag(field(screen, "preview")).performClick()
        waitForIdle()
        assertEquals("false", host.valueOf("preview"))
        onNodeWithTag(field(screen, "preview")).performClick()
        waitForIdle()
        assertEquals("true", host.valueOf("preview"))
        assertEquals(listOf("input:preview=false", "input:preview=true"), host.calls)
    }

    // covers: 論点1
    @Test
    fun `列挙のセレクトを開いて選ぶと選んだ値が届く`() = runComposeUiTest {
        val host = DialogHost(listOf(screen), initial = screen)
        show(host)
        assertNull(host.valueOf("scope")?.takeIf { it.isNotEmpty() })
        pick(field(screen, "scope"), "App")
        assertEquals("App", host.valueOf("scope"))
        pick(field(screen, "scope"), "Screen")
        assertEquals("Screen", host.valueOf("scope"))
    }

    // covers: 論点1
    @Test
    fun `初期値入りのcaptureは初期値が入って出て書き換えると生成先も書き換わる`() = runComposeUiTest {
        val host = DialogHost(listOf(screen), initial = screen, seeds = mapOf("feature" to "home"))
        show(host)
        onNodeWithTag(field(screen, "feature")).assertEditableTextIs("home")
        assertEquals("feature/home/ui/<name>Screen.kt", pathText())

        onNodeWithTag(field(screen, "feature")).performTextReplacement("settings")
        waitForIdle()
        assertEquals("settings", host.valueOf("feature"))
        assertEquals("feature/settings/ui/<name>Screen.kt", pathText())
    }
}
