package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A search with no hits, and fields linked by name across generations. */
class SearchScenarioLinkedFieldsTest : SearchScenarioTestBase() {
    @Test
    fun `検索で絞ったまま一致0件にして結果の画面を離れても検索外の選択中の行は出ている`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.check(s.repository)
        s.input(s.repository, "name", "User")
        s.type("zzz", from = "")
        assertEquals(listOf("data.Repository"), s.shownRoles())
        s.generate()

        s.dispatch(KatachiIntent.ContinueGenerating)
        assertEquals(listOf("data.Repository"), s.shownRoles())
        assertNull(s.ui().emptySearch)
        s.input(s.repository, "name", "Order")
        s.generate()
        s.dispatch(KatachiIntent.UncheckAll)
        assertTrue(s.shownRoles().isEmpty())
        assertEquals("「zzz」に一致するテンプレートはありません", s.ui().emptySearch?.title)
    }

    @Test
    fun `同名の欄を連動させたまま2回生成すると2回目も1回の実行の1つの値になる`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.check(s.repository)
        s.check(s.useCase)
        s.input(s.repository, "name", "User")
        assertEquals(LinkUi.Linked, s.textField(s.useCase, "name").link)
        s.generate()
        // Both rows share the module, so they run together (design draft section 6): one build,
        // the linked (and so already equal) value sent once.
        assertEquals(1, s.katachi.runs.size)
        assertEquals("User", s.lastArgs()["name"])

        s.dispatch(KatachiIntent.ContinueGenerating)
        assertEquals("", s.textField(s.useCase, "name").value)
        s.input(s.useCase, "name", "Order")
        assertEquals("Order", s.textField(s.repository, "name").value)
        assertEquals(LinkUi.Linked, s.textField(s.repository, "name").link)
        s.generate()
        assertEquals(1, s.katachi.runs.drop(1).size)
        assertEquals("Order", s.katachi.runs.last()["name"])
    }

    @Test
    fun `連動を切っても同じモジュールでは1回の実行にまとまり先に並ぶ行の値を送る`() = runBlocking {
        val s = ScenarioHarness(this)
        s.open()
        s.check(s.repository)
        s.check(s.useCase)
        s.input(s.repository, "name", "User")
        s.input(s.useCase, "name", "GetUser")
        assertTrue(s.textField(s.useCase, "name").link is LinkUi.Unlinked)
        s.generate()
        // The unlinked field keeps its own text in the form, but a combined run can only carry one
        // value for a shared name: the row that comes first (repository, list order) wins.
        assertEquals(1, s.katachi.runs.size)
        assertEquals("User", s.lastArgs()["name"])

        s.dispatch(KatachiIntent.ContinueGenerating)
        s.input(s.repository, "name", "Order")
        // Provisional: the link the user broke stays broken after "generate more".
        assertEquals("", s.textField(s.useCase, "name").value)
        assertTrue(s.textField(s.useCase, "name").link is LinkUi.Unlinked)
        s.input(s.useCase, "name", "GetOrder")
        s.generate()
        assertEquals("Order", s.katachi.runs.last()["name"])

        s.dispatch(KatachiIntent.ContinueGenerating)
        val relink = s.textField(s.useCase, "name").link.let { it as LinkUi.Unlinked }.relink
        s.input(s.repository, "name", "Item")
        s.dispatch(relink)
        assertEquals("Item", s.textField(s.useCase, "name").value)
        assertEquals(LinkUi.Linked, s.textField(s.useCase, "name").link)
    }
}
