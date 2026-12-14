package me.tbsten.katachi.intellij.uitest.dialog

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Initial focus, Tab and Enter in the dialog. */
@OptIn(ExperimentalTestApi::class)
class DialogFocusInteractionTest : DialogInteractionTestBase() {
    // covers: 論点1
    @Test
    fun `初期フォーカスは最初の空の必須欄に置かれ初期値で埋まっていれば次の空欄に置かれる`() = runComposeUiTest {
        val empty = DialogHost(listOf(screen), initial = screen)
        show(empty)
        onNodeWithTag(field(screen, "feature")).assertIsFocused()
    }

    // covers: 論点1
    @Test
    fun `capture が初期値で埋まっているとき初期フォーカスは次の空欄に置かれる`() = runComposeUiTest {
        val seeded = DialogHost(listOf(screen), initial = screen, seeds = mapOf("feature" to "home"))
        show(seeded)
        onNodeWithTag(field(screen, "name")).assertIsFocused()
        onNodeWithTag(field(screen, "feature")).assertIsNotFocused()
    }

    // covers: 論点1
    @Test
    fun `テンプレートを選び直すとカーソルは新しいテンプレートの最初の空欄に移る`() = runComposeUiTest {
        val host = DialogHost(listOf(screen, repository), initial = screen)
        show(host)
        pick(KatachiTestTags.DIALOG_TEMPLATE, "data.Repository › data.Repository")
        onNodeWithTag(field(repository, "name")).assertIsFocused()
    }

    // covers: 論点1
    @Test
    fun `Tabで次の欄にフォーカスが移りTabの文字は入らない`() = runComposeUiTest {
        val host = DialogHost(listOf(repository), initial = repository)
        show(host)
        onNodeWithTag(field(repository, "name")).assertIsFocused()
        press(field(repository, "name"), Key.Tab)
        onNodeWithTag(field(repository, "entity")).assertIsFocused()
        onNodeWithTag(field(repository, "name")).assertIsNotFocused()
        assertEquals(emptyList<String>(), host.calls)
    }

    // covers: 論点1, 論点2
    @Test
    fun `Enterは必須が埋まるまで何もせず埋まると生成の要求を出す`() = runComposeUiTest {
        val host = DialogHost(listOf(repository), initial = repository)
        show(host)
        press(field(repository, "name"), Key.Enter)
        assertEquals(emptyList<String>(), host.calls)

        onNodeWithTag(field(repository, "name")).performTextInput("User")
        onNodeWithTag(field(repository, "entity")).performTextInput("Account")
        waitForIdle()
        press(field(repository, "entity"), Key.Enter)
        assertEquals(1, host.generated.size)
        val request = host.generated.single()
        assertEquals(repository.id, request?.template?.id)
        assertEquals(listOf("name" to "User", "entity" to "Account"), request?.args?.filter { it.first in setOf("name", "entity") })
    }

    // covers: 論点1
    @Test
    fun `パラメータが0個のテンプレートは入力欄もフォームも無く生成先が固定で生成できる`() = runComposeUiTest {
        val host = DialogHost(listOf(empty, screen), initial = empty)
        show(host)
        onNodeWithTag(KatachiTestTags.DIALOG_FORM).assertDoesNotExist()
        assertEquals("Marker.kt", pathText())
        assertTrue(host.ui.canGenerate)
    }

    // covers: 論点1, 論点2
    @Test
    fun `欄が1つも無いテンプレートでもセレクトにカーソルがあればEnterで生成の要求が出る`() = runComposeUiTest {
        val host = DialogHost(listOf(empty), initial = empty)
        show(host)
        onNodeWithTag(KatachiTestTags.DIALOG_TEMPLATE).performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        press(KatachiTestTags.DIALOG_TEMPLATE, Key.Enter)
        assertEquals(listOf("generate"), host.calls)
        assertEquals(empty.id, host.generated.single()?.template?.id)
    }

    // covers: 論点1
    @Test
    fun `別のテンプレートに切り替えても同じ名前の欄に打った値は引き継がれる`() = runComposeUiTest {
        val host = DialogHost(listOf(screen, repository), initial = screen)
        show(host)
        onNodeWithTag(field(screen, "entity")).performTextInput("Account")
        waitForIdle()
        pick(KatachiTestTags.DIALOG_TEMPLATE, "data.Repository › data.Repository")
        onNodeWithTag(field(repository, "entity")).assertEditableTextIs("Account")
        onNodeWithTag(field(repository, "name")).assertEditableTextIs("")
    }

    // covers: 論点1
    @Test
    fun `ダイアログの切り替えは文字列の欄にだけ出て capture の欄とリンクの部品は出ない`() = runComposeUiTest {
        val host = DialogHost(listOf(screen), initial = screen)
        show(host)
        onNodeWithTag(field(screen, "name")).assertExists()
        onNodeWithTag(KatachiTestTags.multiline(FieldId(screen.id, "name"))).assertExists()
        onNodeWithTag(KatachiTestTags.multiline(FieldId(screen.id, "entity"))).assertExists()
        onNodeWithTag(KatachiTestTags.multiline(FieldId(screen.id, "feature"))).assertDoesNotExist()
    }
}
