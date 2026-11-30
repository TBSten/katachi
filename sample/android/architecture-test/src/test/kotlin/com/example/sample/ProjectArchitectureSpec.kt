package com.example.sample

import com.example.sample.app.appGroup
import com.example.sample.data.dataGroup
import com.example.sample.feature.featureComponent
import com.example.sample.feature.featureGroup
import com.example.sample.feature.featureTest
import com.example.sample.feature.route
import com.example.sample.feature.viewModel
import com.example.sample.gradle.gradleGroup
import com.example.sample.testing.testingGroup
import com.example.sample.tool.toolGroup
import com.example.sample.ui.uiGroup
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.Documented
import me.tbsten.katachi.dsl.Examples
import me.tbsten.katachi.dsl.Title
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.pascalCase
import me.tbsten.katachi.konsist.katachi.katachiDefinition

@OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
class ProjectArchitectureSpec : FreeSpec({
    "every declared group is in the model, in declaration order" {
        projectArchitecture.allGroups.map { it.qualifiedName } shouldContainExactly
            listOf("KatachiDefinition", "Feature", "Ui", "Data", "App", "Testing", "Gradle", "Gradle.GradleWrapper", "Tool")
    }

    "every declared role is in the model under the right group" {
        projectArchitecture.allRoles.map { it.qualifiedName }.toSet() shouldBe setOf(
            "Feature.Screen",
            "Feature.ViewModel",
            "Feature.Route",
            "Feature.FeatureComponent",
            "Feature.FeatureTest",
            "Ui.Component",
            "Ui.Theme",
            "Ui.UiCore",
            "Ui.PreviewRoot",
            "Ui.Navigation",
            "Data.RepositoryInterface",
            "Data.RepositoryImplementation",
            "App.ActivityEntrypoint",
            "App.ApplicationEntrypoint",
            "App.AndroidManifest",
            "App.ProguardRules",
            "App.AndroidResource",
            "Testing.Fake",
            "Testing.ProjectArchitectureSpec",
            "Testing.DefinitionSections",
            "Testing.GeneratedDocumentation",
            "Testing.LayoutSnapshot",
            "Testing.BaselineFile",
            "Gradle.SettingsScript",
            "Gradle.BuildScript",
            "Gradle.GradleProperties",
            "Gradle.VersionCatalog",
            "Gradle.DaemonJvmProperties",
            "Gradle.GradleWrapper.LauncherScript",
            "Gradle.GradleWrapper.WrapperJar",
            "Gradle.GradleWrapper.WrapperProperties",
            "Tool.Git",
            "Tool.Documentation",
            "KatachiDefinition.ArchitectureDefinitionEntry",
            "KatachiDefinition.GroupDefinition",
            "KatachiDefinition.RoleDefinition",
            "KatachiDefinition.ProjectArchitectureTest",
        )
    }

    "a role's declaration site is a line number in the file that declares it" {
        val screen = projectArchitecture.allRoles.single { it.qualifiedName == "Feature.Screen" }
        screen.declaredAt.fileName shouldBe "ScreenRole.kt"
        // The exact line churns on every edit; that it is a real line is the point.
        (screen.declaredAt.lineNumber > 0) shouldBe true
    }

    "each group is declared in the file its name determines" {
        // The naming rule is the whole convention, so it is checked rather than listed: a
        // group named `"debug-menu"` belongs in `DebugMenuGroup.kt`, using `pascalCase` -- the
        // same conversion a template can call explicitly on a captured value
        // (`captureValue(...).pascalCase`). katachi itself never applies one on its own.
        //
        // `Gradle` and everything nested under it are left out: they are declared by
        // katachi's own `gradle()`, not by this convention — see the dedicated test below.
        projectArchitecture.allGroups.filterNot { it.qualifiedName.isDeclaredByLibraryCall() }.forEach { group ->
            group.declaredAt.fileName shouldBe "${group.name.pascalCase}Group.kt"
        }
    }

    "each role is declared in the file its name determines" {
        projectArchitecture.allRoles.filterNot { it.qualifiedName.isDeclaredByLibraryCall() }.forEach { role ->
            role.declaredAt.fileName shouldBe "${role.name.pascalCase}Role.kt"
        }
    }

    "Gradle and everything under it are declared at the single place that calls gradle()" {
        // katachi walks the stack trace past its own frames to capture the declaration site,
        // so the `"Gradle".group { }` written inside `gradle()` and the `name { }` inside it
        // collapse onto the first frame outside katachi -- the `gradle()` call in
        // `gradle/GradleGroup.kt` -- rather than onto their own lines. This is not an exception
        // to the "one declaration per file" convention; it shows there really is only one site.
        val gradleGroup = projectArchitecture.allGroups.single { it.qualifiedName == "Gradle" }
        gradleGroup.declaredAt.fileName shouldBe "GradleGroup.kt"

        val sites = (
            projectArchitecture.allGroups.filter { it.qualifiedName.isGradleGroupSubtree() }
                .map { it.declaredAt } +
                projectArchitecture.allRoles.filter { it.qualifiedName.isGradleGroupSubtree() }
                    .map { it.declaredAt }
            ).distinct()
        sites shouldBe listOf(gradleGroup.declaredAt)
    }

    "KatachiDefinition and its roles are declared at the single place that calls katachiDefinition()" {
        // The utility declares four roles, but a violation or a page names the one line that
        // called it, the same way as for `gradle()`: that line is where to allow or change them.
        val group = projectArchitecture.allGroups.single { it.qualifiedName == "KatachiDefinition" }
        group.declaredAt.fileName shouldBe "ProjectArchitecture.kt"

        val sites = (
            projectArchitecture.allGroups.filter { it.qualifiedName.isKatachiDefinitionSubtree() }.map { it.declaredAt } +
                projectArchitecture.allRoles.filter { it.qualifiedName.isKatachiDefinitionSubtree() }.map { it.declaredAt }
            ).distinct()
        sites shouldBe listOf(group.declaredAt)

        declarationSourceLines().getValue(group.declaredAt.fileName)[group.declaredAt.lineNumber - 1] shouldContain "katachiDefinition("
    }

    "declaration sites point at the declaring file, not at ProjectArchitecture.kt" {
        // The point of the split: neither `architecture { }` nor the extension functions are
        // `inline`, so the captured frame is the declaration's own and never the `uiGroup()`
        // call in ProjectArchitecture.kt. If katachi captured the frame one level out, every
        // declaration would collapse onto that one file.
        val fileNames = (
            projectArchitecture.allGroups.filterNot { it.qualifiedName.isKatachiDefinitionSubtree() }.map { it.declaredAt.fileName } +
                projectArchitecture.allRoles.filterNot { it.qualifiedName.isKatachiDefinitionSubtree() }.map { it.declaredAt.fileName }
            ).distinct()

        fileNames shouldNotContain "ProjectArchitecture.kt"
    }

    "a layout's declaration site is also the file that declares the role" {
        val screen = projectArchitecture.allRoles.single { it.qualifiedName == "Feature.Screen" }
        screen.layouts.single().declaredAt.fileName shouldBe "ScreenRole.kt"
    }

    "the captured line number holds the declaration itself" {
        // The tests above only prove the file name and that the line is positive. This one
        // reads the source back, so a one-frame shift — landing on the `uiGroup()` call in
        // ProjectArchitecture.kt, or on the `component()` call inside `UiGroup.kt` — fails
        // here. It is also what catches an `inline` slipping onto a group or role function,
        // since the remapped line number no longer holds the name. No line number is
        // hard-coded, so editing the declaration files does not break it.
        val sources = declarationSourceLines()

        projectArchitecture.allGroups.filterNot { it.qualifiedName.isDeclaredByLibraryCall() }.forEach { group ->
            val source = sources.getValue(group.declaredAt.fileName)
            source[group.declaredAt.lineNumber - 1] shouldContain "\"${group.name}\""
        }
        projectArchitecture.allRoles.filterNot { it.qualifiedName.isDeclaredByLibraryCall() }.forEach { role ->
            val source = sources.getValue(role.declaredAt.fileName)
            source[role.declaredAt.lineNumber - 1] shouldContain "\"${role.name}\""
        }
    }

    "only the Gradle and Tool groups are documented = false" {
        // A declaration left unwritten has no Documented. Reading an omission as true happens here, on the reading side.
        val documentedByGroup =
            projectArchitecture.allGroups.associate { it.qualifiedName to (it[Documented] ?: true) }
        documentedByGroup shouldBe mapOf(
            "KatachiDefinition" to true,
            "Feature" to true,
            "Ui" to true,
            "Data" to true,
            "App" to true,
            "Testing" to true,
            "Gradle" to false,
            "Gradle.GradleWrapper" to false,
            "Tool" to false,
        )
    }

    "only the roles of the Gradle and Tool groups are documented = false" {
        val undocumentedGroupPaths = listOf(listOf("Gradle"), listOf("Gradle", "GradleWrapper"), listOf("Tool"))
        val (undocumentedRoles, otherRoles) =
            projectArchitecture.allRoles.partition { it.groupPath in undocumentedGroupPaths }
        undocumentedRoles.map { it[Documented] ?: true }.toSet() shouldBe setOf(false)
        otherRoles.map { it[Documented] ?: true }.toSet() shouldBe setOf(true)
    }

    "a role with a title uses it as its display name" {
        val screen = projectArchitecture.allRoles.single { it.qualifiedName == "Feature.Screen" }
        screen[Title] shouldBe "Screen"
    }

    "every role declares one place, so a role holds one kind of file" {
        projectArchitecture.allRoles.filterNot { it.qualifiedName.isGradleGroupSubtree() }.forEach { role ->
            role.layouts.size shouldBe 1
        }
    }

    "examples are kept in the order they were called" {
        val screen = projectArchitecture.allRoles.single { it.qualifiedName == "Feature.Screen" }
        screen[Examples].orEmpty().map { it.name } shouldContainExactly listOf("HomeScreen", "SettingsScreen")
    }

    "a definition missing one group's roles flags only the files that group covered" {
        // The counterpart of ProjectArchitectureTest: that one proves the definition
        // accepts the repository, this one proves the traversal actually reached it. An
        // empty result here would mean the check walked nothing and passed for free.
        //
        // `Tool` is the group to drop because it owns exactly two files, both at the root,
        // so the expectation can be written out in full rather than as a count.
        // `FileConstraintCheck()` is what `ProjectArchitectureTest` passes too: without it, every
        // `ktFileContent { }` of the roles would come back as `[UncheckedFileConstraint]`.
        val violations = architectureWithoutToolRoles.validate(FileConstraintCheck())

        // `validate()` does not read the baseline, so the violations it holds back are here too.
        violations.map { "[${it.label}] ${it.path}" } shouldContainExactlyInAnyOrder listOf(
            "[UnexpectedFile] .gitignore",
            "[UnexpectedFile] README.md",
        ) + violationsHeldBackByBaseline
    }

    "the nearby locations of a file that lost its role are the roles of its own directory, never Gradle.BuildScript" {
        // The feedback this pins: with every feature role written as `"feature" / "*"`, the
        // places offered used to be only the `build.gradle.kts` of each module, because a
        // place holding a wildcard was never a candidate. Now the wildcards are filled in
        // from the file's own path, so `HomeScreen.kt` is offered the roles declared in the
        // very directory it sits in, in declaration order, then the one a level below.
        val unexpected = architectureWithoutScreenRole.validate(FileConstraintCheck())
            .filterIsInstance<UnexpectedFile>()
            .single { it.path == "$HOME_SOURCES/HomeScreen.kt" }

        unexpected.nearby.map { Triple(it.role.qualifiedName, it.directory, it.filePattern) } shouldBe listOf(
            Triple("Feature.ViewModel", HOME_SOURCES, "*ViewModel.kt"),
            Triple("Feature.Route", HOME_SOURCES, "*Route.kt"),
            Triple("Feature.FeatureComponent", "$HOME_SOURCES/component", "*.kt"),
        )
    }
})

private const val HOME_SOURCES = "feature/home/src/main/kotlin/com/example/sample/feature/home"

private val architectureWithoutScreenRole: Architecture = architecture {
    sameKatachiDefinitionAsProject()
    "Feature".group {
        // screen() — omitted on purpose. `HomeScreen.kt` and `SettingsScreen.kt` lose their role.
        viewModel()
        route()
        featureComponent()
        featureTest()
    }
    uiGroup()
    dataGroup()
    appGroup()
    testingGroup()
    gradleGroup()
    toolGroup()
}

private val architectureWithoutToolRoles: Architecture = architecture {
    sameKatachiDefinitionAsProject()
    featureGroup()
    uiGroup()
    dataGroup()
    appGroup()
    testingGroup()
    gradleGroup()
    // toolGroup() — omitted on purpose. `.gitignore` and `README.md` lose their role.
}

// The same call as in `ProjectArchitecture.kt`: the entry file holds only `projectArchitecture`, so it cannot be shared from there.
@OptIn(ExperimentalKatachiApi::class)
private fun DeclarationContainerScope.sameKatachiDefinitionAsProject() = katachiDefinition(
    rootPackage = "com.example.sample",
    architectureTest = { name = "ProjectArchitectureTest" },
    group = {
        content {
            allow(internal, `fun`, "*")
            allow(enum, `class`, "*") {
                allow(entry, "*")
                allow(`val`, "*")
            }
        }
    },
)

private val violationsHeldBackByBaseline: List<String> = listOf(
    "[UnexpectedDirectory] data/src/main/kotlin/com/example/sample/data/legacy",
    "[UnexpectedFile] feature/home/src/main/kotlin/com/example/sample/feature/home/HomeFormatter.kt",
)

private fun String.isGradleGroupSubtree(): Boolean = this == "Gradle" || startsWith("Gradle.")

private fun String.isKatachiDefinitionSubtree(): Boolean = this == "KatachiDefinition" || startsWith("KatachiDefinition.")

// What `gradle()` and `katachiDefinition()` declare is declared at the one line that calls them, not in a file named after each declaration.
private fun String.isDeclaredByLibraryCall(): Boolean = isGradleGroupSubtree() || isKatachiDefinitionSubtree()

private fun declarationSourceLines(): Map<String, List<String>> {
    val relativePath = "src/test/kotlin/com/example/sample"
    // `getProperty` is a platform type; the JVM always defines `user.dir`.
    val workingDir = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
    val sourceRoot = generateSequence(workingDir) { it.parentFile }
        .map { File(it, relativePath) }
        .firstOrNull { it.isDirectory }
    requireNotNull(sourceRoot) { "$relativePath was not found in $workingDir or its parents" }

    return sourceRoot.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .associate { it.name to it.readLines() }
}
