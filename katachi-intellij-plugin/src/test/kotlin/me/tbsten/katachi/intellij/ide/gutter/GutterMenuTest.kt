package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileEditor.FileEditorManager
import me.tbsten.katachi.intellij.ide.KatachiBundle
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import me.tbsten.katachi.intellij.presentation.entry.GenerateDialogRequest
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.module
import java.nio.file.Files

/**
 * V2 of the gutter's P2: the menu a ◆ opens, over the real daemon and PSI with the foundation's fakes. What the rows say,
 * and what choosing each does: open a file or a line of the definition, hand the next file to the generate dialog, call the
 * foundation's actions.
 */
internal class GutterMenuTest : GutterMenuTestBase() {
    fun `test メニューの行は 許可元 Role 兄弟 次のファイル 検査 更新 の順で 右に宣言元と親ディレクトリが付く`() {
        assertEquals(
            listOf(
                "◆ Allowed by class HealthService | ServiceRole.kt:80",
                "◇ Role domain.Service | ServiceRole.kt:1",
                "== Other files of domain.Service (1)",
                "LegacyStatusService.kt | src/main/kotlin/com/example/service",
                "-----",
                "+ New domain.Service from template…",
                "(disabled) ▶ Run the check (:arch:test)",
                "(disabled) ⟳ Reload Definition",
            ),
            openMenu().shown(),
        )
    }

    fun `test 定義の行が見つかる宣言元は 押せて 見つからない行は 理由を言って押せない`() {
        definitions.resolveWith(GutterFixtures.SERVICE_RULE.declaredAt!!, ResolvedSite.Found(roleFile(), 80))
        val menu = openMenu(resolveSites = false)
        assertEquals(
            listOf(
                "◆ Allowed by class HealthService | ServiceRole.kt:80",
                "(disabled) ◇ Role domain.Service | (declaration not found: not scripted in the fake: DeclarationSiteRef(fileName=ServiceRole.kt, line=1))",
            ),
            menu.shown().take(2),
        )
    }

    fun `test 許可元の行を選ぶと 許可リストの行が開く`() {
        val roleFile = roleFile()
        definitions.resolveWith(GutterFixtures.SERVICE_RULE.declaredAt!!, ResolvedSite.Found(roleFile, 80))
        val menu = openMenu(resolveSites = false)

        choose(menu.row("◆ Allowed by"))

        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals(roleFile, editor.virtualFile)
        assertEquals(79, editor.caretModel.logicalPosition.line)
        assertEquals(emptyList<String>(), balloons)
    }

    fun `test 見つからない宣言元の行を押しても何も起きず 開いているファイルは変わらない`() {
        val menu = openMenu(resolveSites = false)
        val before = FileEditorManager.getInstance(project).selectedFiles.toList()

        choose(menu.row("◆ Allowed by"))

        assertEquals(before, FileEditorManager.getInstance(project).selectedFiles.toList())
    }

    fun `test 同じ Role の他のファイルを選ぶと開き 無ければ見つからないと知らせる`() {
        val onDisk = root.resolve(legacy)
        Files.createDirectories(onDisk.parent)
        Files.writeString(onDisk, "class LegacyStatusService\n")
        val menu = openMenu()

        choose(menu.row("LegacyStatusService.kt"))

        assertEquals(onDisk, java.nio.file.Paths.get(FileEditorManager.getInstance(project).selectedFiles.single().path))
        assertEquals(emptyList<String>(), balloons)

        Files.delete(onDisk)
        choose(menu.row("LegacyStatusService.kt"))
        assertEquals(listOf(KatachiBundle.message("gutter.notFound", "LegacyStatusService.kt")), balloons)
    }

    fun `test 次のファイルを選ぶと 兄弟を起点にしたダイアログを 決まる capture の初期値つきで開く`() {
        seedPort.seeds = mapOf(templateId to mapOf("feature" to "home"))
        val menu = openMenu()

        choose(menu.row("+ New domain.Service from template…"))

        val file = root.resolve(GutterFixtures.SERVICE_PATH)
        assertEquals(listOf(GenerateDialogRequest(EntryOrigin.SiblingOf(file), templateId, mapOf("feature" to "home"))), effects.dialogs)
        assertEquals(listOf(EntryOrigin.SiblingOf(file) to templateId), seedPort.asked)
    }

    fun `test 検査と更新は 土台のアクションを このファイルと project つきで呼ぶ`() {
        val runCheck = RecordingAction("run")
        val refresh = RecordingAction("refresh")
        actions[GutterMenu.RUN_CHECK] = runCheck
        actions[GutterMenu.REFRESH] = refresh
        val menu = openMenu()

        choose(menu.row("▶ Run the check"))
        choose(menu.row("⟳ Reload Definition"))

        assertEquals(1, runCheck.events.size)
        assertEquals(1, refresh.events.size)
        // The foundation's RunCheck finds its module from the file in the data context.
        assertEquals(myFixture.file.virtualFile, runCheck.events.single().getData(CommonDataKeys.VIRTUAL_FILE))
        assertEquals(project, runCheck.events.single().project)
    }

    fun `test 土台のアクションが無ければ 検査も更新も押せず 選んでも何も呼ばない`() {
        val menu = openMenu()
        val rows = listOf(menu.row("▶ Run the check"), menu.row("⟳ Reload Definition"))
        assertEquals(listOf(false, false), rows.map(::isEnabled))
        rows.forEach(::choose)
        assertEquals(emptyList<String>(), balloons)
    }

    fun `test 検査が走っている間は 検査の行が検査中になり 終わると戻る`() {
        val runCheck = RecordingAction("run") { violations.runCheck(module(":arch").id) }
        actions[GutterMenu.RUN_CHECK] = runCheck
        val menu = openMenu()
        assertTrue(isEnabled(menu.row("▶ Run the check")))

        choose(menu.row("▶ Run the check"))
        assertEquals(listOf("(disabled) ▶ Checking…"), menu.shown().filter { it.contains("Checking") })
        choose(menu.row("▶ Checking"))
        assertEquals(1, runCheck.events.size)

        violations.finishCheck(module(":arch").id)
        assertEquals(listOf("▶ Run the check (:arch:test)"), menu.shown().filter { it.contains("Run the check") })
    }

    fun `test 定義が古いか 未保存の編集があれば 更新が先頭に来る`() {
        actions[GutterMenu.REFRESH] = RecordingAction("refresh")
        openMenu()
        assertEquals("⟳ Reload Definition", menus().single().shown().last())

        typeAtStart("// a note\n")
        redrawn()
        assertEquals("⟳ Reload Definition", menus().single().shown().first())
        assertEquals(1, menus().single().shown().count { it == "⟳ Reload Definition" })

        saveAll()
        redrawn()
        assertEquals("saved edits are in a file newer than the definition: still first", "⟳ Reload Definition", menus().single().shown().first())

        refreshedSnapshot()
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, service, projectRoot = root), explained())
        redrawn()
        assertEquals("⟳ Reload Definition", menus().single().shown().last())
    }
}
