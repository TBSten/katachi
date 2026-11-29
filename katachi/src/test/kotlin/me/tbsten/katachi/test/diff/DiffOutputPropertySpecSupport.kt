package me.tbsten.katachi.test.diff

import kotlin.random.Random
import me.tbsten.katachi.diff.internal.ChangeStatus
import me.tbsten.katachi.diff.internal.DiffRange
import me.tbsten.katachi.diff.internal.FileChange
import me.tbsten.katachi.diff.internal.GitHubRepository
import me.tbsten.katachi.test.pbt.pick

/*
 * What the diff report writes about a change, for file names, commit subjects and authors the
 * change's author picked at random: the report quotes them and never lets them change its own
 * structure. A copied `git diff` command gets the file name back as one shell word, a Markdown row
 * keeps its three cells, and the HTML page keeps its own elements however the names try to close or
 * open one.
 */

internal val PIECES: List<String> = listOf(
    "a", "src", "Foo.kt", "日本", "😀", " ", "'", "\"", "`", "``", "\\", "|", "\\|", "$", "\$(id)", "!", "*", "?", "~", "#", ";", "&",
    "&amp;", "<", ">", "</script>", "<!--", "<x-pbt>", "{{DATA}}", "{{ROWS}}", "\n", "\r", "\t", "\u2028", "-", "--",
)

private fun Random.word(): String = List(nextInt(1, 5)) { pick(PIECES) }.joinToString("")

private fun Random.path(): String = List(nextInt(1, 4)) { word() }.joinToString("/")

internal fun Random.change(): FileChange {
    val status = pick(ChangeStatus.entries)
    return FileChange(
        path = path(),
        previousPath = if (status == ChangeStatus.Renamed) path() else null,
        added = nextInt(0, 50),
        deleted = nextInt(0, 50),
        binary = nextInt(5) == 0,
        status = status,
    )
}

internal fun range(github: GitHubRepository?): DiffRange = DiffRange(
    before = "main",
    after = "HEAD",
    separator = "..",
    beforeSha = "1".repeat(40),
    afterSha = "2".repeat(40),
    pullRequest = null,
    github = github,
    repositoryPrefix = "",
)

private fun String.quoted(): String = "\"" + replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""

// region readers

/** The words a POSIX shell splits [command] into, for the quoting `shellQuote` writes: bare words and '...'. */
internal fun shellWords(command: String): List<String> {
    val words = mutableListOf<String>()
    val current = StringBuilder()
    var inWord = false
    var index = 0
    while (index < command.length) {
        val char = command[index]
        when {
            char == '\'' -> {
                val close = command.indexOf('\'', index + 1)
                require(close >= 0) { "an unclosed quote in $command" }
                current.append(command, index + 1, close)
                inWord = true
                index = close + 1
            }

            char == '\\' -> {
                current.append(command[index + 1])
                inWord = true
                index += 2
            }

            char == ' ' -> {
                if (inWord) words += current.toString()
                current.clear()
                inWord = false
                index++
            }

            else -> {
                require(char !in "\"\$`!*?~#;&|<>()\n\t") { "a character the shell would read at ${command.quoted()}: $char" }
                current.append(char)
                inWord = true
                index++
            }
        }
    }
    if (inWord) words += current.toString()
    return words
}

/** The cells of a GitHub table row: split at every `|` not escaped with a `\`, the outer two dropped. */
internal fun tableCells(row: String): List<String> {
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var index = 0
    while (index < row.length) {
        val char = row[index]
        if (char == '\\' && index + 1 < row.length && row[index + 1] == '|') {
            current.append('|')
            index += 2
        } else if (char == '|') {
            cells += current.toString()
            current.clear()
            index++
        } else {
            current.append(char)
            index++
        }
    }
    cells += current.toString()
    return cells.drop(1).dropLast(1)
}

// endregion
