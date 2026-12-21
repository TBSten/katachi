@file:OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class) // ImageComposeScene

package me.tbsten.katachi.intellij.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import me.tbsten.katachi.intellij.presentation.EnglishKatachiStrings
import me.tbsten.katachi.intellij.presentation.JapaneseKatachiStrings
import me.tbsten.katachi.intellij.presentation.GenerationState
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.KatachiStrings
import me.tbsten.katachi.intellij.presentation.uiStateOf
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.KatachiToolWindowContent
import me.tbsten.katachi.intellij.ui.LocalStaticRendering
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.system.exitProcess

/**
 * The headless preview harness: renders the tool window's Jewel/Compose UI to PNGs without
 * starting an IDE, writes a gallery, and syncs or compares the VRT golden.
 *
 * Run through Gradle:
 * - `renderPreview` — render every PNG and write the gallery (build/preview/index.html)
 * - `verifyPreview` — render every PNG and compare with the base's, which `renderPreviewBase` draws
 *   from a git worktree of the base commit on the same machine (nothing is committed as a golden);
 *   any changed / new / missing PNG is listed, with a before/after report at build/preview/report/index.html
 *
 * The base's PNGs are passed as the system property `katachi.preview.baseDir` (a directory); without
 * it, verify only renders and runs the gates.
 */

/** Every state of the screen spec (PreviewScenarios.kt), each docked narrow and wide. */
private val scenarios: List<Scenario> = statusScenarios + listScenarios + generationScenarios + longScenario + revealScenarios + reviewScenarios + setScenarios

/** One PNG per scenario × layout × language × theme. */
private data class Render(val scenario: Scenario, val layout: String, val width: Int, val height: Int)

private val renders: List<Render> = scenarios.flatMap { s ->
    listOf(
        Render(s, "narrow", NARROW_WIDTH, s.narrowHeight),
        Render(s, "wide", WIDE_WIDTH, s.wideHeight),
    )
}

/**
 * The tool window's languages. The file name of Japanese has no language, as the dialog's scenarios
 * (Japanese unless named `english-`), and English carries `-en`.
 */
private enum class Language(val suffix: String, val strings: KatachiStrings, val themes: List<Pair<String, Boolean>>) {
    Japanese("", JapaneseKatachiStrings, listOf("light" to false, "dark" to true)),

    // Light only: a theme changes the colors and never where the text wraps, which is what English changes.
    English("-en", EnglishKatachiStrings, listOf("light" to false)),
}

fun main(args: Array<String>) {
    // Also passed as Gradle jvmArgs; set again so that a plain run from the IDE works too.
    System.setProperty("java.awt.headless", "true")
    System.setProperty("skiko.renderApi", "SOFTWARE")

    val mode = args.firstOrNull()
    if (mode != "render" && mode != "verify") {
        System.err.println("usage: PreviewMainKt <render|verify>  (gradle: renderPreview / verifyPreview)")
        exitProcess(2)
    }

    // Relative to the JavaExec working directory, which is the plugin project directory.
    val outDir = File("build/preview")
    // The base's PNGs, rendered by renderPreviewBase from a worktree of the base commit.
    val baseDir = System.getProperty(BASE_PROPERTY)?.takeIf { it.isNotBlank() }?.let(::File)

    // Clean managed outputs first, so a renamed or removed scenario leaves no stale PNG behind.
    PreviewChecks.cleanManagedOutputs(outDir)
    outDir.mkdirs()

    val expected = renders.flatMap { r ->
        Language.entries.flatMap { language -> language.themes.map { (theme, _) -> fileNameOf(r, language, theme) } }
    }.toSet() + expectedDialogFiles()
    val toolWindowFailures = mutableListOf<String>()
    for (render in renders) {
        for (language in Language.entries) {
            for ((theme, dark) in language.themes) {
                toolWindowFailures += renderScenario(render, language.strings, dark, File(outDir, fileNameOf(render, language, theme)))
            }
        }
    }
    val dialogs = renderDialogScenarios(outDir)
    writeGallery(outDir, expected.sorted())

    // Mechanical gates, so that eyeballing the PNGs is not the only check.
    val gateFailures = buildList {
        addAll(toolWindowFailures)
        addAll(dialogs.gateFailures)
        addAll(PreviewChecks.unexpectedFileSet(outDir, expected))
        addAll(
            PreviewChecks.transparentCornerPngs(expected.sorted().map { File(outDir, it) }).map {
                "PNG with a transparent corner: ${it.name} — paint the render root with the theme surface"
            },
        )
    }
    if (gateFailures.isNotEmpty()) {
        System.err.println("preview gates failed (${gateFailures.size}):")
        gateFailures.forEach { System.err.println("  - $it") }
        exitProcess(1)
    }

    println("gallery: ${File(outDir, "index.html").toPath().toAbsolutePath().toUri()} (${expected.size} PNGs)")
    if (mode == "render") return
    if (baseDir == null) {
        println("verifyPreview: no base to compare with (-Pkatachi.preview.base=none, or the base is this commit with no change); the gates passed")
        return
    }

    val diff = PreviewGolden.diffAgainstGolden(outDir, baseDir, expected)
    if (diff.isEmpty()) {
        println("verifyPreview OK: matches the base (${expected.size} PNGs)")
        return
    }
    val report = writeReport(outDir, baseDir, diff)
    writeSummary(File(outDir, "report/summary.md"), diff)
    val failOnChange = System.getProperty(FAIL_ON_CHANGE_PROPERTY) == "true"
    val out = if (failOnChange) System.err else System.out
    out.println("verifyPreview: ${diff.changed.size + diff.new.size + diff.missing.size} PNGs differ from the base")
    diff.changed.forEach { out.println("  changed: $it") }
    diff.new.forEach { out.println("  new (not in the base): $it") }
    diff.missing.forEach { out.println("  missing (only in the base): $it") }
    out.println("Before/after: ${report.toPath().toAbsolutePath().toUri()}. Look at it to see the change is the one you meant.")
    if (failOnChange) exitProcess(1)
}

/** The directory of the base's PNGs, set by verifyPreview. */
private const val BASE_PROPERTY = "katachi.preview.baseDir"

/** `true` to fail verifyPreview when a PNG differs from the base, instead of only reporting it. */
private const val FAIL_ON_CHANGE_PROPERTY = "katachi.preview.failOnChange"

private fun fileNameOf(render: Render, language: Language, theme: String) =
    "preview-${render.scenario.name}-${render.layout}${language.suffix}-$theme.png"

/**
 * Standalone Jewel Int UI theme + one frame of an [ImageComposeScene] -> PNG (what renderComposeScene
 * does, kept open to read the texts). Returns what the font gate says about the texts it drew.
 */
private fun renderScenario(render: Render, strings: KatachiStrings, dark: Boolean, out: File): List<String> {
    val ui = uiStateOf(localizedForPreview(render.scenario.state, strings), strings, PREVIEW_NOW)
    val scene = ImageComposeScene(render.width, render.height, Density(1f)) {
        PreviewTheme(isDark = dark) {
            CompositionLocalProvider(LocalStaticRendering provides true) {
                // Paint the whole root with the panel background; the transparent-corner gate needs it.
                Box(Modifier.fillMaxSize().background(JewelTheme.globalColors.panelBackground)) {
                    KatachiToolWindowContent(ui, onIntent = {})
                }
            }
        }
    }
    try {
        var now = 0L
        fun frame() = scene.render(now.also { now += FRAME_NANOS })
        val open = render.scenario.open
        if (open != null) {
            repeat(3) { frame() }
            when (open) {
                is ScenarioOpen.Candidates -> clickPart(scene, KatachiTestTags.field(open.field), atChevron = true)
                is ScenarioOpen.RowMenu -> clickPart(scene, KatachiTestTags.moreMenu(open.template))
            }
            repeat(3) { frame() }
        }
        // ⭐️ クリック後だけ、連続 2 フレームが同じになるまで描く（KATACHI-378）
        val png = if (open != null) settledPng(::frame) else frame().encodeToData(EncodedImageFormat.PNG)!!.bytes
        out.writeBytes(png)
        return PreviewChecks.fontProblems(drawnTextsOf(scene), PreviewFonts::covers).map { "${out.name}: $it" }
    } finally {
        scene.close()
    }
}

/**
 * The scenarios hold the Local History label as the Japanese bundle writes it (`localHistory.label`);
 * the English tool window shows the English bundle's one, so that a screen never mixes the two.
 */
private fun localizedForPreview(state: KatachiScreenState, strings: KatachiStrings): KatachiScreenState {
    val generation = state.generation as? GenerationState.Finished ?: return state
    if (strings !== EnglishKatachiStrings) return state
    val label = generation.localHistoryLabel?.replace("生成前（", "before generating (")?.replace("）", ")") ?: return state
    return state.copy(generation = generation.copy(localHistoryLabel = label))
}
