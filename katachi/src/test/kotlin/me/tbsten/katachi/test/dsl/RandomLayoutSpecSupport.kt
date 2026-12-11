package me.tbsten.katachi.test.dsl

import kotlin.random.Random
import me.tbsten.katachi.dsl.LayoutDirectory
import me.tbsten.katachi.dsl.LayoutDirectoryScope
import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope

/*
 * Random `layout { }` blocks for the property specs of capture().
 *
 * These specs draw from a seeded [Random] of their own and shrink a counterexample greedily
 * ([shrink]), as every property of katachi does (`me.tbsten.katachi.test.pbt.PropertyTrials`). Every
 * trial is reproducible from its seed, which a failure prints together with the shrunk layout.
 */

/** One level of a path in a random layout. */
internal sealed interface RSeg {
    /** A literal directory name. */
    data class Lit(val name: String) : RSeg

    /**
     * A whole-level `*`. [chosen] marks the one `*` a spec renders as `capture(...)` in the named
     * spelling; the plain spelling ignores it.
     */
    data class Star(val chosen: Boolean = false) : RSeg

    /** `**`, which cannot be named. */
    data object DoubleStar : RSeg

    /** A partial wildcard such as `feat*`, which cannot be named either. */
    data class Partial(val glob: String) : RSeg

    /** `capture(name)`, written as such in both spellings. */
    data class Capture(val name: String) : RSeg
}

/** One declaration of a random layout. */
internal sealed interface RNode {
    /** `a / b / c { children }`. [segs] is never empty. */
    data class Dir(val segs: List<RSeg>, val children: List<RNode>) : RNode

    /** `a / b / "name".file()`. */
    data class File(val dirs: List<RSeg>, val name: String) : RNode

    /** `anyFile()`, only ever a child of a [Dir]. */
    data object AnyFile : RNode

    /** `ignore()`, only ever a child of a [Dir]. */
    data object Ignore : RNode
}

/** The name the one `*` a property spec replaces is given. */
internal const val NAMED_CAPTURE: String = "picked"

/** Directory names the generators draw from, overlapping the fake trees on purpose. */
internal val LITERAL_DIRECTORIES: List<String> = listOf("feature", "src", "main", "kotlin", "home", "docs", "ui")

/** File name patterns the generators draw from. */
internal val FILE_PATTERNS: List<String> = listOf("*.kt", "*ViewModel.kt", "README.md", "a.kt", "Home*.kt", "*")

/** Partial wildcards the generators draw from. */
internal val PARTIAL_DIRECTORIES: List<String> = listOf("feat*", "*-impl")

// region rendering

/** Declares [nodes] in this scope. [named] renders the chosen `*` as `capture(NAMED_CAPTURE)`. */
internal fun LayoutScope.declare(nodes: List<RNode>, named: Boolean) {
    nodes.forEach { declare(it, named) }
}

private fun LayoutScope.declare(node: RNode, named: Boolean) {
    when (node) {
        is RNode.Dir -> open(chain(node.segs, named)) {
            node.children.forEach { declare(it, named) }
        }

        is RNode.File -> {
            val file = node.name.file()
            if (node.dirs.isNotEmpty()) attach(chain(node.dirs, named), file)
        }

        RNode.AnyFile -> (this as LayoutDirectoryScope).anyFile()
        RNode.Ignore -> (this as LayoutDirectoryScope).ignore()
    }
}

/** A `String` or a [LayoutDirectory], whichever the DSL answers for [segs] chained with `/`. */
private fun LayoutScope.chain(segs: List<RSeg>, named: Boolean): Any =
    segs.drop(1).fold(level(segs.first(), named)) { acc, seg -> div(acc, level(seg, named)) }

private fun LayoutScope.level(seg: RSeg, named: Boolean): Any = when (seg) {
    is RSeg.Lit -> seg.name
    is RSeg.Star -> if (named && seg.chosen) capture(NAMED_CAPTURE) else "*"
    RSeg.DoubleStar -> "**"
    is RSeg.Partial -> seg.glob
    is RSeg.Capture -> capture(seg.name)
}

private fun LayoutScope.div(parent: Any, child: Any): Any = when {
    parent is String && child is String -> parent / child
    parent is String && child is LayoutDirectory -> parent / child
    parent is LayoutDirectory && child is String -> parent / child
    parent is LayoutDirectory && child is LayoutDirectory -> parent / child
    else -> error("unexpected $parent / $child")
}

private fun LayoutScope.open(directory: Any, block: LayoutDirectoryScope.() -> Unit) {
    when (directory) {
        is String -> directory(block)
        is LayoutDirectory -> directory(block)
        else -> error("unexpected $directory")
    }
}

private fun LayoutScope.attach(directory: Any, file: LayoutFile) {
    when (directory) {
        is String -> directory / file
        is LayoutDirectory -> directory / file
        else -> error("unexpected $directory")
    }
}

/** [nodes] as the Kotlin a user would write, for a failure message. */
internal fun renderDsl(nodes: List<RNode>, named: Boolean): String = buildString {
    fun seg(s: RSeg): String = when (s) {
        is RSeg.Lit -> "\"${s.name}\""
        is RSeg.Star -> if (named && s.chosen) "capture(\"$NAMED_CAPTURE\")" else "\"*\""
        RSeg.DoubleStar -> "\"**\""
        is RSeg.Partial -> "\"${s.glob}\""
        is RSeg.Capture -> "capture(\"${s.name}\")"
    }

    fun line(indent: Int, text: String) = append("  ".repeat(indent)).append(text).append('\n')
    fun node(n: RNode, indent: Int) {
        when (n) {
            is RNode.Dir -> {
                line(indent, n.segs.joinToString(" / ", transform = ::seg) + " {")
                n.children.forEach { node(it, indent + 1) }
                line(indent, "}")
            }

            is RNode.File -> {
                val file = "\"${n.name}\".file()"
                line(indent, (n.dirs.map(::seg) + file).joinToString(" / "))
            }

            RNode.AnyFile -> line(indent, "anyFile()")
            RNode.Ignore -> line(indent, "ignore()")
        }
    }
    nodes.forEach { node(it, 0) }
}

// endregion

// region generation

/**
 * A random layout whose `*`s carry no mark; see [markOneStar]. [openAndIgnored] also puts `anyFile()`
 * and `ignore()` in some directory blocks.
 */
internal fun Random.randomLayout(openAndIgnored: Boolean = false): List<RNode> = List(nextInt(1, 4)) { node(depth = 0, openAndIgnored) }

private fun Random.node(depth: Int, openAndIgnored: Boolean): RNode =
    if (depth >= 2 || nextInt(2) == 0) {
        RNode.File(List(nextInt(0, 3)) { seg() }, FILE_PATTERNS.random(this))
    } else {
        // Levels first, then children: the order the default generator has always drawn in, so its seeds keep their layouts.
        val segs = List(nextInt(1, 3)) { seg() }
        val children = List(nextInt(0, 3)) { node(depth + 1, openAndIgnored) }
        val extra = if (openAndIgnored) {
            when (nextInt(6)) {
                0 -> listOf(RNode.AnyFile)
                1 -> listOf(RNode.Ignore)
                else -> emptyList()
            }
        } else {
            emptyList()
        }
        RNode.Dir(segs, children + extra)
    }

private fun Random.seg(): RSeg = when (nextInt(10)) {
    in 0..4 -> RSeg.Lit(LITERAL_DIRECTORIES.random(this))
    in 5..7 -> RSeg.Star()
    8 -> RSeg.DoubleStar
    else -> RSeg.Partial(PARTIAL_DIRECTORIES.random(this))
}

// endregion
