package me.tbsten.katachi.automerge

import java.io.File
import java.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.automerge.internal.AutoMergeInput
import me.tbsten.katachi.automerge.internal.judgeAutoMerge
import me.tbsten.katachi.automerge.internal.verdictJson
import me.tbsten.katachi.check.internal.LayoutIndex
import me.tbsten.katachi.check.internal.ledgerIn
import me.tbsten.katachi.diff.internal.buildDiffReportModel
import me.tbsten.katachi.diff.internal.changedFiles
import me.tbsten.katachi.diff.internal.resolveDiffRange
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri
import me.tbsten.katachi.internal.runProcessorCatching
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.internal.projectWalk

/**
 * Judges whether a change needs a human review: it does not when every role it touches is marked
 * [autoMerge] and every changed file belongs to a role.
 *
 * It compares the same way [me.tbsten.katachi.diff.DiffReport] does (`pr=`, or `before` against
 * `after`), puts the changed files under their roles, and needs a review when any of these holds:
 * a changed file belongs to no role, a deleted file belonged to no role, no role changed, or a
 * changed role is not marked [autoMerge] (nor named in `--arg allow=`).
 * A changed file under a directory that `ignore()` leaves out counts for the role that wrote the
 * `ignore()`, so the pages of a docs site a role ignores follow that role's [autoMerge].
 * Every reason found is listed, not only the first.
 *
 * A change that needs a review is an answer, not a failure: the run passes either way and writes
 * the [AutoMergeVerdict] as JSON (`shouldReview`, `changedRoles`, `reasons`) for a CI job to read,
 * for example to label the pull request or to approve it. Registered under the key `autoMerge`, so
 * a module that applies the Gradle plugin can run `./gradlew katachiAutoMerge` without registering
 * anything.
 *
 * ## Example 1: judge a pull request on CI
 * ```sh
 * ./gradlew :architecture-test:katachiAutoMerge --arg pr=1234
 * jq -r '.shouldReview' architecture-test/build/katachi/autoMerge/verdict.json
 * ```
 *
 * ## Example 2: judge the current branch against main from code
 * ```kt
 * import me.tbsten.katachi.automerge.AutoMergeJudge
 * import me.tbsten.katachi.processor.process
 *
 * val verdict = projectArchitecture.process(AutoMergeJudge, AutoMergeJudge.Args(before = "origin/main", after = "HEAD")).getOrThrow()
 * if (verdict.shouldReview) println(verdict.reasons.joinToString("\n"))
 * ```
 *
 * @see autoMerge
 * @see AutoMergeVerdict
 */
@ExperimentalKatachiApi
public object AutoMergeJudge : ArchitectureProcessor<AutoMergeJudge.Args, AutoMergeVerdict> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<AutoMergeVerdict> = runProcessorCatching {
        val args = context.args
        val walk = context.projectWalk
        val root = walk.projectRoot
        val range = resolveDiffRange(root, before = args.before, after = args.after, pr = args.pr)
        context.log("Comparing ${range.label}")
        val model = buildDiffReportModel(
            architecture = context.architecture,
            entries = walk.resolvedEntries,
            range = range,
            changes = changedFiles(root, range),
            weights = emptyList(),
            baseline = context.architecture.baseline?.ledgerIn(root)?.entries?.keys.orEmpty(),
        )
        val index = LayoutIndex(walk.resolvedEntries)
        val ignoringRolesByFile = model.ignored.map { index.ignoringRolesOf(it.path) }
        val verdict = judgeAutoMerge(
            architecture = context.architecture,
            input = AutoMergeInput(
                changedRoles = model.nodes.flatMap { it.roles() }.filter { it.changed }.map { it.role },
                noRoleFileCount = model.unassigned.size,
                noRoleDeletedFileCount = model.removed.size,
                ignoringRoles = ignoringRolesByFile.flatten().distinct(),
                unownedIgnoredFileCount = ignoringRolesByFile.count { it.isEmpty() },
            ),
            allow = args.allow,
        )
        val output = File(args.outputFile)
        try {
            output.absoluteFile.parentFile.mkdirs()
            output.writeText(verdictJson(verdict))
        } catch (cause: IOException) {
            throw KatachiAutoMergeVerdictIoException(args.outputFile, cause)
        }
        context.log(if (verdict.shouldReview) "Review needed:\n" + verdict.reasons.joinToString("\n") { "- $it" } else "No review needed")
        context.log("Wrote ${fileUri(absolutePathOf(args.outputFile))}")
        verdict
    }

    /**
     * The arguments of [AutoMergeJudge], each settable as `--arg <name>=<value>`.
     *
     * ## Example 1: judge a pull request and let one more group through
     * ```kt
     * import me.tbsten.katachi.automerge.AutoMergeJudge
     *
     * // ./gradlew katachiAutoMerge --arg pr=1234 --arg allow=Docs
     * AutoMergeJudge.Args(pr = "1234", allow = listOf("Docs"))
     * ```
     *
     * @constructor Takes the refs, the names to let through and where to write the verdict.
     */
    @Serializable
    public data class Args(
        /** The ref the change starts from. Ignored when [pr][Args.pr] is set. */
        val before: String = "HEAD",
        /** The ref the change ends at; empty for the working tree. Ignored when [pr][Args.pr] is set. */
        val after: String = "",
        /** A pull request number or URL, resolved with `gh pr view`. Wins over [before][Args.before] and [after][Args.after]. */
        val pr: String = "",
        /** Qualified names of groups and roles counted as marked [autoMerge] for this run, on top of the definition. */
        val allow: List<String> = emptyList(),
        /** Where the verdict's JSON goes, relative to the directory the processor was started in. */
        val outputFile: String = DEFAULT_OUTPUT_FILE,
    )
}

/**
 * What [AutoMergeJudge] answered for one change.
 *
 * ## Example 1: fail a script when a review is needed
 * ```kt
 * val verdict = projectArchitecture.process(AutoMergeJudge, AutoMergeJudge.Args(before = "origin/main", after = "HEAD")).getOrThrow()
 * check(!verdict.shouldReview) { verdict.reasons.joinToString("\n") }
 * ```
 *
 * @see AutoMergeJudge
 */
@ExperimentalKatachiApi
public class AutoMergeVerdict internal constructor(
    /** `true` when the change needs a human review; [reasons][AutoMergeVerdict.reasons] then says why. */
    public val shouldReview: Boolean,
    /** Qualified names of the roles the change touched. */
    public val changedRoles: List<String>,
    /** Why a review is needed, one sentence each; empty when none is. */
    public val reasons: List<String>,
) {
    override fun toString(): String = "AutoMergeVerdict(shouldReview=$shouldReview, changedRoles=$changedRoles, reasons=$reasons)"
}

private const val DEFAULT_OUTPUT_FILE: String = "build/katachi/autoMerge/verdict.json"
