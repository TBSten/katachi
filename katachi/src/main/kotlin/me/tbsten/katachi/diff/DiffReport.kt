package me.tbsten.katachi.diff

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.internal.DEFAULT_FULL_IMPORTANCE_LINES
import me.tbsten.katachi.diff.internal.writeDiffReports
import me.tbsten.katachi.diff.internal.DEFAULT_MARKDOWN_OUTPUT_FILE
import me.tbsten.katachi.diff.internal.DEFAULT_HTML_OUTPUT_FILE
import me.tbsten.katachi.diff.internal.DEFAULT_JSON_OUTPUT_FILE
import me.tbsten.katachi.diff.internal.DEFAULT_YAML_OUTPUT_FILE
import me.tbsten.katachi.diff.internal.DEFAULT_MAX_FILES
import me.tbsten.katachi.diff.internal.diffReportModelOf
import me.tbsten.katachi.diff.internal.resolveDiffRange
import me.tbsten.katachi.internal.runProcessorCatching
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.internal.projectWalk

/**
 * Writes a report of which roles and groups a git diff touched, as HTML, Markdown, JSON and YAML.
 *
 * Every changed file is put under each role whose `layout { }` allows it, and every group and
 * role of the definition is listed, changed or not, so a reviewer sees at a glance which part of
 * the architecture a change lands in. Unchanged groups start folded. Where a file is after the
 * change decides, so a file renamed out of every role is in no role. A file no role allows is
 * listed under "(no role)" with a warning, as the architecture test fails on it. When the
 * definition declares `baseline()` and the baseline holds such a file back, it is listed under
 * "(no role, held back by the baseline)" instead, folded and without the warning: the
 * architecture test does not fail on it. A file under a directory the layout `ignore()`s is
 * listed under "(ignored)", folded and without the warning: the architecture test does not look
 * at it. Neither does it look at a file the change deletes, so a deleted file no role allows is
 * listed under "(no role, deleted)", folded and without the warning.
 *
 * Registered under the key `diff`, so a module that applies the Gradle plugin can run
 * `./gradlew katachiDiff` without registering anything.
 *
 * ## What is compared
 *
 * - `pr=` set: the pull request's base and head, resolved with the GitHub CLI and compared the
 *   way GitHub does (`git diff base...head`).
 * - otherwise `before` against `after` (`git diff before..after`). An empty `after` means the
 *   working tree, untracked files included.
 *
 * `before..after` compares two points, not what a branch changed. When `main` has moved on since
 * the branch was cut, `--arg before=origin/main` shows what `main` gained as deleted files. To see
 * only the branch's own change, as a pull request does, use `--arg before=<merge-base>` (the
 * output of `git merge-base origin/main HEAD`) or `--arg pr=`.
 *
 * ## The report as data
 *
 * The JSON and the YAML hold the same tree for a script to read: `nodes` holds the groups
 * (`type: group`, with `children`) and the roles (`type: role`, with `weight` and `files`) of the
 * definition, changed or not, and `noRole`, `baselined`, `noRoleDeleted` and `ignored` hold the
 * files no role allows, as the four sections above do. Every node and file carries `added`,
 * `deleted`, `score` (diff lines times weight) and `importance` (0 to `summary.maxImportance`).
 * `summary` holds the totals, `changedRoles`, the qualified names of the roles the change
 * touched, and `noRoleFileCount`, the files the architecture test fails on for being in no role.
 * `schemaVersion` goes up when a key is renamed or removed, not when one is added.
 *
 * ## Example 1: report the current branch against main from code
 * ```kt
 * import me.tbsten.katachi.diff.DiffReport
 * import me.tbsten.katachi.processor.process
 *
 * projectArchitecture.process(DiffReport, DiffReport.Args(before = "origin/main", after = "HEAD")).getOrThrow()
 * ```
 *
 * ## Example 2: run it from the command line
 * ```sh
 * ./gradlew :architecture-test:katachiDiff --arg before=origin/main
 * ./gradlew :architecture-test:katachiDiff --arg pr=1234 --arg weights=Domain=2,Presentation.ViewModel=0.5
 * ```
 *
 * ## Example 3: list the roles a change touched from a script
 * ```sh
 * ./gradlew :architecture-test:katachiDiff --arg before=origin/main
 * jq -r '.summary.changedRoles[]' architecture-test/build/katachi/diff/diff-report.json
 * ```
 *
 * @see Args
 */
@ExperimentalKatachiApi
public object DiffReport : ArchitectureProcessor<DiffReport.Args, Unit> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<Unit> = runProcessorCatching {
        val args = context.args
        if (args.fullImportanceLines <= 0) throw KatachiInvalidFullImportanceLinesException(args.fullImportanceLines)
        val walk = context.projectWalk
        val root = walk.projectRoot
        val range = resolveDiffRange(root, before = args.before, after = args.after, pr = args.pr)
        context.log("Comparing ${range.label}")
        val model = diffReportModelOf(context.architecture, walk.resolvedEntries, root, range, args)
        writeDiffReports(model, root, range, args) { message -> context.log(message) }
    }

    /**
     * What to compare, how to weigh it, and where the report goes.
     *
     * ## Example 1: weigh the domain double and the view models half
     * ```kt
     * import me.tbsten.katachi.diff.DiffReport
     *
     * DiffReport.Args(
     *     before = "origin/main",
     *     after = "HEAD",
     *     weights = listOf("Domain=2", "Presentation.ViewModel=0.5"),
     * )
     * ```
     *
     * ## Example 2: list every changed file of a large change
     * ```kt
     * import me.tbsten.katachi.diff.DiffReport
     *
     * // ./gradlew katachiDiff --arg before=origin/main --arg maxFiles=0
     * DiffReport.Args(before = "origin/main", maxFiles = 0)
     * ```
     *
     * ## Example 3: only the Markdown, into the module directory
     * ```kt
     * import me.tbsten.katachi.diff.DiffReport
     *
     * // ./gradlew katachiDiff --arg html=false --arg markdownOutputFile=diff-report.md
     * DiffReport.Args(html = false, markdownOutputFile = "diff-report.md")
     * ```
     *
     * ## Example 4: count a smaller change as full importance
     * ```kt
     * import me.tbsten.katachi.diff.DiffReport
     *
     * // ./gradlew katachiDiff --arg before=origin/main --arg fullImportanceLines=200
     * DiffReport.Args(before = "origin/main", fullImportanceLines = 200)
     * ```
     *
     * ## Example 5: the JSON alone, for a script that reads which roles a change touched
     * ```kt
     * import me.tbsten.katachi.diff.DiffReport
     *
     * // ./gradlew katachiDiff --arg before=origin/main --arg markdown=false --arg html=false --arg yaml=false
     * DiffReport.Args(before = "origin/main", markdown = false, html = false, yaml = false)
     * ```
     *
     * @constructor Takes the refs, the weights, the file limit, the importance scale and what to write where.
     */
    @Serializable
    public data class Args(
        /** The ref the change starts from. A branch that has moved on, such as `origin/main`, shows what it gained as deleted: use its merge-base to see only your change. Ignored when [pr][Args.pr] is set. */
        val before: String = "HEAD",
        /** The ref the change ends at; empty for the working tree. Ignored when [pr][Args.pr] is set. */
        val after: String = "",
        /** A pull request number or URL, resolved with `gh pr view`. Wins over [before][Args.before] and [after][Args.after]. */
        val pr: String = "",
        /**
         * `<qualified group or role name>=<number>` entries that scale the heat of what they name.
         *
         * The most specific entry applies: a role's own over its group's. A role no entry reaches
         * takes the [diffWeight] written in the definition, and weighs 1 when there is none
         * either. An entry here wins over any `diffWeight`, even one written on a more specific
         * name. Given on the command line, these replace the build script's
         * `katachi { processors { diff { weights } } }` as a whole.
         */
        val weights: List<String> = emptyList(),
        /** Whether to write the Markdown report. */
        val markdown: Boolean = true,
        /**
         * Where the Markdown summary goes, relative to the directory the processor was started in.
         *
         * The listing of the files in no role goes next to it, named after it: `diff-report.md` puts it
         * in `diff-report.files-in-no-role.md`.
         */
        val markdownOutputFile: String = DEFAULT_MARKDOWN_OUTPUT_FILE,
        /** Whether to write the HTML report. */
        val html: Boolean = true,
        /** Where the HTML report goes, relative to the directory the processor was started in. */
        val htmlOutputFile: String = DEFAULT_HTML_OUTPUT_FILE,
        /**
         * How many changed files the per-file listings show at most; 0 or less shows them all.
         *
         * Only the listings are cut: every group and role row, its heat, its line count and its
         * file count are still computed from all the changed files. The files kept are the ones
         * with the most diff lines after weighing, then by path, and the report says how many it
         * left out. The JSON and the YAML are not cut: a script reads them, so they hold every file.
         */
        val maxFiles: Int = DEFAULT_MAX_FILES,
        /**
         * The diff lines, after weighing, at which a row's importance is full.
         *
         * Every group, role and file is measured against this one number rather than against the
         * largest row of the change, so a change of a few lines stays pale however small the rest
         * of the change is. A row past it is shown as full. Must be 1 or more.
         */
        val fullImportanceLines: Int = DEFAULT_FULL_IMPORTANCE_LINES,
        /** Whether to write the report as JSON, for a script to read. */
        val json: Boolean = true,
        /** Where the JSON report goes, relative to the directory the processor was started in. */
        val jsonOutputFile: String = DEFAULT_JSON_OUTPUT_FILE,
        /** Whether to write the report as YAML: the same data as the JSON. */
        val yaml: Boolean = true,
        /** Where the YAML report goes, relative to the directory the processor was started in. */
        val yamlOutputFile: String = DEFAULT_YAML_OUTPUT_FILE,
    )
}
