package me.tbsten.katachi.test.architecture.spec

import me.tbsten.katachi.test.architecture.projectArchitecture
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.pascalCase

class DeclarationSiteSpec : FreeSpec({
    "group ごとに、その group の名前から決まるファイルで宣言されている" {
        // The naming rule is the whole convention, so it is checked rather than listed: a
        // group named `"debug-menu"` belongs in `DebugMenuGroup.kt`, and `pascalCase` is the
        // same conversion katachi applies to a captured wildcard.
        //
        // `gradle()`'s own group and roles are declared inside katachi, not here, so they
        // are excluded. Where they are declared is katachi's own behaviour, checked by katachi's tests.
        projectArchitecture.allGroups.filterNot { it.qualifiedName in gradleOwnDeclarations }.forEach { group ->
            group.declaredAt.fileName shouldBe "${group.name.pascalCase}Group.kt"
        }
    }

    "役割ごとに、その役割の名前から決まるファイルで宣言されている" {
        projectArchitecture.allRoles.filterNot { it.qualifiedName in libraryDeclaredRoles }.forEach { role ->
            role.declaredAt.fileName shouldBe "${role.name.pascalCase}Role.kt"
        }
    }
})

internal const val GRADLE_GROUP: String = "DevSupport.BuildSystem.Gradle"

internal val gradleOwnDeclarations = setOf(
    "$GRADLE_GROUP",
    "$GRADLE_GROUP.GradleWrapper",
    "$GRADLE_GROUP.GradleWrapper.LauncherScript",
    "$GRADLE_GROUP.GradleWrapper.WrapperJar",
    "$GRADLE_GROUP.GradleWrapper.WrapperProperties",
    "$GRADLE_GROUP.SettingsScript",
    "$GRADLE_GROUP.BuildScript",
    "$GRADLE_GROUP.GradleProperties",
    "$GRADLE_GROUP.VersionCatalog",
    "$GRADLE_GROUP.DaemonJvmProperties",
)

internal const val KATACHI_DEFINITION_GROUP: String = "Library.Testing.ArchitectureTest.ArchitectureDefinition"

/** The roles katachi-konsist's `katachiDefinition()` declares at its call in `ArchitectureDefinitionGroup.kt`. */
private val katachiDefinitionOwnRoles = setOf(
    "$KATACHI_DEFINITION_GROUP.KatachiDefinition",
    "$KATACHI_DEFINITION_GROUP.GroupDefinition",
    "$KATACHI_DEFINITION_GROUP.RoleDefinition",
    "$KATACHI_DEFINITION_GROUP.KatachiDefinitionSpec",
)

/** Roles whose declaration site is a library call rather than a `<Name>Role.kt` of their own. */
private val libraryDeclaredRoles = gradleOwnDeclarations + katachiDefinitionOwnRoles
