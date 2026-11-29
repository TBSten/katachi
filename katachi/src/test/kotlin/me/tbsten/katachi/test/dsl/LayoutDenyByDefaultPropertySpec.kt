package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import kotlin.random.Random
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.UnexpectedDirectory
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.test.pbt.checkTrials
import me.tbsten.katachi.test.pbt.pbtSeed
import me.tbsten.katachi.test.pbt.pbtTrials
import me.tbsten.katachi.test.pbt.without

private fun linesOf(nodes: List<RNode>, prefix: List<RSeg> = emptyList()): List<LayoutLine> = nodes.flatMap { node ->
    when (node) {
        is RNode.Dir -> listOf(LayoutLine(prefix + node.segs, LineKind.Directory)) + linesOf(node.children, prefix + node.segs)
        is RNode.File -> listOf(LayoutLine(prefix + node.dirs, LineKind.File, node.name))
        RNode.AnyFile -> listOf(LayoutLine(prefix, LineKind.AnyFile))
        RNode.Ignore -> listOf(LayoutLine(prefix, LineKind.Ignore))
    }
}

private fun List<Violation>.unexpected(): Set<String> =
    filter { it.severity == Severity.Error && (it is UnexpectedFile || it is UnexpectedDirectory) }
        .mapTo(sortedSetOf()) { "[${it.label}] ${it.path}" }

/** Every trial one step smaller: a declaration, a child, a level or a file fewer. */
private fun DenyTrial.smaller(): List<DenyTrial> =
    smallerLayouts(layout).map { copy(layout = it) }.toList() +
        files.toList().indices.map { copy(files = files.toList().without(it).toSet()) }

private fun DenyTrial.describe(): String = buildString {
    append("layout:\n").append(renderDsl(layout, named = false))
    append("files:\n").append(files.sorted().joinToString("\n") { "  $it" })
}

/**
 * Every file a layout spells out is allowed, and everything else is reported once -- as the file,
 * or as the first directory on its way that no declaration passes through -- unless a directory on
 * its way is ignored. Random layouts (nested blocks, `/` chains, `*`, `**`, partial wildcards, file
 * globs, `anyFile()` and `ignore()`) over random trees that hold concretized copies of the
 * declarations, near misses of them and files nothing declares.
 */
class LayoutDenyByDefaultPropertySpec : FreeSpec({
    "宣言したファイルは通り、それ以外はファイルか最初の未知のディレクトリとしてちょうど 1 回報告される" {
        var accepted = 0
        var withUnexpected = 0
        var withAllowed = 0
        checkTrials(
            "deny by default",
            trials = pbtTrials(300),
            seed = pbtSeed(20261121L),
            generate = { random ->
                random.trial().also { trial ->
                    if (accepted(trial.layout)) {
                        accepted++
                        val expected = expectedUnexpected(linesOf(trial.layout), trial.files)
                        if (expected.isNotEmpty()) withUnexpected++
                        if (trial.files.any { allowed(linesOf(trial.layout), it) }) withAllowed++
                    }
                }
            },
            shrinks = { it.smaller() },
            describe = { it.describe() },
        ) { it.check() }
        println("LayoutDenyByDefaultPropertySpec: $accepted layouts accepted, $withUnexpected with something unexpected, $withAllowed with an allowed file")
        // A property over trees where nothing is ever allowed, or nothing ever reported, would say little.
        accepted shouldBeGreaterThan pbtTrials(300) / 2
        withUnexpected shouldBeGreaterThan accepted / 4
        withAllowed shouldBeGreaterThan accepted / 4
    }
})
