package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

// ---------------------------------------------------------------- editing settings

/**
 * Adds the include of [gradlePath] after the last top-level include statement (at the end when there
 * is none). Returns the line to add by hand when the end of that statement cannot be told. The kit's
 * `add_settings_include`.
 */
internal fun addSettingsInclude(root: Path, settings: GradleFile, gradlePath: String): String? {
    val line = if (settings.dsl == Dsl.GROOVY) "include '$gradlePath'" else "include(\"$gradlePath\")"
    val file = root.resolve(settings.name)
    val lines = file.editLines()
    val at = settingsIncludeEnd(lines) ?: return line
    if (at == 0) {
        val text = file.readText()
        file.writeText(text + "\n" + line + "\n")
    } else {
        file.writeEditLines(lines.take(at) + line + lines.drop(at))
    }
    return null
}

/**
 * The line (1-based) where the last top-level include statement ends; 0 when there is none, null
 * when it cannot be told. The kit's `settings_include_end`.
 */
internal fun settingsIncludeEnd(lines: List<String>): Int? {
    var paren = 0
    var brace = 0
    var open = false
    var last = 0
    for ((index, raw) in lines.naiveStripped().withIndex()) {
        val line = raw.trimEnd()
        if (!open && brace == 0 && Regex("^\\s*include[^A-Za-z0-9_]").containsMatchIn(line)) {
            open = true
            paren = 0
        }
        var quote: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (quote != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == quote) quote = null
            } else {
                when (c) {
                    '"', '\'' -> quote = c
                    '(' -> paren++
                    ')' -> paren--
                    '{' -> brace++
                    '}' -> brace--
                }
            }
            i++
        }
        if (open && paren <= 0 && !line.endsWith(",")) {
            open = false
            last = index + 1
        }
    }
    return if (open) null else last
}

/** Where a top-level settings block and its repositories { } are (1-based lines, 0 when absent). The kit's `settings_block_info`. */
internal class SettingsBlock(val start: Int, val end: Int, val repo: Int, val repoEnd: Int, val oneLine: Boolean)

internal fun settingsBlockInfo(lines: List<String>, outer: String): SettingsBlock {
    var start = 0
    var end = 0
    var repo = 0
    var repoEnd = 0
    var oneLine = false
    var depth = 0
    val outerStart = Regex("^\\s*$outer\\s*[{]")
    val repoStart = Regex("^\\s*repositories\\s*[{]")
    for ((index, line) in lines.naiveStripped().withIndex()) {
        val nr = index + 1
        val opened = line.count { it == '{' }
        val closed = line.count { it == '}' }
        if (start == 0 && depth == 0 && outerStart.containsMatchIn(line)) {
            start = nr
            if (opened > 0 && opened == closed) {
                oneLine = true
                if (Regex("[{]\\s*repositories\\s*[{]").containsMatchIn(line)) {
                    repo = nr
                    repoEnd = nr
                }
            }
        }
        if (start != 0 && end == 0 && repo == 0 && depth == 1 && repoStart.containsMatchIn(line)) {
            repo = nr
            if (opened > 0 && opened == closed) {
                oneLine = true
                repoEnd = nr
            }
        }
        depth += opened - closed
        if (repo != 0 && repoEnd == 0 && nr > repo && depth == 1) repoEnd = nr
        if (start != 0 && end == 0 && depth == 0) end = nr
    }
    return SettingsBlock(start, end, repo, repoEnd, oneLine)
}

/** What pluginManagement { repositories { } } lacks (mavenLocal() only when [mavenLocal]). The kit's `plugin_repositories_missing`. */
internal fun pluginRepositoriesMissing(root: Path, settings: GradleFile, mavenLocal: Boolean): List<String> {
    val lines = root.resolve(settings.name).editLines()
    val info = settingsBlockInfo(lines, "pluginManagement")
    return listOfNotNull("mavenLocal".takeIf { mavenLocal }, "mavenCentral")
        .filter { info.repo == 0 || !rangeHas(lines, info.repo, info.repoEnd, "$it()") }
        .map { "$it()" }
}

private fun rangeHas(lines: List<String>, from: Int, to: Int, text: String): Boolean =
    lines.subList((from - 1).coerceAtLeast(0), to.coerceAtMost(lines.size)).naiveStripped().any { it.contains(text) }
