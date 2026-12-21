package me.tbsten.katachi.intellij.preview

import java.io.File
import javax.imageio.ImageIO

// The pages of the preview harness: the gallery of every PNG, and the before/after report of a verify that found a difference.

/** Writes one page showing every PNG, for agents and humans to look at. */
internal fun writeGallery(outDir: File, names: List<String>) {
    val rows = names.joinToString("\n") { name ->
        """<figure><img src="$name" alt="$name"><figcaption>$name</figcaption></figure>"""
    }
    File(outDir, "index.html").writeText(
        """
        <!doctype html>
        <meta charset="utf-8">
        <title>katachi preview gallery</title>
        <style>
            body { font-family: sans-serif; background: #808080; }
            figure { display: inline-block; margin: 8px; }
            img { display: block; border: 1px solid #333; image-rendering: pixelated; }
            figcaption { font-size: 12px; text-align: center; }
        </style>
        <h1>preview gallery</h1>
        $rows
        """.trimIndent(),
    )
}

/**
 * The before/after report of a verify that found a difference. Copies base and actual under report/
 * so it stands alone, and for a changed PNG draws report/diff/<name> ([PreviewGolden.diffImage]).
 */
internal fun writeReport(outDir: File, baseDir: File, diff: PreviewGolden.GoldenDiff): File {
    val reportDir = File(outDir, "report").apply { mkdirs() }
    File(reportDir, "base").mkdirs()
    File(reportDir, "actual").mkdirs()
    File(reportDir, "diff").mkdirs()

    fun copied(sub: String, dir: File, name: String): String? {
        val src = File(dir, name)
        if (!src.isFile) return null
        src.copyTo(File(reportDir, "$sub/$name"), overwrite = true)
        return "$sub/$name"
    }

    fun diffed(name: String): String? {
        val base = ImageIO.read(File(baseDir, name)) ?: return null
        val actual = ImageIO.read(File(outDir, name)) ?: return null
        ImageIO.write(PreviewGolden.diffImage(base, actual), "png", File(reportDir, "diff/$name"))
        return "diff/$name"
    }

    fun row(name: String, status: String): String {
        val base = copied("base", baseDir, name)
        val actual = copied("actual", outDir, name)
        val diff = if (status == "changed") diffed(name) else null
        fun cell(path: String?) = path?.let { """<img src="$it" alt="$it">""" } ?: "<em>(none)</em>"
        return """<tr><td>$name</td><td>$status</td><td>${cell(base)}</td><td>${cell(diff)}</td><td>${cell(actual)}</td></tr>"""
    }

    val rows = diff.changed.joinToString("\n") { row(it, "changed") } + "\n" +
        diff.new.joinToString("\n") { row(it, "new") } + "\n" +
        diff.missing.joinToString("\n") { row(it, "missing") }
    val report = File(reportDir, "index.html")
    report.writeText(
        """
        <!doctype html>
        <meta charset="utf-8">
        <title>verifyPreview report</title>
        <style>
            body { font-family: sans-serif; background: #808080; }
            table { border-collapse: collapse; }
            td, th { border: 1px solid #333; padding: 6px; vertical-align: top; }
            img { display: block; max-width: 360px; image-rendering: pixelated; }
        </style>
        <h1>verifyPreview report (base vs actual)</h1>
        <table>
            <tr><th>png</th><th>status</th><th>base (before)</th><th>diff</th><th>actual (after)</th></tr>
            $rows
        </table>
        """.trimIndent(),
    )
    return report
}

/**
 * The list of the differing PNGs in Markdown, for the CI job summary (the images are in the
 * report, uploaded as an artifact).
 */
internal fun writeSummary(file: File, diff: PreviewGolden.GoldenDiff) {
    file.parentFile.mkdirs()
    fun section(title: String, names: List<String>) =
        if (names.isEmpty()) "" else "\n**$title (${names.size})**\n\n" + names.joinToString("\n") { "- `$it`" } + "\n"
    file.writeText(
        "### verifyPreview: PNGs that differ from the base\n" +
            section("changed", diff.changed) +
            section("new (not in the base)", diff.new) +
            section("missing (only in the base)", diff.missing) +
            "\nThe before/after report is in the `preview-diff` artifact (report/index.html).\n",
    )
}
