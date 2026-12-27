package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.ui.popup.PopupFactoryImpl
import com.intellij.testFramework.DumbModeTestUtils
import com.intellij.testFramework.LoggedErrorProcessor
import com.intellij.testFramework.LoggedErrorProcessor.Action
import me.tbsten.katachi.intellij.ide.KatachiBundle
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.templateRef
import me.tbsten.katachi.intellij.testing.withTemplates

/** The gutter menu after a reload, in dumb mode and with many declarations, and its headings and mnemonics. */
internal class GutterMenuContentTest : GutterMenuTestBase() {
    fun `test 定義が読み直されると 描き直した ◆ のメニューは新しい答えになる`() {
        openMenu()
        val other = roleModel("api.Handler", layoutEntry(GutterFixtures.SERVICE_PATH))
        definitions.resolveWith(DeclarationSiteRef("HandlerRole.kt", 1), ResolvedSite.Found(roleFile("HandlerRole.kt"), 1))
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, other, projectRoot = root))
        redrawn()
        val shown = menus().single().shown()
        assertEquals(listOf("== Role: api.Handler", "Go to the definition of the role | HandlerRole.kt:1"), shown.take(2))
        assertEquals(false, shown.any { it.startsWith("New from template") })
    }

    fun `test dumb mode でも メニューを組めて 検査は選べる`() {
        val runCheck = RecordingAction("run")
        actions[GutterMenu.RUN_CHECK] = runCheck
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, service, projectRoot = root), explained())
        myFixture.configureByText(fileName, GutterFixtures.HEALTH_SERVICE_KT)
        DumbModeTestUtils.runInDumbModeSynchronously(project) {
            val handler = collectedInfos(myFixture.file).single().navigationHandler as GutterMenu
            assertTrue(handler.shown().toString(), handler.shown().any { it.contains("the rule that allows this: class HealthService") })
            choose(handler.row("Run the check"))
        }
        assertEquals(1, runCheck.events.size)
    }

    fun `test 宣言が 200 個のファイルでも ◆ ごとにメニューを持ち 同じ宣言元は 1 回だけ探す`() {
        val text = (1..200).joinToString("\n") { "class C$it" }
        val declarations = (1..200).map { declarationModel(SourceDeclarationKind.Class, "C$it", it, rules = listOf(GutterFixtures.SERVICE_RULE)) }
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, service, projectRoot = root), listOf(roleFileDeclarations(service, fileDeclarations(GutterFixtures.SERVICE_PATH, *declarations.toTypedArray()))))
        myFixture.configureByText(fileName, text)
        val infos = collectedInfos(myFixture.file)
        assertEquals(200, infos.size)
        assertTrue(infos.all { it.navigationHandler is GutterMenu })
        assertEquals(setOf(GutterFixtures.SERVICE_RULE.declaredAt, DeclarationSiteRef("ServiceRole.kt", 1)), definitions.resolved.toSet())
        assertEquals("each site is looked up once per call of the daemon", 2, definitions.resolved.size)
    }

    fun `test ポップアップは見出しに判定と宣言を出し 行を速度検索の一覧に並べる`() {
        val menu = openMenu()
        val popup = menu.createPopup(com.intellij.openapi.actionSystem.DataContext.EMPTY_CONTEXT)
        try {
            assertEquals("Allowed — class HealthService", popup.listStep.title)
            assertEquals("the other files are behind one row", menu.shown().count { !it.startsWith("== ") && !it.startsWith("  ") }, popup.listStep.values.size)
            assertTrue(popup.listStep.hasSubstep(popup.listStep.values.first()).not())
        } finally {
            popup.cancel()
        }
    }

    fun `test テンプレートが 2 つ以上なら入れ子のメニューで 選ぶと選んだテンプレートでダイアログを開く`() {
        val two = base.withTemplates(templateRef(base, "service"), templateRef(base, "fake", title = "Fake service"))
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, two, projectRoot = root), listOf(roleFileDeclarations(two, fileDeclarations(GutterFixtures.SERVICE_PATH))))
        drawn(fileName, GutterFixtures.HEALTH_SERVICE_KT)
        val menu = menus().single()
        val submenu = menu.actionGroup(com.intellij.openapi.actionSystem.DataContext.EMPTY_CONTEXT).getChildren(null).filterIsInstance<GutterMenu.SubMenu>().single { it.templatePresentation.text == "New from template…" }
        assertTrue("a sub menu is hidden while indexing unless it is dumb aware", submenu.isDumbAware)
        assertTrue(submenu.isPopup)

        choose(menu.row("Fake service"))

        assertEquals(listOf(TemplateId(module(":arch").id, "domain.Service.fake")), effects.dialogs.map { it.initialTemplate })
    }

    fun `test ファイル名や規則や題の _ と & は ニーモニックにされず 行にそのまま出る`() {
        val oddRole = roleModel(
            "domain.Service",
            layoutEntry(GutterFixtures.SERVICE_PATH, matchedFiles = listOf(GutterFixtures.SERVICE_PATH, "res/layout/activity_main.xml", "res/Tom & Jerry.kt")),
        )
        val odd = oddRole.withTemplates(templateRef(oddRole, "fake", title = "Fake_service & co"), templateRef(oddRole, "real", title = "Real_service"))
        val rule = RuleRef("fun test_* & more", DeclarationSiteRef("ServiceRole.kt", 80))
        val file = roleFile()
        definitions.resolveWith(rule.declaredAt!!, ResolvedSite.Found(file, 80))
        definitions.resolveWith(DeclarationSiteRef("ServiceRole.kt", 1), ResolvedSite.Found(file, 1))
        val declared = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(rule))
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, odd, projectRoot = root), listOf(roleFileDeclarations(odd, fileDeclarations(GutterFixtures.SERVICE_PATH, declared))))
        drawn(fileName, GutterFixtures.HEALTH_SERVICE_KT)
        val menu = menus().single()

        val shown = menu.shown()
        assertTrue(shown.toString(), shown.contains("Go to the rule that allows this: fun test_* & more | ServiceRole.kt:80"))
        assertTrue(shown.toString(), shown.contains("  activity_main.xml | res/layout"))
        assertTrue(shown.toString(), shown.contains("  Tom & Jerry.kt | res"))
        assertTrue(shown.toString(), shown.contains("  Fake_service & co"))
        assertTrue(shown.toString(), shown.contains("  Real_service"))
        // What the popup itself puts on screen: the list item reads the presentation, mnemonic or not.
        val popup = menu.createPopup(com.intellij.openapi.actionSystem.DataContext.EMPTY_CONTEXT)
        try {
            val texts = popup.listStep.values.map { (it as PopupFactoryImpl.ActionItem).text }
            assertTrue(texts.toString(), texts.containsAll(listOf("Go to the rule that allows this: fun test_* & more", "New from template…")))
        } finally {
            popup.cancel()
        }
    }

    fun `test 行は 何が起きるかのアイコンを出し ほかのファイルの行はサブメニューを開く`() {
        val popup = openMenu().createPopup(com.intellij.openapi.actionSystem.DataContext.EMPTY_CONTEXT)
        try {
            val items = popup.listStep.values.map { it as PopupFactoryImpl.ActionItem }
            assertEquals(emptyList<String>(), items.filter { it.getIcon(false) == null }.map { it.text })
            val step = popup.listStep as com.intellij.openapi.ui.popup.ListPopupStep<Any>
            assertEquals(listOf("Open another file of the role (1)"), items.filter { step.hasSubstep(it) }.map { it.text })
        } finally {
            popup.cancel()
        }
    }

    fun `test 無効になっている土台のアクションを選んだら 何も起きなかったと知らせ dumb mode では知らせない`() {
        val refresh = RecordingAction("refresh")
        // The foundation's action is disabled through its template presentation, which the platform asks nobody to touch outside the action's own constructor.
        LoggedErrorProcessor.executeWith<RuntimeException>(object : LoggedErrorProcessor() {
            override fun processError(category: String, message: String, details: Array<out String>, t: Throwable?) = emptySet<Action>()
        }) { refresh.templatePresentation.isEnabled = false }
        actions[GutterMenu.REFRESH] = refresh
        val menu = openStaleMenu()

        choose(menu.row("Reload Definition"))
        assertEquals(emptyList<com.intellij.openapi.actionSystem.AnActionEvent>(), refresh.events)
        assertEquals(listOf(KatachiBundle.message("gutter.actionIgnored", "refresh")), balloons)

        balloons.clear()
        DumbModeTestUtils.runInDumbModeSynchronously(project) { choose(menu.row("Reload Definition")) }
        assertEquals("the platform says why itself while indexing", emptyList<String>(), balloons)
    }
}
