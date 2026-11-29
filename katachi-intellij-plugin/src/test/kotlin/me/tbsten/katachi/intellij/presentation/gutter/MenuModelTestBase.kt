package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationModel
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.RoleFileDeclarations
import me.tbsten.katachi.intellij.model.RoleModel
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.ALL_ACTIONS
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.englishGutter
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.markOf
import me.tbsten.katachi.intellij.testing.menuInputOf
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.templateRef
import me.tbsten.katachi.intellij.testing.withTemplates

abstract class MenuModelTestBase {
    internal val path = GutterFixtures.SERVICE_PATH

    internal val legacy = "src/main/kotlin/com/example/service/LegacyStatusService.kt"

    internal val service: RoleModel = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path, legacy))).withTemplates(templateRef(roleModel("domain.Service"), "service"))

    internal val serviceNoTemplate: RoleModel = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path, legacy)))

    internal val healthService = SourceDeclaration(SourceDeclarationKind.Class, "HealthService", 7)

    internal val healthCache = SourceDeclaration(SourceDeclarationKind.Class, "HealthCache", 13)

    internal val module = module(":arch")

    internal fun explained(role: RoleModel, vararg declarations: DeclarationModel, missing: List<RuleRef> = emptyList(), constraintAt: DeclarationSiteRef? = DeclarationSiteRef("ServiceRole.kt", 73)): RoleFileDeclarations =
        roleFileDeclarations(role, fileDeclarations(path, *declarations, missing = missing)).let { it.copy(constraint = it.constraint.copy(declaredAt = constraintAt)) }

    internal val allowedHealthService = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE))

    internal fun menu(
        role: RoleModel = service,
        declarations: List<DeclarationModel> = listOf(allowedHealthService),
        sources: List<SourceDeclaration> = listOf(healthService),
        stale: Boolean = false,
        missing: List<RuleRef> = emptyList(),
        unresolved: Map<DeclarationSiteRef, String> = emptyMap(),
        availability: MenuAvailability = ALL_ACTIONS,
        index: Int = 0,
    ): MenuModel {
        val roles = fileRoles(path, role)
        val mark = markOf(roles, sources, listOf(explained(role, *declarations.toTypedArray(), missing = missing)), stale, index)
        return MenuModel.of(menuInputOf(mark, roles, unresolved), availability, englishGutter)
    }
}
