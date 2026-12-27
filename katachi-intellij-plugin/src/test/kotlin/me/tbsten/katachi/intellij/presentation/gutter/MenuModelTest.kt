package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationModel
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ALL_ACTIONS
import me.tbsten.katachi.intellij.testing.DEFINITION_ROOT
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.shown
import me.tbsten.katachi.intellij.testing.templateRef
import me.tbsten.katachi.intellij.testing.withTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rows of the ◆ menu (design 2.3): their order, text, targets and when each can be chosen. */
class MenuModelTest : MenuModelTestBase() {
    @Test
    fun `許可された宣言のメニューは 題が判定を言い 行は この宣言 Role プロジェクト全体 の節に分かれる`() {
        assertEquals(
            listOf(
                "== This declaration",
                "Go to the rule that allows this: class HealthService | ServiceRole.kt:80",
                "== Role: domain.Service",
                "Go to the definition of the role | ServiceRole.kt:1",
                "Open another file of the role (1) >",
                "  LegacyStatusService.kt | src/main/kotlin/com/example/service",
                "New from template…",
                "== Whole project",
                "Run the check (:arch:test)",
            ),
            menu().shown(),
        )
        assertEquals("Allowed — class HealthService", menu().title)
    }

    @Test
    fun `許可元の行は許可リストの行の宣言元へ 兄弟は開くファイルへ`() {
        val rows = menu().rows()
        assertEquals(MenuTarget.Site(module.id, GutterFixtures.SERVICE_RULE.declaredAt!!), rows[0].target)
        assertEquals(MenuTarget.Site(module.id, DeclarationSiteRef("ServiceRole.kt", 1)), rows[1].target)
        assertEquals(MenuTarget.OpenFile(DEFINITION_ROOT.resolve(legacy)), rows[2].target)
        assertEquals(MenuTarget.Generate(TemplateId(module.id, "domain.Service.service"), DEFINITION_ROOT.resolve(path)), rows[3].target)
        assertEquals(MenuTarget.RunCheck, rows[4].target)
        assertEquals("a fresh definition is not offered to be read again", 5, rows.size)
    }

    @Test
    fun `どの行も 選ぶと何が起きるかのアイコンを持つ`() {
        fun icons(menu: MenuModel) = menu.items.mapNotNull { item ->
            when (item) {
                is MenuItem.Row -> item.icon
                is MenuItem.Submenu -> item.icon
                is MenuItem.Section -> null
            }
        }
        assertEquals(listOf(MenuIcon.GoTo, MenuIcon.GoTo, MenuIcon.OpenFile, MenuIcon.New, MenuIcon.RunCheck), icons(menu()))
        assertEquals(MenuIcon.Reload, icons(menu(stale = true)).first())
        assertEquals(MenuIcon.Reload, icons(menu(declarations = emptyList())).first())
    }

    @Test
    fun `許可リストの行が 2 つ当たれば 最初の行に プラス 1 を付ける`() {
        val two = allowedHealthService.copy(rules = listOf(GutterFixtures.SERVICE_RULE, RuleRef("class *Service", DeclarationSiteRef("ServiceRole.kt", 82))))
        assertEquals("Go to the rule that allows this: class HealthService +1 | ServiceRole.kt:80", menu(declarations = listOf(two)).declarationRow())
    }

    @Test
    fun `どの行も許さない宣言は ktFileContent の行へ`() {
        val unexpected = declarationModel(SourceDeclarationKind.Class, "HealthCache", 13, DeclarationVerdict.Unexpected)
        val menu = menu(declarations = listOf(allowedHealthService, unexpected), sources = listOf(healthService, healthCache), index = 1)
        assertEquals("Go to the allow list (ktFileContent) | ServiceRole.kt:73", menu.declarationRow())
        assertEquals(MenuTarget.Site(module.id, DeclarationSiteRef("ServiceRole.kt", 73)), menu.rows().first().target)
        assertEquals("Not allowed — class HealthCache", menu.title)
    }

    @Test
    fun `禁止の行と形の違う行も その行の宣言元へ 題はどちらも許可されていないと言う`() {
        val prohibited = declarationModel(SourceDeclarationKind.Class, "HealthCache", 13, DeclarationVerdict.Prohibited, rules = listOf(RuleRef("not.class *Cache", DeclarationSiteRef("ServiceRole.kt", 85))))
        val mismatched = declarationModel(SourceDeclarationKind.Class, "HealthCache", 13, DeclarationVerdict.Mismatched, rules = listOf(GutterFixtures.SERVICE_RULE), difference = "must be public")
        fun menuOf(declaration: DeclarationModel) = menu(declarations = listOf(declaration), sources = listOf(healthCache))
        assertEquals("Go to the rule that prohibits this: not.class *Cache | ServiceRole.kt:85", menuOf(prohibited).declarationRow())
        assertEquals("Go to the rule this does not match: class HealthService — must be public | ServiceRole.kt:80", menuOf(mismatched).declarationRow())
        assertEquals(listOf("Not allowed — class HealthCache"), listOf(prohibited, mismatched).map { menuOf(it).title }.distinct())
    }

    @Test
    fun `許可された class のメンバが違反なら 題がその件数を言う`() {
        fun member(name: String, verdict: DeclarationVerdict) = declarationModel(SourceDeclarationKind.Val, name, 8, verdict)
        fun title(vararg members: DeclarationModel) = menu(declarations = listOf(allowedHealthService.copy(members = members.toList()))).title
        assertEquals("Allowed, but 1 member is rejected — class HealthService", title(member("id", DeclarationVerdict.Unexpected), member("name", DeclarationVerdict.Allowed)))
        assertEquals("Allowed, but 2 members are rejected — class HealthService", title(member("id", DeclarationVerdict.Unexpected), member("name", DeclarationVerdict.Prohibited)))
    }

    @Test
    fun `知らない判定は 題がそう言い この宣言の節は出さない`() {
        val menu = menu(declarations = listOf(allowedHealthService.copy(verdict = DeclarationVerdict.Unknown("Waived"))))
        assertEquals("Judged Waived by a newer katachi — class HealthService", menu.title)
        assertEquals("== Role: domain.Service", menu.shown().first())
    }

    @Test
    fun `定義の後に足した宣言は 更新すると許可元が分かると言って 更新に飛ばす`() {
        val menu = menu(declarations = emptyList())
        assertEquals("Reload Definition to see what allows this", menu.declarationRow())
        assertEquals(MenuTarget.Refresh, menu.rows().first().target)
        assertEquals("Not judged yet — class HealthService", menu.title)
    }

    @Test
    fun `足りない行はこのファイルで足りない節に並び 宣言元へ飛べる`() {
        val missing = listOf(RuleRef("class DefaultGetUser", DeclarationSiteRef("ServiceRole.kt", 82)))
        assertEquals(
            listOf("== Missing in this file (1)", "Go to the rule: class DefaultGetUser | ServiceRole.kt:82", "== Role: domain.Service"),
            menu(missing = missing).shown().subList(2, 5),
        )
        assertFalse("no heading when nothing is missing", menu().shown().any { it.startsWith("== Missing") })
    }

    @Test
    fun `定義が古いと 更新が先頭に来て 題と兄弟の行も古いと言う`() {
        val menu = menu(stale = true)
        val shown = menu.shown()
        assertEquals("Reload Definition", shown.first())
        assertEquals(1, menu.rows().count { it.target == MenuTarget.Refresh })
        assertEquals("Allowed (stale) — class HealthService", menu.title)
        assertTrue("files made since are not listed: $shown", shown.contains("Open another file of the role (1, stale) >"))
    }

    @Test
    fun `古くても 更新しないと分からない宣言の行があれば 更新の行は重ねない`() {
        val menu = menu(declarations = emptyList(), stale = true)
        assertEquals(listOf("Reload Definition to see what allows this"), menu.rows().filter { it.target == MenuTarget.Refresh }.map { it.text })
    }

    @Test
    fun `テンプレートが無ければ 次のファイルの行は無く 2 つ以上なら入れ子のメニューになる`() {
        assertFalse(menu(role = serviceNoTemplate).shown().any { it.startsWith("New from") })
        val base = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path)))
        val two = base.withTemplates(templateRef(base, "service"), templateRef(base, "fake", title = "Fake service"))
        val menu = menu(role = two)
        val submenu = menu.items.filterIsInstance<MenuItem.Submenu>().single()
        assertEquals("New from template…", submenu.text)
        assertEquals(listOf("domain.Service.service", "Fake service"), submenu.rows.map { it.text })
        assertEquals(listOf(TemplateId(module.id, "domain.Service.service"), TemplateId(module.id, "domain.Service.fake")), submenu.rows.map { (it.target as MenuTarget.Generate).template })
    }

    @Test
    fun `同じテンプレートを持つ entry が複数あっても 1 つにまとめる`() {
        val base = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path)), layoutEntry("other.kt"))
        val same = templateRef(base, "service")
        val role = base.copy(layout = base.layout.map { it.copy(template = same) })
        assertEquals(1, menu(role = role).rows().count { it.target is MenuTarget.Generate })
    }

    @Test
    fun `兄弟が無ければ その行は出さず 見つからなかった宣言元の行は押せない`() {
        val alone = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path)))
        assertFalse(menu(role = alone).shown().any { it.startsWith("Open another file") })
        val rule = GutterFixtures.SERVICE_RULE.declaredAt!!
        assertEquals(
            "(disabled) Go to the rule that allows this: class HealthService | (declaration not found: no file of that name)",
            menu(unresolved = mapOf(rule to "no file of that name")).declarationRow(),
        )
    }

    @Test
    fun `15 件を超える兄弟は 残りの件数の押せない行で終わる`() {
        val files = (1..20).map { "src/main/kotlin/com/example/service/S$it.kt" }
        val many = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path) + files))
        val shown = menu(role = many).shown()
        assertTrue(shown.contains("Open another file of the role (20) >"))
        assertEquals(15, shown.count { Regex(" *S\\d+\\.kt \\| .*").matches(it) })
        assertTrue(shown.contains("  (disabled) … and 5 more"))
    }

    @Test
    fun `検査が走っている間は 検査の行が検査中で押せず アクションが無ければ検査も更新も押せない`() {
        assertEquals("(disabled) Checking…", menu(availability = ALL_ACTIONS.copy(checkRunning = true)).shown().last())
        val none = menu(stale = true, availability = MenuAvailability(runCheck = false, refresh = false, checkRunning = false)).shown()
        assertEquals(listOf("(disabled) Reload Definition", "(disabled) Run the check (:arch:test)"), listOf(none.first(), none.last()))
        val runCheck = menu(stale = true, availability = ALL_ACTIONS.copy(refresh = false)).rows()
        assertTrue(runCheck.first { it.target == MenuTarget.RunCheck }.enabled)
        assertFalse(runCheck.first { it.target == MenuTarget.Refresh }.enabled)
    }

    /** The row under "This declaration". */
    private fun MenuModel.declarationRow(): String = shown().let { it[it.indexOf("== This declaration") + 1] }
}
