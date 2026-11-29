package me.tbsten.katachi.intellij.data.definition

import me.tbsten.katachi.intellij.model.LayoutEntryKind
import me.tbsten.katachi.intellij.testing.constraintModel
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleModel

abstract class DefinitionMatcherTestBase {
    internal val dir = LayoutEntryKind.Directory

    internal val any = LayoutEntryKind.AnyFile

    internal val ignore = LayoutEntryKind.Ignore

    internal val useCase = roleModel(
        "domain.UseCase",
        layoutEntry("core/domain", dir),
        layoutEntry("core/domain/useCase/*UseCase.kt"),
        layoutEntry("core/domain/useCase/*.kt"),
        constraints = listOf(constraintModel("invoke", files = listOf("core/domain/useCase/*UseCase.kt"))),
    )

    internal val screen = roleModel(
        "ui.Screen",
        layoutEntry("feature", dir),
        layoutEntry("feature/*", dir),
        layoutEntry("feature/*/ui", any),
        constraints = listOf(constraintModel("direct", anyFileDirectories = listOf("feature/*/ui"))),
    )

    internal val docs = roleModel("ui.Docs", layoutEntry("feature/*/ui/README.md"))

    internal val root = roleModel(
        "gradle.Root",
        layoutEntry("build.gradle.kts", required = true),
        layoutEntry("build", ignore),
        layoutEntry("feature/*/build", ignore),
        layoutEntry("gradle", dir),
        layoutEntry("gradle/libs.versions.toml"),
    )

    internal val matcher = DefinitionMatcher(definitionModel(useCase, screen, docs, root))

    internal fun DefinitionMatcher.roles(path: String) = matchFile(path).matches.map { it.role.qualifiedName to it.entry.index }
}
