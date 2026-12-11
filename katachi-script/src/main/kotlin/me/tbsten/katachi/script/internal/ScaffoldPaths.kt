package me.tbsten.katachi.script.internal

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.readLines
import kotlin.io.path.writeText

/** The first existing path on the way down to [relative] that is not a directory: creating [relative] fails under it, with or without `--force`. */
internal fun firstNonDirectory(root: Path, relative: String): String? {
    var current = root
    var walked = ""
    for (segment in relative.split('/')) {
        current = current.resolve(segment)
        walked = if (walked.isEmpty()) segment else "$walked/$segment"
        if (!current.exists()) return null
        if (!current.isDirectory()) return walked
    }
    return null
}

/** The `ProjectArchitectureTest.kt` files of the module that are not the one for [srcDir]: what an earlier `--package` left. */
internal fun otherGeneratedTests(root: Path, moduleDir: String, srcDir: String): List<String> {
    val testRoot = root.resolve(moduleDir).resolve("src/test/kotlin")
    if (!testRoot.isDirectory()) return emptyList()
    val current = "$srcDir/ProjectArchitectureTest.kt"
    return Files.walk(testRoot).use { paths ->
        paths.filter { it.isRegularFile() && it.fileName.toString() == "ProjectArchitectureTest.kt" }
            .map { root.relativize(it).toString().replace('\\', '/') }
            .filter { it != current }
            .sorted()
            .toList()
    }
}

/**
 * Adds `/build` to the module's [gitignore] (creating it), as Android Studio does for each module. Returns false when the
 * line was already there.
 */
internal fun addBuildToGitignore(gitignore: Path): Boolean {
    val lines = if (gitignore.isRegularFile()) gitignore.readLines() else emptyList()
    if (lines.any { it.trim() in setOf("/build", "/build/", "build", "build/") }) return false
    val text = lines.joinToString("\n")
    gitignore.writeText(if (text.isEmpty()) "/build\n" else "$text\n/build\n")
    return true
}
