package me.tbsten.katachi.intellij.uitest.pbt

import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.module

/*
 * Definitions built from structure rather than taken from a sample: nested groups (0-3 levels),
 * roles at the root, every parameter type with and without a default, parameters inside `if`,
 * several files, a target that is not decided, same-named parameters of the same and of different
 * types, previews that failed, parameter kinds the plugin does not know, captures of a path and of
 * a module (named apart from the parameters, as katachi requires) shared between templates, and
 * several modules.
 * The specs stay small so that a shrunk counterexample reads as a sentence.
 */

internal enum class ParamType { Str, Bool, Int, Enum, Unknown }

internal data class ParamSpec(val name: String, val type: ParamType, val hasDefault: Boolean) {
    override fun toString(): String = "$name:$type${if (hasDefault) "=" else ""}"
}

/** What an `if` in the template does to its parameters and files. */
internal enum class BranchKind { None, BoolRemoves, BoolAdds, EnumAdds }

internal enum class TitleKind { None, Short, Long }

/** A `capture("name")` level of the file's directory, or with [module] the `*` of `:feature:*`. */
internal data class CaptureSpec(val name: String, val module: Boolean) {
    override fun toString(): String = if (module) ":$name" else "/$name"
}

internal data class TemplateSpec(
    val group: String,
    val params: List<ParamSpec>,
    val branch: BranchKind,
    val files: Int,
    val unresolved: Boolean,
    val previewFailed: Boolean,
    val title: TitleKind,
    val captures: List<CaptureSpec> = emptyList(),
) {
    override fun toString(): String = buildString {
        append("T(${group.ifEmpty { "<root>" }} $params")
        if (captures.isNotEmpty()) append(" captures=$captures")
        if (branch != BranchKind.None) append(" if=$branch")
        append(" files=$files")
        if (unresolved) append(" wildcard")
        if (previewFailed) append(" previewFailed")
        if (title != TitleKind.None) append(" title=$title")
        append(")")
    }
}

/**
 * One definition module and its templates, in the order the JSON lists them: built from [specs],
 * or a JSON katachi itself wrote ([fixture], one of `contract/json/`).
 */
internal data class ModuleDef(
    val module: KatachiModule,
    val specs: List<TemplateSpec>,
    val fixture: String? = null,
    /** The template sets, whose rows the parser puts after the templates. */
    val sets: List<SetSpec> = emptyList(),
) {
    val templates: List<TemplateModel> by lazy {
        specs.mapIndexed { index, spec -> templateOf(index, spec) } + sets.mapIndexed { index, spec -> setRowOf(index, spec) }
    }
    val json: String by lazy { fixture?.let(ContractFixtures::json) ?: contractJsonOf(templates) }

    override fun toString(): String = "${module.gradlePath}=${fixture ?: specs}${if (sets.isEmpty()) "" else " sets=$sets"}"
}

/**
 * The definitions katachi wrote from :katachi's synthetic architectures: the structure alone, then
 * a second module next to it, then three hundred templates in its place.
 */
internal val syntheticCatalog: Catalog = Catalog(
    listOf(
        World(listOf(ModuleDef(module(":m0"), emptyList(), "synthetic-structure"))),
        World(listOf(ModuleDef(module(":m0"), emptyList(), "synthetic-structure"), ModuleDef(module(":m1"), emptyList(), "synthetic-second"))),
        World(listOf(ModuleDef(module(":m0"), emptyList(), "synthetic-many"))),
    ),
)

/** What the synced data and every load say at one moment. */
internal data class World(val modules: List<ModuleDef>) {
    override fun toString(): String = modules.joinToString(" | ")
}

/** How a later definition differs from the first: what a reload or a sync brings. */
internal enum class Change { Same, DropTemplate, RetypeParameters, AddTemplate, BreakPreview, AddModule, RemoveModule, DropAll, DropSet, RetypeSets }

/** The first definition and the ones later operations can switch to. */
internal data class Catalog(val worlds: List<World>) {
    val initial: World get() = worlds.first()

    override fun toString(): String = worlds.joinToString(prefix = "Catalog(", postfix = ")", separator = " / ")
}

private val GROUPS = listOf("", "", "a", "a.b", "a.b.c", "data", "domain.model")
private val PARAM_NAMES = listOf("name", "item", "count", "kind", "flag", "label")
internal val MODULE_PATHS = listOf(":m0", ":m1", ":m2")

/** Never one of [PARAM_NAMES]: katachi refuses a capture named like a parameter. */
private val CAPTURE_NAMES = listOf("feature", "area")

internal val captureSpecArb: Arb<CaptureSpec> = arbitrary {
    CaptureSpec(name = Arb.element(CAPTURE_NAMES).bind(), module = Arb.int(0..3).bind() == 0)
}

internal val paramSpecArb: Arb<ParamSpec> = arbitrary {
    ParamSpec(
        name = Arb.element(PARAM_NAMES).bind(),
        type = Arb.element(ParamType.Str, ParamType.Str, ParamType.Bool, ParamType.Int, ParamType.Enum, ParamType.Str, ParamType.Unknown).bind(),
        hasDefault = Arb.boolean().bind(),
    )
}

internal val templateSpecArb: Arb<TemplateSpec> = arbitrary {
    TemplateSpec(
        group = Arb.element(GROUPS).bind(),
        params = Arb.list(paramSpecArb, 0..4).bind().distinctBy { it.name },
        branch = Arb.enum<BranchKind>().bind(),
        files = Arb.int(0..3).bind(),
        unresolved = Arb.int(0..9).bind() == 0,
        previewFailed = Arb.int(0..9).bind() == 0,
        title = Arb.enum<TitleKind>().bind(),
        // Most templates have none, as in a real definition.
        captures = if (Arb.int(0..2).bind() == 0) Arb.list(captureSpecArb, 1..2).bind().distinctBy { it.name } else emptyList(),
    )
}

internal fun moduleDefArb(index: Int, sizes: IntRange): Arb<ModuleDef> = arbitrary {
    // Half of the modules hold template sets next to their templates.
    val sets = if (Arb.int(0..1).bind() == 0) Arb.list(setSpecArb, 1..2).bind() else emptyList()
    ModuleDef(module(MODULE_PATHS[index]), Arb.list(templateSpecArb, sizes).bind(), sets = sets)
}
