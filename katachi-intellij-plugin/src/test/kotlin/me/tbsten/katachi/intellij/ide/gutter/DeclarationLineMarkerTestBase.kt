package me.tbsten.katachi.intellij.ide.gutter

import me.tbsten.katachi.intellij.model.DeclarationModel
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel

internal abstract class DeclarationLineMarkerTestBase : GutterTestBase() {
    internal val service = roleModel("domain.Service", layoutEntry(GutterFixtures.SERVICE_PATH))

    internal val handler = roleModel("api.Handler", layoutEntry(GutterFixtures.SERVICE_PATH))

    internal val repository = roleModel("data.Repository", layoutEntry(GutterFixtures.REPOSITORY_PATH))

    internal val serviceFile = "HealthService.kt"

    internal fun allowedService(vararg extra: DeclarationModel) = listOf(
        roleFileDeclarations(
            service,
            fileDeclarations(
                GutterFixtures.SERVICE_PATH,
                declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE)),
                *extra,
            ),
        ),
    )

    internal val memberRule = RuleRef("private val healthRepository", DeclarationSiteRef("ServiceRole.kt", 81))

    internal val functionRule = RuleRef("fun currentHealth", DeclarationSiteRef("ServiceRole.kt", 82))

    internal fun serviceWithMembers(vararg members: DeclarationModel) = listOf(
        roleFileDeclarations(
            service,
            fileDeclarations(
                GutterFixtures.SERVICE_PATH,
                declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE), members = members.toList()),
            ),
        ),
    )

    internal val packageRule = RuleRef("package com.example.**", DeclarationSiteRef("ServiceRole.kt", 70))

    internal val importRule = RuleRef("import com.example.**", DeclarationSiteRef("ServiceRole.kt", 71))

    internal fun serviceWithHeader(vararg imports: DeclarationModel, packageLine: DeclarationModel? = null) = listOf(
        roleFileDeclarations(
            service,
            fileDeclarations(
                GutterFixtures.SERVICE_PATH,
                declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE)),
                packageLine = packageLine,
                imports = imports.toList(),
            ),
        ),
    )
}
