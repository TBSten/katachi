package me.tbsten.katachi.intellij.uitest.pbt

import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import me.tbsten.katachi.intellij.testing.module

// How a catalog of CatalogArbs.kt changes from one load to the next: a template dropped, added or retyped.

/** 1-2 modules at first, then up to 3 later definitions, each one [Change] away from the one before. */
internal fun catalogArb(sizes: IntRange = 1..8): Arb<Catalog> = arbitrary(CatalogShrinker) {
    val moduleCount = Arb.int(1..2).bind()
    val first = World((0 until moduleCount).map { moduleDefArb(it, sizes).bind() })
    val worlds = mutableListOf(first)
    repeat(Arb.int(0..3).bind()) {
        // Weighted towards changes that take something away from what may be checked.
        val change = Arb.element(
            Change.DropTemplate, Change.DropTemplate, Change.DropTemplate, Change.BreakPreview, Change.BreakPreview,
            Change.RetypeParameters, Change.RetypeParameters, Change.AddTemplate, Change.Same, Change.AddModule, Change.RemoveModule,
            // Every template gone at once: DropTemplate alone empties only a small first module.
            Change.DropAll, Change.DropAll,
            // A template set gone, or its parameters changed: the checks on its row must follow as a template's do.
            Change.DropSet, Change.DropSet, Change.RetypeSets,
        ).bind()
        val extra = Arb.list(templateSpecArb, 1..3).bind()
        worlds += changed(worlds.last(), change, extra)
    }
    Catalog(worlds)
}

private fun changed(world: World, change: Change, extra: List<TemplateSpec>): World {
    val first = world.modules.first()
    fun withFirst(specs: List<TemplateSpec>) = World(listOf(first.copy(specs = specs)) + world.modules.drop(1))
    return when (change) {
        Change.Same -> world
        Change.DropTemplate -> withFirst(first.specs.drop(1))
        Change.RetypeParameters -> withFirst(first.specs.map { spec -> spec.copy(params = spec.params.map { it.copy(type = retyped(it.type)) }) })
        Change.AddTemplate -> withFirst(first.specs + extra)
        Change.BreakPreview -> withFirst(first.specs.mapIndexed { index, spec -> if (index == 0) spec.copy(previewFailed = true) else spec })
        Change.AddModule -> if (world.modules.size >= MODULE_PATHS.size) {
            world
        } else {
            World(world.modules + ModuleDef(module(MODULE_PATHS[world.modules.size]), extra))
        }
        Change.RemoveModule -> if (world.modules.size <= 1) world else World(world.modules.dropLast(1))
        Change.DropAll -> World(world.modules.map { it.copy(specs = emptyList(), sets = emptyList()) })
        Change.DropSet -> World(world.modules.map { it.copy(sets = it.sets.drop(1)) })
        Change.RetypeSets -> World(world.modules.map { def -> def.copy(sets = def.sets.map { set -> set.copy(params = set.params.map { it.copy(type = retyped(it.type)) }) }) })
    }
}

private fun retyped(type: ParamType): ParamType = when (type) {
    ParamType.Str -> ParamType.Int
    ParamType.Int -> ParamType.Str
    ParamType.Bool -> ParamType.Enum
    ParamType.Enum -> ParamType.Bool
    ParamType.Unknown -> ParamType.Str
}
