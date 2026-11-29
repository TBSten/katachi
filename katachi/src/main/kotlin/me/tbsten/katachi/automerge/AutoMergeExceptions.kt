package me.tbsten.katachi.automerge

import java.io.IOException
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiCheckException
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri

/**
 * A name passed as `--arg allow=` to [AutoMergeJudge] is neither a group nor a role of the definition.
 *
 * ## Example 1: let a group through by its qualified name
 * ```kt
 * import me.tbsten.katachi.automerge.AutoMergeJudge
 *
 * // ./gradlew katachiAutoMerge --arg allow=Docs,DevSupport.GitHub
 * AutoMergeJudge.Args(allow = listOf("Docs", "DevSupport.GitHub"))
 * ```
 *
 * @see AutoMergeJudge.Args.allow
 */
@ExperimentalKatachiApi
public class KatachiUnknownAutoMergeAllowException internal constructor(
    /** The name as given. */
    public val name: String,
    /** Qualified names of every group and role of the definition, the names `allow` may use. */
    public val knownNames: List<String>,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("Unknown name \"$name\" passed as `--arg allow=` to katachiAutoMerge.")
        appendLine("A name that matches nothing would let nothing through, and the run would look as if it had.")
        append("Use the qualified name of a group or a role. Known names: ${knownNames.joinToString(", ")}")
    },
)

/**
 * [AutoMergeJudge] could not write its verdict.
 *
 * ## Example 1: write the verdict somewhere writable
 * ```kt
 * import me.tbsten.katachi.automerge.AutoMergeJudge
 *
 * // ./gradlew katachiAutoMerge --arg outputFile=build/verdict.json
 * AutoMergeJudge.Args(outputFile = "build/verdict.json")
 * ```
 *
 * @see AutoMergeJudge.Args.outputFile
 */
@ExperimentalKatachiApi
public class KatachiAutoMergeVerdictIoException internal constructor(
    /** The file that could not be written, relative to where the processor was started unless absolute. */
    public val outputFile: String,
    cause: IOException,
) : KatachiCheckException(
    message = "The auto-merge verdict could not be written to ${fileUri(absolutePathOf(outputFile))} : ${cause.message}\n" +
        "Check that the directory is writable, or pass another file with `--arg outputFile=`.",
    cause = cause,
)
