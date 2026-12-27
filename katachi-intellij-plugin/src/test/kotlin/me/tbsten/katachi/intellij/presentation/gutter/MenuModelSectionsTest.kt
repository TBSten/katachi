package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.ALL_ACTIONS
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.englishGutter
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.markOf
import me.tbsten.katachi.intellij.testing.menuInputOf
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.shown
import org.junit.Assert.assertEquals
import org.junit.Test

/** Menu sections: one per Role, and where the clickable rows lead. */
class MenuModelSectionsTest : MenuModelTestBase() {
    @Test
    fun `ファイルに 1 つの ◆ には この宣言の節が無く Role の節から始まり 題はファイルと Role`() {
        val roles = fileRoles(GutterFixtures.REPOSITORY_PATH, roleModel("data.Repository", layoutEntry(GutterFixtures.REPOSITORY_PATH)))
        val mark = markOf(roles, listOf(SourceDeclaration(SourceDeclarationKind.Class, "HealthRepository", 5)))
        val menu = MenuModel.of(menuInputOf(mark, roles), ALL_ACTIONS, englishGutter)
        assertEquals(listOf("== Role: data.Repository", "Go to the definition of the role | RepositoryRole.kt:1"), menu.shown().take(2))
        assertEquals("HealthRepository.kt — data.Repository", menu.title)
        assertEquals(setOf(MenuTarget.Site(module.id, DeclarationSiteRef("RepositoryRole.kt", 1))), menu.sites)
    }

    @Test
    fun `Role の節の見出しは Role の題か要約の 1 行目を後ろに付ける`() {
        fun heading(title: String?, summary: String?) = menu(role = service.copy(title = title, summary = summary)).shown().single { it.startsWith("== Role: ") }
        assertEquals("== Role: domain.Service — Services", heading("Services", "What the app does.\nMore."))
        assertEquals("== Role: domain.Service — What the app does.", heading(null, "What the app does.\nMore."))
        assertEquals("== Role: domain.Service", heading(null, null))
        assertEquals("a title that only repeats the name says nothing", "== Role: domain.Service", heading("Service", "What the app does."))
    }

    @Test
    fun `katachi が行を記録していないルールと Role の行は 押せず そう書いてある`() {
        val menu = menu(role = service.copy(declaredAt = null), declarations = listOf(allowedHealthService.copy(rules = listOf(RuleRef("import **", null)))))
        assertEquals(
            listOf("(disabled) Go to the rule that allows this: import ** (no line was recorded)", "(disabled) Go to the definition of the role (no line was recorded)"),
            menu.shown().filter { it.startsWith("(disabled)") },
        )
    }

    @Test
    fun `Role が 2 つ当たれば Role ごとの節に分け この宣言の行はどの Role の話かを言い 検査は 1 度だけ`() {
        val handler = roleModel("api.Handler", layoutEntry(path, matchedFiles = listOf(path, "src/api/Other.kt")))
        val roles = fileRoles(path, service, handler)
        val rejected = allowedHealthService.copy(verdict = DeclarationVerdict.Unexpected, rules = emptyList())
        val mark = markOf(roles, listOf(healthService), listOf(explained(service, allowedHealthService), explained(handler, rejected)))
        val menu = MenuModel.of(menuInputOf(mark, roles), ALL_ACTIONS, englishGutter)
        val shown = menu.shown()
        assertEquals(listOf("== This declaration", "== Role: domain.Service", "== Role: api.Handler", "== Whole project"), shown.filter { it.startsWith("== ") })
        assertEquals(
            listOf("Go to the rule that allows this: class HealthService (domain.Service)", "Go to the allow list (ktFileContent) (api.Handler)"),
            menu.rows().take(2).map { it.text },
        )
        assertEquals("one role that rejects it is enough", "Not allowed — class HealthService", menu.title)
        assertEquals(1, shown.count { it.startsWith("Run the check") })
        assertEquals(1, shown.count { it.startsWith("New from template") })
    }

    @Test
    fun `押せる行の飛び先の宣言元は 組み立てる前に分かる`() {
        val sites = menu(missing = listOf(RuleRef("class X", DeclarationSiteRef("ServiceRole.kt", 82)))).sites.map { it.site }
        assertEquals(
            setOf(GutterFixtures.SERVICE_RULE.declaredAt, DeclarationSiteRef("ServiceRole.kt", 82), DeclarationSiteRef("ServiceRole.kt", 1)),
            sites.toSet(),
        )
    }
}
