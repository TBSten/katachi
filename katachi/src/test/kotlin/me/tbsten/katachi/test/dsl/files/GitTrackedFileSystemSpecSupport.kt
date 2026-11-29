package me.tbsten.katachi.test.dsl.files

import java.io.File
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.files.internal.GitTrackedFileSystem

/** A `git` in [directory] that prints [stderr] to standard error and exits with [exitCode], whatever it is asked. */
internal fun fakeGit(directory: File, exitCode: Int, stderr: List<String>): String {
    val script = File(directory, "bin/git")
    script.parentFile.mkdirs()
    script.writeText(
        buildString {
            appendLine("#!/bin/sh")
            appendLine("cat >&2 <<'EOF'")
            stderr.forEach { appendLine(it) }
            appendLine("EOF")
            appendLine("exit $exitCode")
        },
    )
    script.setExecutable(true)
    return script.path
}

/** A fresh directory outside any git repository, removed afterwards. */
/** The non-blank lines that the real `git <args>` writes to stderr when run in [directory]. */
internal fun gitStderr(directory: File, vararg args: String): List<String> {
    val process = ProcessBuilder(listOf("git", *args))
        .directory(directory)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .start()
    val stderr = process.errorStream.bufferedReader().readText()
    process.waitFor()
    return stderr.lines().filter { it.isNotBlank() }
}

/**
 * The paths git reported, counting how often the collection is read.
 *
 * [GitTrackedFileSystem] takes the set once, in its constructor, and answers every later
 * question from what it kept. A read per traversed file would be a `git` process per file.
 */
internal class CountingPaths(private val paths: List<String>) : Collection<String> by paths {
    var reads: Int = 0
        private set

    override fun iterator(): Iterator<String> {
        reads++
        return paths.iterator()
    }
}

/** A tree in which every path exists and is a directory, so only the filter decides. */
internal class EveryPathIsADirectory(override val workingDirectory: FsPath) : KatachiFileSystem {
    override fun exists(path: FsPath): Boolean = true

    override fun isDirectory(path: FsPath): Boolean = true

    override fun list(directory: FsPath): List<FsPath> = emptyList()
}

/** Every ordering of [items]; only meant for the handful of paths a spec lists by hand. */
internal fun <T> permutations(items: List<T>): List<List<T>> =
    if (items.size <= 1) {
        listOf(items)
    } else {
        items.indices.flatMap { index ->
            permutations(items.filterIndexed { other, _ -> other != index }).map { listOf(items[index]) + it }
        }
    }

/** The two Japanese names of the KATACHI-433 tree, both in one Unicode normalization form. */
internal class NameSpelling(val view: String, val trash: String)
