@file:OptIn(ExperimentalCoroutinesApi::class)

package me.tbsten.katachi.intellij.uitest.generate

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import me.tbsten.katachi.intellij.data.generate.SingleFileGeneration
import me.tbsten.katachi.intellij.data.generate.SingleFileGenerationRequest
import me.tbsten.katachi.intellij.data.generate.SingleFileGenerationResult
import me.tbsten.katachi.intellij.presentation.entry.EntryGenerationLedger
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import me.tbsten.katachi.intellij.presentation.entry.LedgerEntry
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGenerationIdeEffects
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.rowOfTemplate
import me.tbsten.katachi.intellij.testing.rowsOf
import me.tbsten.katachi.intellij.testing.underRoot
import java.nio.file.Path

/** Where a file's generation stands, as the machine's own model of what the ledger must say. */
internal enum class FlowStatus { None, Generating, Failed, Succeeded }

/** What the disk, the editor and the ledger hold for a file: a refused generation changes none of it. */
internal data class FileSnapshot(val disk: String?, val document: String?, val unsaved: Boolean, val ledger: LedgerEntry?, val effectLog: Int)

internal class FlowRun(val file: Int, val result: Deferred<SingleFileGenerationResult>)

/**
 * The world a [GenerationFlowMachine] plays `SingleFileGeneration` in: two files, a fake disk and editor, the gated
 * template re-read and Gradle, the ledger, and the model the machine keeps beside them ([status], [runs], [touched]).
 */
internal abstract class GenerationFlowWorld {
    val log: MutableList<String> = mutableListOf()

    /** The kinds of ending the machine saw ("generated", "refused", ...), so a test can tell the sequences reached them all. */
    val outcomes: MutableSet<String> = mutableSetOf()
    val probe = FlowProbe()
    val dispatcher = ManualDispatcher()
    protected val scope = CoroutineScope(dispatcher + SupervisorJob())

    val fileSystem = FakeFileSystem()
    val effects = FakeGenerationIdeEffects(fileSystem)
    val ledger = EntryGenerationLedger()
    var mode: CatalogMode = CatalogMode.Normal

    private val controller = rowsOf("sample-jvm-with-captures").rowOfTemplate("api.Controller")
    private val resources = listOf("user", "admin")
    val names: List<String> = listOf("User", "Admin")
    val targets: List<Path> = resources.zip(names) { resource, name ->
        underRoot("src/main/kotlin/com/example/controller/$resource/${name}Controller.kt")
    }
    val generated: List<String> = resources.zip(names) { resource, name -> "package com.example.controller.$resource\n\nclass ${name}Controller\n" }

    val catalog = GatedCatalog(probe, { mode }, listOf(controller), ::beforeReload)
    val runner = GatedRunner(probe, fileSystem, targets, generated, names, ::beforeGradle)
    val spy = SpyGenerationEffects(effects, probe) { catalog.ownWrites }
    protected val generation = SingleFileGeneration(spy, runner, fileSystem, catalog, ledger)

    val runs: Array<FlowRun?> = arrayOfNulls(FILE_COUNT)
    val status: MutableList<FlowStatus> = MutableList(FILE_COUNT) { FlowStatus.None }

    /** Something changed the file after the run's provisional file was written (or since, for a finished run). */
    val touched: MutableList<Boolean> = MutableList(FILE_COUNT) { false }
    val acceptedRuns: IntArray = IntArray(FILE_COUNT)
    val commentable: List<Boolean> = listOf(true, false)

    fun controllerId() = controller.id

    fun textOf(file: Int): String? = effects.documents[targets[file]] ?: fileSystem.readText(targets[file])

    protected fun touch(file: Int, change: () -> Unit) {
        change()
        touched[file] = true
    }

    protected fun request(file: Int) = SingleFileGenerationRequest(
        controller,
        EntryOrigin.EditorFile(targets[file]),
        listOf("resource" to resources[file], "name" to names[file]),
        targets[file],
    )

    protected fun snapshot(file: Int) = FileSnapshot(
        fileSystem.readText(targets[file]),
        effects.documents[targets[file]],
        targets[file] in effects.unsaved,
        ledger.entryOf(targets[file]),
        effects.log.size,
    )

    protected fun saw(outcome: String) {
        outcomes += outcome
    }

    protected fun resume(file: Int) {
        probe.current = file
        dispatcher.runAll()
        probe.current = -1
    }

    protected fun resultOf(file: Int, result: Deferred<SingleFileGenerationResult>): SingleFileGenerationResult {
        if (!result.isCompleted) fail("file $file: the generation is still waiting")
        return resultOrError(result)
    }

    protected fun resultOrError(result: Deferred<SingleFileGenerationResult>): SingleFileGenerationResult {
        if (!result.isCompleted) fail("the generation is still waiting")
        result.getCompletionExceptionOrNull()?.let { throw IllegalStateException("the generation threw $it", it) }
        return result.getCompleted()
    }

    private fun beforeReload(file: Int) {
        val provisional = spy.provisionals[targets[file]]
        if (provisional == null || textOf(file) != provisional) probe.violation("file $file: the template re-read began before the provisional file was written")
    }

    /** Gradle is about to write: the file may hold no content, on disk or in the editor, and nothing unsaved. */
    private fun beforeGradle(file: Int) {
        val disk = fileSystem.readText(targets[file])
        val shown = textOf(file)
        val bad = disk == null || shown == null || isContent(disk) || isContent(shown) || targets[file] in effects.unsaved
        if (bad) probe.violation("file $file: Gradle began over disk=$disk shown=$shown unsaved=${targets[file] in effects.unsaved}")
    }

    protected fun fail(message: String): Nothing = throw IllegalStateException(message)
}
