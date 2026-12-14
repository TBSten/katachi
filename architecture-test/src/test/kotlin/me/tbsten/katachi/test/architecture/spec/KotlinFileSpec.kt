package me.tbsten.katachi.test.architecture.spec

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.File
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.files.internal.findProjectRoot

/**
 * Keeps every Kotlin file short enough to read in one sitting. Comments and blank lines count
 * too. A file over the limit is split by what it holds, not into numbered parts.
 *
 * `sample/` and `resources` directories are left out: they are fixtures that copy a user's
 * project, not katachi's own code.
 */
class KotlinFileSpec : FreeSpec({
    "Kotlin のファイルは $MAX_LINES 行まで" {
        val tooLong = kotlinFiles(projectRoot())
            .map { it to it.readLines().size }
            .filter { (_, lines) -> lines > MAX_LINES }
            .map { (file, lines) -> "${file.relativeTo(projectRoot()).invariantSeparatorsPath} ($lines 行)" }
            .sorted()
        withClue("$MAX_LINES 行を超えたファイルは、中身の意味で分ける（Part2 のような番号で分けない）") {
            tooLong shouldBe emptyList()
        }
    }
})

private const val MAX_LINES = 200

private val SKIPPED_DIRECTORIES = setOf("build", "sample", "resources", "node_modules")

private fun kotlinFiles(root: File): List<File> = root.walkTopDown()
    .onEnter { dir -> dir == root || (dir.name !in SKIPPED_DIRECTORIES && !dir.name.startsWith(".")) }
    .filter { it.isFile && it.extension == "kt" }
    .toList()

@OptIn(InternalKatachiApi::class)
private fun projectRoot(): File = File(findProjectRoot(RealFileSystem()).path.value)
