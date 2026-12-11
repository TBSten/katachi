package me.tbsten.katachi.intellij.ide

import kotlinx.coroutines.CompletableDeferred
import me.tbsten.katachi.intellij.data.gradle.GradleTaskInvocation
import java.nio.file.Files
import java.nio.file.Path

// What DiskGradleRunner answers with (its plans), and the file writes it shares between them.

/**
 * What one load of the definitions (`katachiInternalTemplatesJson` / `katachiInternalDefinitionJson`) answers
 * with, in the order of the loads.
 *
 * [json] is written into every module of the request that runs the templates task, [definitionJson] into
 * every module that runs the definition task; `null` takes the module's fixture (see
 * [DiskGradleRunner.fixtureOf] / [DiskGradleRunner.definitionOf]). [fails] makes the build fail without writing anything.
 * A [gate] holds the build after it started until the test completes it.
 */
internal data class LoadAnswer(
    val json: String? = null,
    val fails: Boolean = false,
    val definitionJson: String? = null,
    val gate: CompletableDeferred<Unit>? = null,
    /** With [fails]: the `definition-errors.json` katachi left beside the failed definition task (ide-authoring design 2.1). */
    val definitionErrorsJson: String? = null,
)

/**
 * One check (`:<module>:test`) of the fake Gradle. As katachi's test task does, it first deletes the module's
 * last reports, then writes [sarif] (none: `report { sarif = true }` is missing) as `build/reports/katachi/katachi.sarif`.
 * With [partialFirst] it writes that cut-off text first and the whole one [partialMillis] later, as a write the
 * IDE reads in the middle of. A [gate] holds the build after the deletion. [fails]: the tests failed (the SARIF is still written).
 */
internal class PlannedCheck(
    val sarif: String?,
    val fails: Boolean = false,
    val partialFirst: String? = null,
    val partialMillis: Long = 400,
    val gate: CompletableDeferred<Unit>? = null,
) {
    val reachedGate: CompletableDeferred<Unit> = CompletableDeferred()

    /** Completes when the check has stopped, whatever the way: written, cancelled or failed. A test that opens the [gate] awaits it before it ends, so the fake does not write under a folder `tearDown` is deleting. */
    val finished: CompletableDeferred<Unit> = CompletableDeferred()
}

/** The `katachiTemplate` invocation a [PlannedGeneration] answers: which module, and the `--arg`s it was given. */
internal data class GenerationCall(val module: String, val moduleDir: Path, val root: Path, val args: List<Pair<String, String>>) {
    /** The `--arg template=...` value, the complete specifier of the template. */
    val template: String? get() = arg("template")

    /** The last value given for [key]. */
    fun arg(key: String): String? = args.lastOrNull { it.first == key }?.second
}

/**
 * One generation of the fake Gradle, decided from what it was asked for.
 *
 * [files] maps the call to the files to write (path to content); a relative path is under the
 * root of the project. It is not called when [fails]. A generation with a [gate] prints what it
 * would write, waits on the gate, then writes; [reachedGate] completes once it waits.
 */
internal class PlannedGeneration(
    val fails: Boolean = false,
    val gate: CompletableDeferred<Unit>? = null,
    val files: (GenerationCall) -> Map<Path, String> = { emptyMap() },
) {
    val reachedGate: CompletableDeferred<Unit> = CompletableDeferred()
}

/** The module a task of the fake Gradle runs in: `:app:test` → `app`. */
internal fun gradleModuleOf(invocation: GradleTaskInvocation): String = invocation.taskPath.substringBeforeLast(':').trim(':')

/** What the fake Gradle prints when [taskPath] fails. */
internal fun gradleFailureLines(taskPath: String): List<String> = listOf("> Task $taskPath FAILED", "", "BUILD FAILED in 1s")

/** Writes a placeholder at each file the contract output [lines] report as written. */
internal fun writeReportedFakeFiles(lines: List<String>) {
    for (line in lines) {
        val uri = line.substringAfter("[template] Wrote ", missingDelimiterValue = "").takeIf { it.startsWith("file:") } ?: continue
        writeFakeFile(Path.of(java.net.URI(uri)), "// written by the fake Gradle\n")
    }
}

/** Writes [text] at [path], making its directories. */
internal fun writeFakeFile(path: Path, text: String) {
    Files.createDirectories(path.parent)
    Files.writeString(path, text)
}
