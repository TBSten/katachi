package me.tbsten.katachi.test.architecture

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.ide.internal.DescribeDefinition
import me.tbsten.katachi.processor.internal.KatachiEntryPoint
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevelJudge

/**
 * What the Gradle plugin would generate from a `katachi { }` block, written by hand: this module
 * cannot apply the plugin of the build it belongs to, and `katachiDiff` in build.gradle.kts
 * and `katachiInternalDefinitionJson` in build.gradle.kts load this object by name, as the plugin's tasks load the generated one.
 */
@OptIn(InternalKatachiApi::class)
object ProjectArchitectureEntryPoint : KatachiEntryPoint {
    override val architecture: Architecture = projectArchitecture

    override val processors: Map<String, Class<*>> = mapOf(
        "diff" to DiffReport::class.java,
        "internalDefinitionJson" to DescribeDefinition::class.java,
        "reviewLevel" to ReviewLevelJudge::class.java,
    )
}
