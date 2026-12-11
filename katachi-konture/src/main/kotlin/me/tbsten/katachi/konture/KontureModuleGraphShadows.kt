package me.tbsten.katachi.konture

import io.github.baole.konture.Konture
import io.github.baole.konture.LayeredArchitectureDsl
import io.github.baole.konture.ModulesRuleBuilder
import io.github.baole.konture.SlicesRuleBuilder
import io.github.baole.konture.SourceSetSelector
import me.tbsten.katachi.konture.internal.MODULE_GRAPH_MESSAGE
import me.tbsten.katachi.konture.internal.refuse

/**
 * Konture's module graph rules (`modules`, `slices`, `layeredArchitecture`, `layered`, `assertNoCycles`), declared as
 * compile errors inside a `konture { }` block: they need Konture's Gradle plugin and build graph, which katachi does
 * not provide. The other entry points to Konture's default graph are in [KontureDefaultGraphShadows].
 *
 * ## Example 1: a module rule is a compile error
 * ```kt
 * konture {
 *     // Konture.modules { }  // compile error: use Konture with its Gradle plugin, in a test module of its own
 *     classes { should() notDependOnPackages "androidx.compose.." }
 * }
 * ```
 */
public interface KontureModuleGraphShadows {
    /**
     * Konture's `Konture.modules()`. Not usable here, and has no replacement: module rules need Gradle's
     * build graph, which katachi's layout does not describe. Use Konture itself, with its Gradle plugin, in a
     * test module of its own.
     */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.modules(): Nothing = refuse("Konture.modules()")

    /** Konture's `Konture.modules(sourceSets)`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.modules(sourceSets: SourceSetSelector): Nothing = refuse("Konture.modules(sourceSets)")

    /** Konture's `Konture.modules { }`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.modules(block: ModulesRuleBuilder.() -> Unit): Nothing = refuse("Konture.modules { }")

    /** Konture's `Konture.modules(sourceSets) { }`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.modules(sourceSets: SourceSetSelector, block: ModulesRuleBuilder.() -> Unit): Nothing =
        refuse("Konture.modules(sourceSets) { }")

    /** Konture's `Konture.slices()`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.slices(): Nothing = refuse("Konture.slices()")

    /** Konture's `Konture.slices(sourceSets)`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.slices(sourceSets: SourceSetSelector): Nothing = refuse("Konture.slices(sourceSets)")

    /** Konture's `Konture.slices { }`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.slices(block: SlicesRuleBuilder.() -> Unit): Nothing = refuse("Konture.slices { }")

    /** Konture's `Konture.slices(sourceSets) { }`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.slices(sourceSets: SourceSetSelector, block: SlicesRuleBuilder.() -> Unit): Nothing =
        refuse("Konture.slices(sourceSets) { }")

    /** Konture's `Konture.layeredArchitecture()`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.layeredArchitecture(): Nothing = refuse("Konture.layeredArchitecture()")

    /** Konture's `Konture.layered { }`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.layered(block: LayeredArchitectureDsl.() -> Unit): Nothing = refuse("Konture.layered { }")

    /** Konture's `Konture.assertNoCycles()`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.assertNoCycles(): Nothing = refuse("Konture.assertNoCycles()")

    /** Konture's `Konture.assertNoCycles(includeTestConfigurations)`. Not usable here — see [modules]. */
    @Deprecated(MODULE_GRAPH_MESSAGE, level = DeprecationLevel.ERROR)
    public fun Konture.assertNoCycles(includeTestConfigurations: Boolean): Nothing =
        refuse("Konture.assertNoCycles(includeTestConfigurations)")
}
