package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.RoleModel
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.markOf
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which ◆ are drawn red: [GutterMark.rejected]. */
class GutterMarkRejectedTest {
    private val path = GutterFixtures.SERVICE_PATH
    private val service = roleModel("domain.Service", layoutEntry(path))
    private val handler = roleModel("api.Handler", layoutEntry(path))
    private val healthService = SourceDeclaration(SourceDeclarationKind.Class, "HealthService", 7)

    private fun explained(verdict: DeclarationVerdict, role: RoleModel = service) =
        roleFileDeclarations(role, fileDeclarations(path, declarationModel(SourceDeclarationKind.Class, "HealthService", 7, verdict)))

    @Test
    fun `check が拒む判定の宣言だけが赤くなり 知らない判定は赤くしない`() {
        val verdicts = DeclarationVerdict.known + DeclarationVerdict.Unknown("Waived")
        assertEquals(
            listOf(DeclarationVerdict.Prohibited, DeclarationVerdict.Mismatched, DeclarationVerdict.Unexpected),
            verdicts.filter { markOf(fileRoles(path, service), listOf(healthService), listOf(explained(it))).rejected },
        )
    }

    @Test
    fun `Role のどれか 1 つが拒めば赤くなる`() {
        val explanations = listOf(explained(DeclarationVerdict.Allowed), explained(DeclarationVerdict.Unexpected, handler))
        assertEquals(true, markOf(fileRoles(path, service, handler), listOf(healthService), explanations).rejected)
    }

    @Test
    fun `判定がまだの宣言と ファイルに 1 つの ◆ は赤くしない`() {
        val notComputed = markOf(fileRoles(path, service), listOf(healthService), listOf(roleFileDeclarations(service, fileDeclarations(path))))
        val ofFile = markOf(fileRoles(path, service), listOf(healthService))
        assertEquals(listOf(false, false), listOf(notComputed.rejected, ofFile.rejected))
    }
}
