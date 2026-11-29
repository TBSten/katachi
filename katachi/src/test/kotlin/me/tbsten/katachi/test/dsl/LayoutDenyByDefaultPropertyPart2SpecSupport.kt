package me.tbsten.katachi.test.dsl

import kotlin.random.Random
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.UnexpectedDirectory
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.test.check.layoutArchitecture
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.pbt.pick

/** Directory names a random tree draws from besides the concretized ones, to miss on purpose. */
private val OTHER_DIRECTORIES: List<String> = LITERAL_DIRECTORIES + LAYOUT_DENY_BY_DEFAULT_PROPERTY_DIRECTORY_VALUES + listOf("feat", "featx", "a-impl", "-impl", "other")

/** File names a random tree draws from besides the concretized ones. Every one holds a `.`, so no file is ever a directory's name. */
private val OTHER_FILES: List<String> = listOf("Stray.txt", "Home.kt", "HomeViewModel.kt", "a.kt", "README.md", "Foo.kts", "Home.kts")

private fun linesOf(nodes: List<RNode>, prefix: List<RSeg> = emptyList()): List<LayoutLine> = nodes.flatMap { node ->
    when (node) {
        is RNode.Dir -> listOf(LayoutLine(prefix + node.segs, LineKind.Directory)) + linesOf(node.children, prefix + node.segs)
        is RNode.File -> listOf(LayoutLine(prefix + node.dirs, LineKind.File, node.name))
        RNode.AnyFile -> listOf(LayoutLine(prefix, LineKind.AnyFile))
        RNode.Ignore -> listOf(LayoutLine(prefix, LineKind.Ignore))
    }
}

/** Whether [line]'s directory levels spell exactly [directory]. */
private fun spells(line: LayoutLine, directory: List<String>): Boolean = line.dirs.size in consumed(line.dirs, directory)

/** Whether a line of the model can pass through the directory at [directory] (its levels). */
private fun known(lines: List<LayoutLine>, directory: List<String>): Boolean = lines.any { line ->
    consumed(line.dirs, directory).isNotEmpty()
}

private fun List<Violation>.unexpected(): Set<String> =
    filter { it.severity == Severity.Error && (it is UnexpectedFile || it is UnexpectedDirectory) }
        .mapTo(sortedSetOf()) { "[${it.label}] ${it.path}" }

internal fun Random.trial(): DenyTrial {
    val layout = randomLayout(openAndIgnored = true)
    val declared = concreteFiles(linesOf(layout))
    val files = linkedSetOf<String>()
    files += declared
    declared.forEach { if (nextInt(3) == 0) files += nearMiss(it) }
    repeat(nextInt(0, 4)) {
        files += (List(nextInt(0, 4)) { pick(OTHER_DIRECTORIES) } + pick(OTHER_FILES)).joinToString("/")
    }
    return DenyTrial(layout, files)
}

// endregion

/**
 * Whether the trial says something: the DSL accepts [layout] (some random layouts are refused, as a user's
 * would be), and no line spells two `**` in a row. `a` / `**` / `**` does not match `a` although `a` / `**` does, a
 * known TODO that GlobConformanceFixtureSpec pins and this model does not follow.
 */
internal fun accepted(layout: List<RNode>): Boolean =
    linesOf(layout).none { line -> line.dirs.zipWithNext().any { (a, b) -> a == RSeg.DoubleStar && b == RSeg.DoubleStar } } &&
        runCatching { layoutOf { declare(layout, named = false) } }.isSuccess

internal fun DenyTrial.check() {
    if (!accepted(layout)) return
    val tree = repositoryOf { files.forEach { it() } }
    val actual = layoutArchitecture { declare(layout, named = false) }.validate(tree).unexpected()
    val expected = expectedUnexpected(linesOf(layout), files)
    if (actual != expected) {
        throw AssertionError(
            "the check and the model disagree\n" +
                "  only the check: ${actual - expected}\n" +
                "  only the model: ${expected - actual}",
        )
    }
}
