package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.provider.KoAnnotationProvider
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.File

/**
 * Finds `@OptIn` / `@file:OptIn` that name a marker the module already opts into for every file with
 * `optIn.add(...)` in its `build.gradle.kts`. The Kotlin compiler does not warn about such an `@OptIn`
 * (not even with `-Werror`), so it would stay there for good.
 *
 * `sample/` is left out: it has no module-wide opt-in, and its `@OptIn` shows users how to opt in.
 */
class RedundantOptInSpec : FreeSpec({
    "build.gradle.kts で全体に opt-in 済みのマーカーを @OptIn で重ねて指名しない" {
        val redundant = modulesWithOptIn().flatMap { (module, markers) ->
            Konsist.scopeFromDirectory("$module/src").files.flatMap { file ->
                optInMarkersOf(file).filter { it in markers }.map { "$module: ${file.projectPath.removePrefix("/")} の @OptIn($it::class)" }
            }
        }.sorted()
        withClue("<module>/build.gradle.kts の optIn で全体に opt-in 済み。ファイル・宣言の @OptIn は消すこと（コンパイラは不要な @OptIn を警告しない）") {
            redundant shouldBe emptyList()
        }
    }
})

/** Module directory to the simple names of the markers its `build.gradle.kts` opts into. */
private fun modulesWithOptIn(): Map<String, Set<String>> {
    // `getProperty` is a platform type; the JVM always defines `user.dir`.
    val workingDir = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
    val root = requireNotNull(generateSequence(workingDir) { it.parentFile }.firstOrNull { File(it, "settings.gradle.kts").exists() }) {
        "settings.gradle.kts が $workingDir とその親に見つからない"
    }
    return root.listFiles { file -> File(file, "build.gradle.kts").exists() }.orEmpty()
        .associate { it.name to optInMarkersIn(File(it, "build.gradle.kts").readLines()) }
        .filterValues { it.isNotEmpty() }
}

// Reads only the quoted names in `optIn.add("…")` / `optIn.addAll("…", …)`; commented-out lines do not count.
private fun optInMarkersIn(lines: List<String>): Set<String> {
    val code = lines.filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
    return Regex("""optIn\.add(?:All)?\(([^)]*)\)""").findAll(code)
        .flatMap { call -> Regex("\"([\\w.]+)\"").findAll(call.groupValues[1].lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")) }
        .map { it.groupValues[1].substringAfterLast('.') }
        .toSet()
}

private fun optInMarkersOf(file: KoFileDeclaration): List<String> =
    (listOf<KoAnnotationProvider>(file) + file.declarations(includeNested = true, includeLocal = true).filterIsInstance<KoAnnotationProvider>())
        .flatMap { it.annotations }
        .filter { it.name == "OptIn" }
        .flatMap { annotation -> Regex("""(\w+)::class""").findAll(annotation.text).map { it.groupValues[1] } }
