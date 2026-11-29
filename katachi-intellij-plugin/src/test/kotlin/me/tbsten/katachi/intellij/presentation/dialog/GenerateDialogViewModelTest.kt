package me.tbsten.katachi.intellij.presentation.dialog

import me.tbsten.katachi.intellij.data.generate.TargetState
import me.tbsten.katachi.intellij.presentation.FieldError
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.newMenuDirectory
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.testing.underRoot
import me.tbsten.katachi.intellij.ui.dialog.PropertiesGenerateDialogStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerateDialogViewModelTest : GenerateDialogViewModelTestBase() {
    // covers: 論点1
    @Test
    fun `起点から決まる capture は初期値入りで、書き換えるとその値で見本パスが変わる`() {
        val vm = dialog()
        assertEquals("home", vm.state.value.field("feature").value)
        assertTrue(vm.state.value.field("feature").seeded)

        val state = vm.type("feature", "profile").type("name", "Profile").settled()

        assertEquals("profile", state.field("feature").value)
        assertEquals("feature/profile/ui/ProfileScreen.kt", state.targetPath)
        assertEquals(underRoot("feature/profile/ui/ProfileScreen.kt"), state.target)
    }

    // covers: 論点1
    @Test
    fun `起点から決まらない capture は空の必須項目で、埋まるまで生成を押せない`() {
        val vm = dialog()
        val name = vm.state.value.field("name")
        assertNull(name.value)
        assertTrue(name.slot.parameter.isRequired)
        assertFalse(name.seeded)
        assertFalse(vm.state.value.canGenerate)
        assertNull(vm.generationRequest())

        vm.type("name", "")
        assertEquals(FieldError.Required, vm.state.value.field("name").error)
        assertFalse(vm.state.value.canGenerate)

        assertTrue(vm.type("name", "Profile").settled().canGenerate)
    }

    // covers: 論点1
    @Test
    fun `見本パスは入力のたびに追随し、埋まっていない capture はそのまま残る`() {
        val vm = dialog()
        assertEquals("feature/home/ui/\${name}Screen.kt", vm.state.value.targetPath)
        assertNull(vm.state.value.target)

        assertEquals("feature/home/ui/PrScreen.kt", vm.type("name", "Pr").state.value.targetPath)
        assertEquals("feature/home/ui/ProfileScreen.kt", vm.type("name", "Profile").state.value.targetPath)
    }

    // covers: 論点0
    @Test
    fun `候補は起点に当たらないものも含む全候補で、起点のテンプレートが初期選択になる`() {
        val state = dialog(initial = viewModel).state.value

        assertEquals(listOf(screen.id, viewModel.id, repository.id), state.candidates.map { it.id })
        assertEquals(viewModel.id, state.selectedTemplate)
        assertEquals(1, dialogUiStateOf(state, PropertiesGenerateDialogStrings.english()).selectedTemplate)
    }

    // covers: 論点0
    @Test
    fun `候補が1つでもテンプレートのセレクトボックスに1つ並ぶ`() {
        val ui = dialogUiStateOf(dialog(templates = listOf(screen)).state.value, PropertiesGenerateDialogStrings.english())

        assertEquals(listOf("${screen.template.roleName} › ${screen.template.title}"), ui.templateOptions)
        assertEquals(0, ui.selectedTemplate)
    }

    // covers: 論点7
    @Test
    fun `定義が1つなら定義のセレクトボックスは出ない`() {
        val state = dialog().state.value

        assertTrue(state.definitions.isEmpty())
        assertNull(state.selectedDefinition)
        assertTrue(dialogUiStateOf(state, PropertiesGenerateDialogStrings.english()).definitionOptions.isEmpty())
    }

    // covers: 論点7
    @Test
    fun `定義が2つなら初期選択はテンプレートが属する定義で、切り替えると候補がその定義のものに変わる`() {
        val vm = dialog(initial = otherScreen, origin = newMenuDirectory("app"), initialSeeds = emptyMap(), templates = listOf(screen, repository, otherScreen))
        assertEquals(archB.id, vm.state.value.selectedDefinition)
        assertEquals(listOf(otherScreen.id), vm.state.value.candidates.map { it.id })
        assertEquals(listOf(":arch-a", ":arch-b"), dialogUiStateOf(vm.state.value, PropertiesGenerateDialogStrings.english()).definitionOptions)

        vm.dispatch(GenerateDialogIntent.SelectDefinition(archA.id))

        assertEquals(listOf(screen.id, repository.id), vm.state.value.candidates.map { it.id })
        assertEquals(screen.id, vm.state.value.selectedTemplate)
        assertEquals(archA.id, vm.state.value.selectedDefinition)
    }

    // covers: 論点6
    @Test
    fun `生成先に何も無ければ新しく作ると予告し、生成を押せる`() {
        val state = dialog().type("name", "Profile").settled()

        assertEquals(TargetNotice.WillCreate, state.targetNotice)
        assertTrue(state.canGenerate)
    }

    // covers: 論点6
    @Test
    fun `生成先が空なら上書きすると予告し、生成を押せる`() {
        existing[underRoot("feature/home/ui/ProfileScreen.kt")] = TargetState.Empty
        val state = dialog().type("name", "Profile").settled()

        assertEquals(TargetNotice.WillOverwriteEmpty, state.targetNotice)
        assertTrue(state.canGenerate)
    }

    // covers: 論点6
    @Test
    fun `生成先に中身があれば作れないと予告し、生成を押せない`() {
        existing[underRoot("feature/home/ui/ProfileScreen.kt")] = TargetState.HasContent
        val vm = dialog().type("name", "Profile")
        vm.settled()

        assertEquals(TargetNotice.CannotOverwrite, vm.state.value.targetNotice)
        assertFalse(vm.state.value.canGenerate)
        assertNull(vm.generationRequest())

        val moved = vm.type("name", "Settings").settled()
        assertEquals(TargetNotice.WillCreate, moved.targetNotice)
        assertTrue(moved.canGenerate)
    }

    // covers: 論点2
    @Test
    fun `生成の要求はいつも選んだテンプレート1つで、入力を引数に持つ`() {
        val vm = dialog(initial = repository, origin = newMenuDirectory("data/src"), initialSeeds = emptyMap())
        vm.type("name", "User").type("entity", "UserEntity").settled()

        val request = vm.generationRequest()!!

        assertEquals(repository.id, request.template.id)
        assertEquals(listOf("name" to "User", "entity" to "UserEntity"), request.args)
        assertEquals(underRoot("data/src/UserRepository.kt"), request.target)
    }
}
