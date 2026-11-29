package me.tbsten.katachi.intellij.data.placement

import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.presentation.entry.PlacementMatch
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.indexOf
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.patternTemplate
import me.tbsten.katachi.intellij.testing.resolveAll
import me.tbsten.katachi.intellij.testing.snapshotOf
import org.junit.Assert.assertEquals

abstract class PlacementIndexTableTestBase {
    /** What one template found: decided and undecided captures, the remaining path (directories only). */
    internal data class Hit(
        val template: String,
        val decided: Map<String, String> = emptyMap(),
        val undecided: List<String> = emptyList(),
        val remaining: String = "",
        val targetUndecided: Boolean = false,
    )

    internal fun hit(match: PlacementMatch) =
        Hit(match.template.template.template, match.decided, match.undecided, match.remainingPath, match.targetUndecided)

    internal fun indexOfFixture(name: String) = indexOf(snapshotOf(module(":arch"), ContractFixtures.templates(name)))

    internal fun dir(name: String, path: String, vararg expected: Hit) =
        assertEquals("$name dir '$path'", expected.toList(), indexOfFixture(name).matchesForDirectory(ROOT.resolveAll(path)).map(::hit))

    internal fun file(name: String, path: String, vararg expected: Hit) =
        assertEquals("$name file '$path'", expected.toList(), indexOfFixture(name).matchesForFile(ROOT.resolve(path)).map(::hit))

    internal val android = "sample-android-with-captures"

    internal val jvm = "sample-jvm-with-captures"

    internal val kmp = "sample-kmp-with-captures"

    internal val fixedFeatureTests = listOf("home", "settings")

    internal val userExample: List<TemplateModel> =
        listOf(patternTemplate("feature.Screen", "feature/src/main/com/example/feature/\${feature}/ui/\${screen}Screen.kt"))

    internal fun userExampleIndex() = indexOf(snapshotOf(module(":arch"), userExample))
}
