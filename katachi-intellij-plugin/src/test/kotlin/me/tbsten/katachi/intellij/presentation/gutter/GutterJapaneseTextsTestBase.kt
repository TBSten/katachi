package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationModel
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.RoleModel
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.markOf
import me.tbsten.katachi.intellij.testing.menuInputOf
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.templateRef
import me.tbsten.katachi.intellij.testing.withTemplates

abstract class GutterJapaneseTextsTestBase {
    internal val path = GutterFixtures.SERVICE_PATH

    internal val legacy = "src/main/kotlin/com/example/service/LegacyStatusService.kt"

    internal val service: RoleModel = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path, legacy)))
        .withTemplates(templateRef(roleModel("domain.Service"), "service"))

    internal val healthService = SourceDeclaration(SourceDeclarationKind.Class, "HealthService", 7)

    internal val allowed = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(GutterFixtures.SERVICE_RULE))

    internal fun mark(declaration: DeclarationModel = allowed, stale: Boolean = false, missing: List<RuleRef> = emptyList(), role: RoleModel = service): Pair<GutterMark, MenuInput> {
        val roles = fileRoles(path, role)
        val explanation = roleFileDeclarations(role, fileDeclarations(path, declaration, missing = missing))
            .let { it.copy(constraint = it.constraint.copy(declaredAt = DeclarationSiteRef("ServiceRole.kt", 73))) }
        val mark = markOf(roles, listOf(healthService), listOf(explanation), stale)
        return mark to menuInputOf(mark, roles)
    }

    internal fun tooltip(declaration: DeclarationModel = allowed, stale: Boolean = false, strings: GutterStrings): String {
        val roles = fileRoles(path, service)
        val explanation = roleFileDeclarations(service, fileDeclarations(path, declaration))
        return GutterMarks.of(GutterInput(roles, listOf(explanation), listOf(healthService), SourceFileKind.Kotlin, stale), strings).single().tooltip
    }

    internal fun textsOf(s: GutterStrings): List<Pair<String, String>> = listOf(
        "staleSuffix" to s.staleSuffix, "reloadFailed" to s.reloadFailed("x"), "failureCompilation" to s.failureCompilation,
        "failureTaskNotFound" to s.failureTaskNotFound, "failureArchitectureNotSet" to s.failureArchitectureNotSet,
        "failureProcessorRejected" to s.failureProcessorRejected, "failureDefinitionRejected" to s.failureDefinitionRejected,
        "failureGradle" to s.failureGradle, "failureJsonMissing" to s.failureJsonMissing, "failureJsonMalformed" to s.failureJsonMalformed,
        "failureJsonIncompatible" to s.failureJsonIncompatible, "failureCancelled" to s.failureCancelled, "notComputed" to s.notComputed,
        "allowedBy" to s.allowedBy("r"), "membersRejected" to s.membersRejected(2), "prohibitedBy" to s.prohibitedBy("r"), "mismatched" to s.mismatched("r"), "unexpected" to s.unexpected,
        "judgedByNewer" to s.judgedByNewer("v"), "unrecordedRule" to s.unrecordedRule, "menuReloadToSee" to s.menuReloadToSee,
        "stateAllowed" to s.stateAllowed, "stateMembersRejected" to s.stateMembersRejected(2), "stateRejected" to s.stateRejected,
        "stateNotComputed" to s.stateNotComputed, "stateJudgedByNewer" to s.stateJudgedByNewer("v"), "declarationSection" to s.declarationSection,
        "goToAllowingRule" to s.goToAllowingRule("r"), "goToProhibitingRule" to s.goToProhibitingRule("r"), "goToMismatchedRule" to s.goToMismatchedRule("r"),
        "goToAllowList" to s.goToAllowList, "underRole" to s.underRole("t", "a.B"), "missingSection" to s.missingSection(2), "goToRule" to s.goToRule("r"),
        "declarationNotFound" to s.declarationNotFound("why"), "siteNotRecorded" to s.siteNotRecorded("t"),
        "roleSection" to s.roleSection("a.B"), "goToRole" to s.goToRole,
        "openSibling" to s.openSibling(3, false), "openSiblingStale" to s.openSibling(3, true),
        "moreSiblings" to s.moreSiblings(4), "newFromTemplate" to s.newFromTemplate, "projectSection" to s.projectSection, "checking" to s.checking,
        "runCheck" to s.runCheck(":a:test"), "reload" to s.reload, "stalePrefix" to s.stalePrefix, "rejected" to s.rejected("", "A"),
        "rejectedBy" to s.rejected("\"c\" (a.B)", "A"), "declaredAt" to s.declaredAt("A.kt:1"),
    )

    internal companion object {
        val JAPANESE = Regex("[\\u3040-\\u30ff\\u4e00-\\u9fff]")

        /** An argument left in a text: `{0}`. `katachi { architecture }` is the DSL, not one. */
        val PLACEHOLDER = Regex("\\{\\d")
    }
}
