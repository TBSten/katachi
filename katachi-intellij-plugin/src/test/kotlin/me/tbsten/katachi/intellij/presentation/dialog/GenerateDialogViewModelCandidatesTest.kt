package me.tbsten.katachi.intellij.presentation.dialog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import me.tbsten.katachi.intellij.data.generate.TargetState
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.presentation.entry.GenerateDialogRequest
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.newMenuDirectory
import me.tbsten.katachi.intellij.testing.underRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

/** Roots and capture candidates as the input and the files change. */
class GenerateDialogViewModelCandidatesTest : GenerateDialogViewModelTestBase() {
    // covers: 論点6
    @Test
    fun `一覧が変わったときと外から書かれたときは同じ生成先でも確かめ直す`() {
        val target = underRoot("feature/home/ui/ProfileScreen.kt")
        val vm = dialog().type("name", "Profile")
        vm.settled()
        assertEquals(TargetNotice.WillCreate, vm.state.value.targetNotice)

        existing[target] = TargetState.HasContent
        vm.dispatch(GenerateDialogIntent.FilesChangedOutside)
        assertEquals(TargetNotice.CannotOverwrite, vm.settled().targetNotice)

        existing[target] = TargetState.Empty
        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(screen, viewModel, repository)))
        assertEquals(TargetNotice.WillOverwriteEmpty, vm.settled().targetNotice)
        assertEquals(listOf<Path?>(target, target, target), checks)
    }

    // covers: 論点4
    @Test
    fun `パターンの起点は入力のたびに求め直さず定義ごとに1回だけ求め、一覧の変化と外からの書き込みで求め直す`() {
        // The real rootOf walks up the directories checking wrapper / .git markers, on the EDT.
        val asked = mutableListOf<String>()
        val vm = GenerateDialogViewModel(
            scope = CoroutineScope(edt + Job()),
            request = GenerateDialogRequest(newMenuDirectory("feature/home/ui"), screen.id, mapOf("feature" to "home")),
            candidates = listOf(screen, viewModel, repository, otherScreen),
            seeds = seeds,
            checkTarget = { TargetState.Absent },
            rootOf = { module: KatachiModule ->
                asked += module.gradlePath
                module.linkedRootPath
            },
            checkContext = background,
            settle = { settle() },
        )
        for (prefix in listOf("P", "Pr", "Pro", "Prof", "Profi", "Profil", "Profile")) vm.type("name", prefix)
        vm.dispatch(GenerateDialogIntent.SelectTemplate(viewModel.id))
        vm.type("name", "Home")
        vm.settled()
        assertEquals(listOf(":arch-a"), asked)

        vm.dispatch(GenerateDialogIntent.SelectDefinition(archB.id))
        vm.type("name", "Other").type("name", "Others")
        vm.settled()
        assertEquals(listOf(":arch-a", ":arch-b"), asked)

        // A wrapper or .git may have appeared, or the definitions changed: asked again, once each.
        vm.dispatch(GenerateDialogIntent.FilesChangedOutside)
        vm.type("name", "Another")
        vm.settled()
        assertEquals(listOf(":arch-a", ":arch-b", ":arch-b"), asked)
        vm.dispatch(GenerateDialogIntent.ListChanged(listOf(screen, viewModel, repository, otherScreen)))
        vm.type("name", "Yet")
        vm.settled()
        assertEquals(listOf(":arch-a", ":arch-b", ":arch-b", ":arch-b"), asked)
    }

    @Test
    fun `capture の欄の候補は、開いたときに読み、手前の階層が変わらない入力では読み直さない`() {
        disk[underRoot("feature")] = listOf("settings", "home")
        val vm = dialog()
        val feature = vm.state.value.fields.first { it.name == "feature" }.slot.parameter.name

        val opened = vm.settled()
        assertEquals(listOf("home", "settings"), opened.captureCandidates.entries.single { it.key.parameterName == feature }.value.values)
        assertEquals(listOf(underRoot("feature")), listed)

        // The levels above a capture did not change: no new read.
        vm.type("name", "Profile").settled()
        assertEquals(listOf(underRoot("feature")), listed)
    }

    @Test
    fun `テンプレートを替えると前のテンプレートの欄の候補は捨てる`() {
        disk[underRoot("feature")] = listOf("home")
        val vm = dialog()
        assertTrue(vm.settled().captureCandidates.isNotEmpty())

        vm.dispatch(GenerateDialogIntent.SelectTemplate(repository.id))

        assertTrue(vm.settled().captureCandidates.isEmpty())
    }

    @Test
    fun `ファイルが外で変わったら候補を読み直す`() {
        disk[underRoot("feature")] = listOf("home")
        val vm = dialog()
        vm.settled()
        disk[underRoot("feature")] = listOf("home", "news")

        vm.dispatch(GenerateDialogIntent.FilesChangedOutside)
        val state = vm.settled()

        assertEquals(listOf("home", "news"), state.captureCandidates.values.single().values)
    }

    @Test
    fun `手前の階層の値を変えると、新しい値の下の候補に入れ替わり古い値の候補は残らない`() {
        val deep = ModuleTemplate(archA, patterned("ui.Deep", "app/\${area}/\${feature}/\${name}Deep.kt", "area", "feature", "name"))
        disk[underRoot("app/x")] = listOf("old")
        disk[underRoot("app/y")] = listOf("fresh")
        val vm = dialog(initial = deep, initialSeeds = emptyMap(), templates = listOf(deep))
        vm.settled()

        vm.type("area", "x").settled()
        assertEquals(listOf("old"), vm.featureCandidates())
        vm.type("area", "y").settled()

        // "app" itself is the candidates of the area field.
        assertEquals(listOf(underRoot("app/x"), underRoot("app/y")), listed.filter { it != underRoot("app") })
        assertEquals(listOf("fresh"), vm.featureCandidates())
    }

    @Test
    fun `手前の値を変えた直後の古い読みは、新しい値の読みが先に終わっても後から上書きしない`() {
        val deep = ModuleTemplate(archA, patterned("ui.Deep", "app/\${area}/\${feature}/\${name}Deep.kt", "area", "feature", "name"))
        disk[underRoot("app/x")] = listOf("old")
        disk[underRoot("app/y")] = listOf("fresh")
        val vm = dialog(initial = deep, initialSeeds = emptyMap(), templates = listOf(deep))
        vm.settled()

        // Typed in quick succession: x is asked for and replaced before anything ran.
        vm.type("area", "x")
        vm.type("area", "y")
        vm.settled()

        assertEquals(listOf(underRoot("app/y")), listed.filter { it != underRoot("app") })
        assertEquals(listOf("fresh"), vm.featureCandidates())
    }
}
