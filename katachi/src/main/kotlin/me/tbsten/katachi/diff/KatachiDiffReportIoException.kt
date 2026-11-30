package me.tbsten.katachi.diff

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiCheckException
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri
import java.io.IOException

/**
 * [DiffReport] could not write one of its files.
 *
 * ## Example 1: say where the report was going
 * ```kt
 * import me.tbsten.katachi.diff.DiffReport
 * import me.tbsten.katachi.diff.KatachiDiffReportIoException
 * import me.tbsten.katachi.processor.process
 *
 * val failure = projectArchitecture.process(DiffReport, DiffReport.Args(htmlOutputFile = "/nowhere/diff.html"))
 *     .exceptionOrNull() as? KatachiDiffReportIoException
 * println(failure?.outputFile)
 * ```
 */
@ExperimentalKatachiApi
public class KatachiDiffReportIoException internal constructor(
    /** The file that could not be written, relative to where the processor was started unless absolute. */
    public val outputFile: String,
    cause: IOException,
) : KatachiCheckException(
    message = "The diff report could not be written to ${fileUri(absolutePathOf(outputFile))} : ${cause.message}\n" +
        "Check that the directory is writable, or pass another file with `--arg markdownOutputFile=`, " +
        "`--arg htmlOutputFile=`, `--arg jsonOutputFile=` or `--arg yamlOutputFile=`.",
    cause = cause,
)

/**
 * Every format of [DiffReport] was turned off, so a run would write nothing.
 *
 * ## Example 1: turn off the formats nobody reads, not all four
 * ```kt
 * import me.tbsten.katachi.diff.DiffReport
 *
 * // ./gradlew katachiDiff --arg markdown=false --arg html=false --arg yaml=false
 * DiffReport.Args(markdown = false, html = false, yaml = false)
 * ```
 */
@ExperimentalKatachiApi
public class KatachiDiffReportNothingToWriteException internal constructor() : KatachiDeclarationException(
    message = buildString {
        appendLine("The diff report was given markdown=false, html=false, json=false and yaml=false, so it has nothing to write.")
        appendLine("A run that writes no file looks like a success while producing nothing to read.")
        append(
            "Leave at least one of them on: remove one of the `--arg <format>=false`, or one of the " +
                "`enable = false` in `katachi { processors { diff { markdown { } html { } json { } yaml { } } } }`.",
        )
    },
)
