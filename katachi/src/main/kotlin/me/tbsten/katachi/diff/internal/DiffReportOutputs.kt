package me.tbsten.katachi.diff.internal

import java.io.File
import me.tbsten.katachi.dsl.files.FsPath
import java.io.IOException
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.diff.KatachiDiffReportIoException
import me.tbsten.katachi.diff.KatachiDiffReportNothingToWriteException
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri

// Writes the reports args asks for; nothing is written until every one of them is rendered.
internal fun writeDiffReports(model: DiffReportModel, root: FsPath, range: DiffRange, args: DiffReport.Args, log: (String) -> Unit) {
    if (!args.markdown && !args.html && !args.json && !args.yaml) throw KatachiDiffReportNothingToWriteException()
    val outputs = buildList {
        if (args.html) add(File(args.htmlOutputFile) to renderDiffHtml(model, commitHistory(root, range)))
        if (args.markdown) {
            val summary = File(args.markdownOutputFile)
            val names = MarkdownFileNames(summary.name)
            val written = renderDiffMarkdown(model, names)
            // A listing an earlier run wrote and this one has nothing for would otherwise be read as current.
            for (name in names.all - written.keys) File(summary.absoluteFile.parentFile, name).delete()
            for ((name, content) in written) add(File(summary.absoluteFile.parentFile, name) to content)
        }
        if (args.json || args.yaml) {
            val data = diffReportData(model)
            if (args.json) add(File(args.jsonOutputFile) to data.renderJson())
            if (args.yaml) add(File(args.yamlOutputFile) to data.renderYaml())
        }
    }
    for ((file, content) in outputs) {
        try {
            file.absoluteFile.parentFile.mkdirs()
            file.writeText(content)
        } catch (cause: IOException) {
            throw KatachiDiffReportIoException(file.path, cause)
        }
        log("Wrote ${fileUri(absolutePathOf(file.path))} ")
    }
}

internal const val DEFAULT_MARKDOWN_OUTPUT_FILE: String = "build/katachi/diff/diff-report.md"

internal const val DEFAULT_HTML_OUTPUT_FILE: String = "build/katachi/diff/diff-report.html"

internal const val DEFAULT_JSON_OUTPUT_FILE: String = "build/katachi/diff/diff-report.json"

internal const val DEFAULT_YAML_OUTPUT_FILE: String = "build/katachi/diff/diff-report.yaml"

internal const val DEFAULT_MAX_FILES: Int = 100
