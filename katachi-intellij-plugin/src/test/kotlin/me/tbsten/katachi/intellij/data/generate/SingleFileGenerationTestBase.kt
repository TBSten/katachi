package me.tbsten.katachi.intellij.data.generate

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.presentation.entry.EntryGenerationLedger
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGenerationCatalog
import me.tbsten.katachi.intellij.testing.FakeGenerationIdeEffects
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.editorFile
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.placementMatch
import me.tbsten.katachi.intellij.testing.rowOfTemplate
import me.tbsten.katachi.intellij.testing.rowsOf
import me.tbsten.katachi.intellij.testing.singleFileRequest
import me.tbsten.katachi.intellij.testing.underRoot
import java.nio.file.Path
import java.time.Instant

abstract class SingleFileGenerationTestBase {
    internal val fs = FakeFileSystem()

    internal val effects = FakeGenerationIdeEffects(fs)

    internal val ledger = EntryGenerationLedger()

    internal val rows = rowsOf("sample-jvm-with-captures")

    internal val controller = rows.rowOfTemplate("api.Controller")

    internal val target = underRoot("src/main/kotlin/com/example/controller/user/UserController.kt")

    internal val generated = "package com.example.controller.user\n\nclass UserController\n"

    /** Reloads answer with [reloaded]; each reload and each build is logged into the effects' log, in order. */
    internal var reloaded: (Int) -> GenerationCatalogReload = { reloadedWith(rows) }

    internal val catalog = FakeGenerationCatalog { _, count -> effects.log += "json"; reloaded(count) }

    internal var build: (Int) -> FakeRun = { success(target to generated) }

    internal val runner = FakeGradleTaskRunner(fs) { _, count -> effects.log += "gradle"; build(count) }

    internal val generation = SingleFileGeneration(effects, runner, fs, catalog, ledger)

    internal fun request(to: Path = target, args: List<Pair<String, String>> = listOf("resource" to "user", "name" to "User")) =
        singleFileRequest(placementMatch(controller.template, module()), editorFile(ROOT.relativize(to).toString()), args, to)

    internal fun reloadedWith(templates: List<ModuleTemplate>) = GenerationCatalogReload.Reloaded(
        listOf(DescriptionSnapshot(module(), "0.3.0", templates.map { it.template }, Instant.EPOCH)),
        TemplatePlacementIndex.EMPTY,
    )

    internal fun success(vararg files: Pair<Path, String>) = FakeRun(
        lines = listOf("> Task :arch-a:katachiTemplate", "  [template] Generating ${files.size} files under ${ROOT.toUri()}") +
            files.map { "  [template] Wrote ${it.first.toUri()}" } + "BUILD SUCCESSFUL in 1s",
        writes = files.toMap(),
    )

    internal val failure = FakeRun(listOf("> Task :arch-a:katachiTemplate FAILED", "", "BUILD FAILED in 1s"), GradleRunOutcome.Failed)

    internal fun run(request: SingleFileGenerationRequest = request()) = runBlocking { generation.run(request) }
}
