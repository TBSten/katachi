package me.tbsten.katachi.intellij.preview

import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.presentation.DetailsKey
import me.tbsten.katachi.intellij.presentation.EmptyReason
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.LoadingState
import me.tbsten.katachi.intellij.presentation.ScreenPhase
import java.nio.file.Path

/** A template the last reload dropped: "Cache is gone" (E-45). Never rendered, so no file is needed. */
private val previewRemoved = template("data.Cache", null, emptyList(), emptyList())

private val compileErrorDetails = listOf(
    "e: file:///Users/dev/project/architecture-test/src/test/kotlin/RepositoryRole.kt:57:13 Unresolved reference 'implSufix'.",
    "e: file:///Users/dev/project/architecture-test/src/test/kotlin/RepositoryRole.kt:61:5 Type mismatch: inferred type is Int but String was expected.",
)

internal val statusScenarios: List<Scenario> = listOf(
    Scenario("initializing", KatachiScreenState(), narrowHeight = 240, wideHeight = 200),
    Scenario(
        "loading-initial",
        KatachiScreenState(loading = LoadingState(isInitial = true, currentTask = ":architecture-test:compileTestKotlin")),
        narrowHeight = 320,
        wideHeight = 240,
    ),
    Scenario("loading-cached", sampleList.copy(loading = LoadingState(isInitial = false))),
    Scenario("empty-no-templates", KatachiScreenState(phase = ScreenPhase.Empty(EmptyReason.NoTemplates)), narrowHeight = 320, wideHeight = 240),
    Scenario("empty-not-gradle", KatachiScreenState(phase = ScreenPhase.Empty(EmptyReason.NotGradle)), narrowHeight = 320, wideHeight = 240),
    Scenario("empty-not-synced", KatachiScreenState(phase = ScreenPhase.Empty(EmptyReason.NotSynced)), narrowHeight = 320, wideHeight = 240),
    Scenario("empty-not-installed", KatachiScreenState(phase = ScreenPhase.Empty(EmptyReason.NotInstalled())), narrowHeight = 320, wideHeight = 240),
    Scenario("empty-outdated", KatachiScreenState(phase = ScreenPhase.Empty(EmptyReason.Outdated("0.1.0"))), narrowHeight = 320, wideHeight = 240),
    Scenario("empty-search", ready(snapshot(arch, dataSource, repository, useCase, service)).then(KatachiIntent.Search("repo-xyz")), narrowHeight = 400, wideHeight = 300),
    Scenario(
        "error-compile",
        KatachiScreenState(
            phase = ScreenPhase.LoadError(LoadFailure.Gradle(GradleFailure.CompilationFailed(compileErrorDetails)), emptyList()),
        ).then(KatachiIntent.ToggleDetails(DetailsKey.LoadError)),
        narrowHeight = 480,
        wideHeight = 320,
    ),
    Scenario(
        "error-stale-sync",
        KatachiScreenState(
            phase = ScreenPhase.LoadError(
                LoadFailure.Gradle(GradleFailure.TaskNotFound(":architecture-test:katachiInternalTemplatesJson", listOf("Task 'katachiInternalTemplatesJson' not found in project ':architecture-test'."))),
                emptyList(),
            ),
        ),
        narrowHeight = 360,
        wideHeight = 260,
    ),
    Scenario(
        "error-json",
        KatachiScreenState(
            phase = ScreenPhase.LoadError(
                LoadFailure.IncompatibleJson(
                    Path.of("/Users/dev/project/architecture-test/build/katachi/internalTemplatesJson/templateDescription.json"),
                    "details[0].parameters[1]",
                    "missing key 'kind'",
                ),
                emptyList(),
            ),
        ).then(KatachiIntent.ToggleDetails(DetailsKey.LoadError)),
        narrowHeight = 440,
        wideHeight = 300,
    ),
    Scenario("error-cancelled", KatachiScreenState(phase = ScreenPhase.LoadError(LoadFailure.Cancelled, emptyList())), narrowHeight = 240, wideHeight = 200),
    Scenario(
        "banners-over-cached-list",
        sampleList.copy(
            loadErrorBanner = LoadFailure.Gradle(GradleFailure.CompilationFailed(compileErrorDetails)),
            removedTemplates = listOf(idOf(arch, previewRemoved)),
            view = sampleList.view.copy(definitionChanged = true),
        ),
    ),
)
