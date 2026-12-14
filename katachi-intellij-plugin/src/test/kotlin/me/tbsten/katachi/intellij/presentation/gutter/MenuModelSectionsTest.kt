package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationSiteRef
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
    fun `ファイルに 1 つの ◆ には許可元の行が無く Role の行から始まる`() {
        val roles = fileRoles(GutterFixtures.REPOSITORY_PATH, roleModel("data.Repository", layoutEntry(GutterFixtures.REPOSITORY_PATH)))
        val mark = markOf(roles, listOf(SourceDeclaration(SourceDeclarationKind.Class, "HealthRepository", 5)))
        val menu = MenuModel.of(menuInputOf(mark, roles), ALL_ACTIONS, englishGutter)
        assertEquals("◇ Role data.Repository | RepositoryRole.kt:1", menu.shown().first())
        assertEquals("HealthRepository.kt — data.Repository", menu.title)
        assertEquals(setOf(MenuTarget.Site(module.id, DeclarationSiteRef("RepositoryRole.kt", 1))), menu.sites)
    }

    @Test
    fun `Role が 2 つ当たれば Role ごとの節に分け 検査と更新は 1 度だけ`() {
        val handler = roleModel("api.Handler", layoutEntry(path, matchedFiles = listOf(path, "src/api/Other.kt")))
        val roles = fileRoles(path, service, handler)
        val mark = markOf(roles, listOf(healthService), listOf(explained(service, allowedHealthService), explained(handler, allowedHealthService)))
        val shown = MenuModel.of(menuInputOf(mark, roles), ALL_ACTIONS, englishGutter).shown()
        assertEquals(listOf("== domain.Service", "== api.Handler"), shown.filter { it.startsWith("== ") && !it.startsWith("== Other") })
        assertEquals(1, shown.count { it.startsWith("▶ Run") })
        assertEquals(1, shown.count { it == "⟳ Reload Definition" })
        assertEquals(1, shown.count { it.startsWith("+ New domain.Service") })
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
