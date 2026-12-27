package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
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
import java.nio.file.Files
import java.nio.file.Path

internal abstract class GutterMenuTestBase : GutterTestBase() {
    internal val fileName = "HealthService.kt"

    internal val legacy = "src/main/kotlin/com/example/service/LegacyStatusService.kt"

    internal val base = roleModel("domain.Service", layoutEntry(GutterFixtures.SERVICE_PATH, matchedFiles = listOf(GutterFixtures.SERVICE_PATH, legacy)))

    internal val service = base.withTemplates(templateRef(base, "service"))

    internal val templateId get() = TemplateId(module(":arch").id, "domain.Service.service")

    internal lateinit var root: Path

    override fun setUp() {
        super.setUp()
        root = Files.createTempDirectory("katachi-gutter-menu").toRealPath()
        // The sibling files are real files on disk, outside the project the test fixture owns.
        VfsRootAccess.allowRootAccess(testRootDisposable, root.toString())
    }

    override fun tearDown() {
        try {
            FileUtil.delete(root.toFile())
        } finally {
            super.tearDown()
        }
    }

    internal fun explained() = listOf(
        roleFileDeclarations(
            service,
            fileDeclarations(
                GutterFixtures.SERVICE_PATH,
                declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE)),
            ),
        ).let { it.copy(constraint = it.constraint.copy(declaredAt = DeclarationSiteRef("ServiceRole.kt", 73))) },
    )

    /** A `ServiceRole.kt` with enough lines for the sites the rows open. */
    internal fun roleFile(name: String = "ServiceRole.kt") = myFixture.addFileToProject(name, (1..100).joinToString("\n") { "// line $it" }).virtualFile

    /** Opens HealthService.kt under [root]; the one ◆'s menu. With [resolveSites] the definition finds the lines in `ServiceRole.kt`. */
    internal fun openMenu(resolveSites: Boolean = true): GutterMenu {
        if (resolveSites) {
            val file = roleFile()
            definitions.resolveWith(GutterFixtures.SERVICE_RULE.declaredAt!!, ResolvedSite.Found(file, 80))
            definitions.resolveWith(DeclarationSiteRef("ServiceRole.kt", 1), ResolvedSite.Found(file, 1))
        }
        ready(fileName, fileRoles(GutterFixtures.SERVICE_PATH, service, projectRoot = root), explained())
        drawn(fileName, GutterFixtures.HEALTH_SERVICE_KT)
        return menus().single()
    }

    /** [openMenu] once the file has an unsaved edit: the menu then offers to read the definition again. */
    internal fun openStaleMenu(): GutterMenu {
        openMenu()
        typeAtStart("// a note\n")
        redrawn()
        return menus().single()
    }
}
