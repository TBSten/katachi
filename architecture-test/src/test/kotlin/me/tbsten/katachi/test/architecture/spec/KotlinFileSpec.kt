package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe

/**
 * Keeps every Kotlin file short enough to read in one sitting. Comments and blank lines count
 * too. A file over the limit is split by what it holds, not into numbered parts.
 *
 * `sample/` and `resources` directories are left out: they are fixtures that copy a user's
 * project, not katachi's own code. Konsist already skips `build/`.
 */
class KotlinFileSpec : FreeSpec({
    "Kotlin のファイルは $MAX_LINES 行まで" {
        val tooLong = Konsist.scopeFromProject().files
            .filterNot { it.isSkipped() }
            .map { it to it.text.removeSuffix("\n").lines().size }
            .filter { (_, lines) -> lines > MAX_LINES }
            .map { (file, lines) -> "${file.projectPath.removePrefix("/")} ($lines 行)" }
            .sorted()
        withClue("$MAX_LINES 行を超えたファイルは、中身の意味で分ける（Part2 のような番号で分けない）") {
            tooLong shouldBe emptyList()
        }
    }
})

private const val MAX_LINES = 200

private val SKIPPED_DIRECTORIES = setOf("sample", "resources")

private fun KoFileDeclaration.isSkipped(): Boolean =
    projectPath.split('/').any { it in SKIPPED_DIRECTORIES || it.startsWith(".") }
