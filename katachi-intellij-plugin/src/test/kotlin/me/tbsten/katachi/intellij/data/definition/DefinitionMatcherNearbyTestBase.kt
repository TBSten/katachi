package me.tbsten.katachi.intellij.data.definition

import me.tbsten.katachi.intellij.model.LayoutEntryKind
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleModel
import org.junit.Test

abstract class DefinitionMatcherNearbyTestBase {
    internal val dir = LayoutEntryKind.Directory

    internal val any = LayoutEntryKind.AnyFile

    internal val ignore = LayoutEntryKind.Ignore

    internal fun nearby(vararg roles: me.tbsten.katachi.intellij.model.RoleModel, file: String) =
        DefinitionMatcher(definitionModel(*roles)).nearbyOf(file).map { it.role.qualifiedName to it.directory }

    internal fun nearbyWithPattern(vararg roles: me.tbsten.katachi.intellij.model.RoleModel, file: String) =
        DefinitionMatcher(definitionModel(*roles)).nearbyOf(file).map { Triple(it.role.qualifiedName, it.directory, it.filePattern) }

    internal val featureSources = "feature/*/src/main/kotlin/com/example/sample/feature/*"

    internal val featureScreen = roleModel("feature.Screen", layoutEntry("$featureSources/*Screen.kt"))

    internal val featureViewModel = roleModel("feature.ViewModel", layoutEntry("$featureSources/*ViewModel.kt"))

    internal val featureComponent = roleModel("feature.FeatureComponent", layoutEntry("$featureSources/component/*.kt"))

    internal val featureTest = roleModel(
        "feature.FeatureTest",
        layoutEntry("feature/home/src/test/kotlin/com/example/sample/feature/home/*Test.kt"),
        layoutEntry("feature/settings/src/test/kotlin/com/example/sample/feature/settings/*Test.kt"),
    )

    internal val diModule = roleModel("app.DiModule", layoutEntry("app/src/main/kotlin/com/example/sample/di/module/*Module.kt"))

    internal val activityEntrypoint = roleModel("app.ActivityEntrypoint", layoutEntry("app/src/main/kotlin/com/example/sample/MainActivity.kt"))

    internal val domainUseCase = roleModel("domain.UseCase", layoutEntry("core/domain/src/main/kotlin/com/example/sample/useCase/*UseCase.kt"))

    internal val domainRepository = roleModel("domain.Repository", layoutEntry("core/domain/src/main/kotlin/com/example/sample/repository/*Repository.kt"))

    internal val buildScript = roleModel(
        "Gradle.BuildScript",
        layoutEntry("feature/home/build.gradle.kts", synthetic = true),
        layoutEntry("feature/settings/build.gradle.kts", synthetic = true),
        layoutEntry("app/build.gradle.kts", synthetic = true),
        layoutEntry("core/domain/build.gradle.kts", synthetic = true),
    )

    internal val androidLike = arrayOf(featureScreen, featureViewModel, featureComponent, featureTest, diModule, activityEntrypoint, domainUseCase, domainRepository, buildScript)
}
