package me.tbsten.katachi.intellij.presentation.dialog

import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.underRoot
import me.tbsten.katachi.intellij.ui.dialog.PropertiesGenerateDialogStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Multi-line fields, and the template list changing on a reload. */
class GenerateDialogViewModelMultilineTest : GenerateDialogViewModelTestBase() {
    @Test
    fun `定義の読み直しでテンプレートの一覧が替わったら候補を読み直す`() {
        disk[underRoot("feature")] = listOf("home")
        val vm = dialog()
        vm.settled()
        disk[underRoot("feature")] = listOf("home", "news")

        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(screen, viewModel, repository)))
        val state = vm.settled()

        assertEquals(listOf("home", "news"), state.captureCandidates.values.single().values)
    }

    @Test
    fun `文字列の欄の複数行は切り替えで入りもう一度で戻り 向きのツールチップが変わる`() {
        val vm = dialog(initial = repository, templates = listOf(repository))
        assertEquals(false, vm.textField("entity").isMultiline)
        assertEquals("Multiple Lines", vm.textField("entity").multilineTooltip)

        vm.dispatch(GenerateDialogIntent.ToggleMultiline("entity"))
        assertEquals(setOf("entity"), vm.state.value.multiline)
        assertEquals(true, vm.textField("entity").isMultiline)
        assertEquals("Single Line", vm.textField("entity").multilineTooltip)

        vm.dispatch(GenerateDialogIntent.ToggleMultiline("entity"))
        assertEquals(emptySet<String>(), vm.state.value.multiline)
        assertEquals(false, vm.textField("entity").isMultiline)
    }

    @Test
    fun `capture の欄は複数行の切り替えを持たない`() {
        val vm = dialog()
        assertNull(vm.textField("feature").isMultiline)
        assertNull(vm.textField("name").isMultiline)
    }

    @Test
    fun `複数行にした欄の値は入力しても複数行のまま残る`() {
        val vm = dialog(initial = repository, templates = listOf(repository))
        vm.dispatch(GenerateDialogIntent.ToggleMultiline("entity"))
        vm.type("entity", "line1\nline2")
        assertEquals(true, vm.textField("entity").isMultiline)
        assertEquals("line1\nline2", vm.state.value.field("entity").value)
    }

    @Test
    fun `別のテンプレートを選ぶと複数行の記憶は捨てる`() {
        val vm = dialog(initial = repository, templates = listOf(repository, screen))
        vm.dispatch(GenerateDialogIntent.ToggleMultiline("entity"))

        vm.dispatch(GenerateDialogIntent.SelectTemplate(screen.id))
        assertEquals(emptySet<String>(), vm.state.value.multiline)

        // Coming back does not bring it back.
        vm.dispatch(GenerateDialogIntent.SelectTemplate(repository.id))
        assertEquals(false, vm.textField("entity").isMultiline)
    }

    @Test
    fun `一覧が替わっても選んでいるテンプレートが残るなら複数行は保つ`() {
        val vm = dialog(initial = repository, templates = listOf(repository, screen))
        vm.dispatch(GenerateDialogIntent.ToggleMultiline("entity"))

        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(repository, screen, viewModel)))

        assertEquals(setOf("entity"), vm.state.value.multiline)
    }

    @Test
    fun `ダイアログの未入力の capture は山かっこで見せ 入力すると値に置き換わる`() {
        val vm = dialog()
        val ui = { dialogUiStateOf(vm.state.value, PropertiesGenerateDialogStrings.english()).targetPath }
        assertEquals("feature/home/ui/<name>Screen.kt", ui())
        // What katachi is asked for keeps the placeholder spelling.
        assertEquals("feature/home/ui/\${name}Screen.kt", vm.state.value.targetPath)

        vm.type("name", "Profile")
        assertEquals("feature/home/ui/ProfileScreen.kt", ui())
    }
}
