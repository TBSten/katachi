package me.tbsten.katachi.intellij.presentation.dialog

import kotlinx.coroutines.CompletableDeferred
import me.tbsten.katachi.intellij.presentation.FieldError
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.editorFile
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.newMenuDirectory
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.testing.underRoot
import me.tbsten.katachi.intellij.ui.dialog.PropertiesGenerateDialogStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

/** Opening the dialog from a notification or a click, module captures, and switching templates. */
class GenerateDialogViewModelModuleTest : GenerateDialogViewModelTestBase() {
    // covers: 論点1
    @Test
    fun `通知から開くとモジュールの capture とファイル名を含むすべての capture が初期値入りで、見本パスが開いているファイルと一致する`() {
        val file = "feature/home/src/kotlin/feature/home/Card.kt"
        val vm = dialog(initial = component, origin = editorFile(file), initialSeeds = mapOf("feature" to "home", "name" to "Card"), templates = listOf(component, screen))

        val state = vm.settled()

        assertEquals(listOf("home", "Card"), state.fields.map { it.value })
        assertTrue(state.fields.all { it.seeded })
        assertEquals(file, state.targetPath)
        assertEquals(underRoot(file), state.target)
        assertEquals(listOf<Path?>(underRoot(file)), checks)
    }

    @Test
    fun `右クリックした位置より下にモジュールから決まる部分が残ると、生成先は katachi が決めると予告する`() {
        val vm = dialog(initial = component, origin = newMenuDirectory("feature"), initialSeeds = emptyMap(), templates = listOf(component))

        val state = vm.type("feature", "home").type("name", "Card").settled()

        assertEquals("feature/home/src/kotlin/feature/<feature>/Card.kt", state.targetPath)
        assertNull(state.target)
        assertEquals(TargetNotice.DecidedByKatachi, state.targetNotice)
        assertTrue(state.canGenerate)
        assertTrue(checks.isEmpty())
    }

    @Test
    fun `モジュールの capture が今あるモジュールを選ぶと、katachi の答えたパスが見本になり生成先を確かめる`() {
        val vm = dialog(initial = placedComponent, origin = newMenuDirectory("feature"), initialSeeds = emptyMap(), templates = listOf(placedComponent))

        val state = vm.type("feature", "settings").type("name", "Card").settled()

        assertEquals("apps/settings-screen/src/kotlin/feature/settings/SettingsCard.kt", state.targetPath)
        assertEquals(underRoot("apps/settings-screen/src/kotlin/feature/settings/SettingsCard.kt"), state.target)
        assertEquals(TargetNotice.WillCreate, state.targetNotice)
        assertTrue(state.canGenerate)
    }

    @Test
    fun `モジュールの capture に無いモジュールを入れると、今あるモジュールを添えたエラーで生成を押せない`() {
        val vm = dialog(initial = placedComponent, origin = newMenuDirectory("feature"), initialSeeds = emptyMap(), templates = listOf(placedComponent))

        val state = vm.type("feature", "hoem").type("name", "Card").settled()

        assertEquals(FieldError.NotAnExistingModule(listOf("home", "settings")), state.field("feature").error)
        assertEquals("Enter an existing module (home, settings)", (dialogUiStateOf(state, PropertiesGenerateDialogStrings.english()).fields.first() as FieldUi.Text).error)
        assertNull(state.target)
        assertFalse(state.canGenerate)
    }

    // covers: 論点1
    @Test
    fun `テンプレートを切り替えると起点から決まる capture は計算し直し、同名の入力は引き継ぐ`() {
        seeds.seeds = mapOf(viewModel.id to mapOf("feature" to "home"), repository.id to emptyMap())
        val vm = dialog().type("feature", "profile").type("name", "Profile")

        vm.dispatch(GenerateDialogIntent.SelectTemplate(viewModel.id))

        assertEquals("home", vm.state.value.field("feature").value)
        assertEquals("Profile", vm.state.value.field("name").value)
        assertNull(vm.state.value.field("scope").value)
        assertEquals(EntryOrigin.NewMenuDirectory(underRoot("feature/home/ui")) to viewModel.id, seeds.asked.last())

        vm.dispatch(GenerateDialogIntent.SelectTemplate(repository.id))
        assertEquals("Profile", vm.state.value.field("name").value)
        assertEquals("data/src/ProfileRepository.kt", vm.state.value.targetPath)
    }

    @Test
    fun `一覧が変わっても選んでいたテンプレートが残っていれば選択と入力はそのまま`() {
        val vm = dialog().type("name", "Profile")

        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(repository, screen)))

        assertEquals(screen.id, vm.state.value.selectedTemplate)
        assertEquals("Profile", vm.state.value.field("name").value)
        assertEquals(listOf(repository.id, screen.id), vm.state.value.candidates.map { it.id })
        assertNull(vm.state.value.listNotice)
    }

    @Test
    fun `選んでいたテンプレートが一覧から消えたら同じ定義の最初の候補を選び、その旨を出す`() {
        seeds.seeds = mapOf(viewModel.id to mapOf("feature" to "home"))
        val vm = dialog(templates = listOf(screen, viewModel, repository, otherScreen)).type("name", "Profile")

        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(otherScreen, viewModel, repository)))

        assertEquals(viewModel.id, vm.state.value.selectedTemplate)
        assertEquals(GenerateDialogListNotice.TemplateReplaced(screen.template.title), vm.state.value.listNotice)
        assertEquals("Profile", vm.state.value.field("name").value)
    }

    @Test
    fun `選んでいた定義の候補が一覧から無くなったら生成を押せなくなり、戻れば押せる`() {
        val vm = dialog(templates = listOf(screen, otherScreen)).type("name", "Profile")
        assertTrue(vm.settled().canGenerate)

        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(otherScreen)))
        assertEquals(GenerateDialogListNotice.NoCandidates, vm.state.value.listNotice)
        assertTrue(vm.state.value.candidates.isEmpty())
        assertFalse(vm.settled().canGenerate)
        assertNull(vm.generationRequest())

        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(screen, otherScreen)))
        assertNull(vm.state.value.listNotice)
        assertTrue(vm.settled().canGenerate)
    }

    // covers: 論点6
    @Test
    fun `予告は入力を間引いてから EDT の外で確かめ、続けて打った入力では最後の生成先を1回だけ確かめる`() {
        val pause = CompletableDeferred<Unit>()
        settle = { pause.await() }
        val vm = dialog()
        vm.type("name", "P").type("name", "Pr").type("name", "Profile")
        edt.runAll()
        background.runAll()
        assertTrue(checks.isEmpty())

        pause.complete(Unit)
        edt.runAll()
        assertTrue("the check runs on the background context, not the EDT", checks.isEmpty())
        vm.settled()

        assertEquals(listOf<Path?>(underRoot("feature/home/ui/ProfileScreen.kt")), checks)
    }
}
