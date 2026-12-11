package me.tbsten.katachi.intellij.presentation.authoring

import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.englishAuthoring
import org.junit.Assert.assertEquals
import org.junit.Test

/** Marks when two Roles are bound to the same line. */
class DefinitionGutterMarksSharedTest : DefinitionGutterMarksTestBase() {
    @Test
    fun `同じ template の行に 2つの役割が結ばれたら 両方の template を サブメニューで選べ ツールウィンドウでも両方見られる`() {
        val roles = twoRolesOfOneHelper()

        val template = DefinitionGutterMarks.of(bound(AnchorKind.Template, "*Service.kt", 4, *roles), definitionFile, root, stale = false, englishAuthoring)!!

        assertEquals("katachi: generate from a.Service, b.Service", template.tooltip)
        val menu = template.menu(both, englishAuthoring)
        val submenus = menu.items.filterIsInstance<DefinitionMenuItem.Submenu>()
        assertEquals(listOf("+ Generate from this template…", "⊞ Show in the tool window"), submenus.map { it.text })
        assertEquals(listOf("a.Service: Service", "b.Service: Service"), submenus[0].rows.map { it.text })
        assertEquals(
            listOf("a.Service.service", "b.Service.service").map { DefinitionMenuTarget.Generate(TemplateId(arch, it), definitionFile) },
            submenus[0].rows.map { it.target },
        )
        assertEquals(
            listOf("a.Service.service", "b.Service.service").map { DefinitionMenuTarget.Reveal(TemplateId(arch, it)) },
            submenus[1].rows.map { it.target },
        )
    }

    @Test
    fun `役割の ◆ に2つの役割が結ばれたら それぞれの template だけを それぞれの節に出す`() {
        val role = DefinitionGutterMarks.of(bound(AnchorKind.Role, "Service", 2, *twoRolesOfOneHelper()), definitionFile, root, stale = false, englishAuthoring)!!

        assertEquals("katachi: a.Service, b.Service — 2 files", role.tooltip)
        assertEquals(listOf("a.Service.service"), role.roles[0].templates.map { it.id.template })
        assertEquals(listOf("b.Service.service"), role.roles[1].templates.map { it.id.template })
    }
}
