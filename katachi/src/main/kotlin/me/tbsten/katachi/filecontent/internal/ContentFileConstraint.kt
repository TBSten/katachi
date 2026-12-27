package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintAllowedList
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintReason
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.internal.KindedFileConstraint
import me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException
import me.tbsten.katachi.filecontent.KatachiContentSkippedFilesException

/**
 * A `fileConstraint { }` that parses the files of [format] with [parse] and holds each to [shape].
 *
 * A file the parser rejects is one failure, with the line the parser gave up at. A covered file
 * whose name does not end in one of the format's extensions is skipped.
 *
 * ## Example 1: the constraint behind a format's entry point
 * ```kt
 * val json = ContentFormat(name = "JSON", extensions = listOf(".json"))
 * val constraint = contentFileConstraint(json, buildContentShape(block)) { text -> parseJson(text) }
 * ```
 *
 * @throws me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException (from the check) when
 *   the constraint covers files and none of them is one the format reads.
 */
@InternalKatachiApi
public fun contentFileConstraint(format: ContentFormat, shape: ContentShape, parse: (String) -> ContentParseResult): FileConstraint =
    contentFileConstraint(format, parse) { _ -> { root -> checkContent(root, shape) } }

/**
 * A `fileConstraint { }` that parses the files of [format] with [parse] and holds each tree to
 * what [checker] makes of the run.
 *
 * [checker] is called once per run with the subject, so what is costly to get (a schema read from a
 * URL) is got once however many files are covered; the function it returns is called for each file.
 *
 * ## Example 1: the constraint behind a schema check
 * ```kt
 * val constraint = contentFileConstraint(json, ::parseJson) { subject -> schemaChecker(source.load(subject)) }
 * ```
 *
 * @throws me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException (from the check) when
 *   the constraint covers files and none of them is one the format reads.
 */
@InternalKatachiApi
public fun contentFileConstraint(
    format: ContentFormat,
    parse: (String) -> ContentParseResult,
    checker: (FileConstraintSubject) -> (ContentNode) -> List<ContentViolation>,
): FileConstraint = FormatFileConstraint(format) { subject ->
    val files = filesOfFormat(subject, format)
    val check = checker(subject)
    files.flatMap { file -> failuresOf(format.name, check, parse, subject, file) }
}

// A constraint that knows which format it reads, so that another block on the same role can tell whether a file
// this block skips is read by it (a `ymlFileContent { }` next to a `yamlFileContent { }`).
internal class FormatFileConstraint(
    val format: ContentFormat,
    private val body: (FileConstraintSubject) -> List<FileConstraintFailure>,
) : FileConstraint {
    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = body(subject)
}

/**
 * The files [subject] covers that [format] reads: those whose name ends in one of its extensions.
 *
 * For a format whose parser gives its own tree (XML, Markdown), which writes its `FileConstraint`
 * by hand. The two [contentFileConstraint] call it for the formats that share [ContentNode].
 *
 * ## Example 1: read only the `.xml` files of a role
 * ```kt
 * val xml = ContentFormat(name = "XML", extensions = listOf(".xml"))
 * val constraint = FileConstraint { subject ->
 *     filesOfFormat(subject, xml).flatMap { file -> failuresOf(file, subject.textOf(file)) }
 * }
 * ```
 *
 * @throws me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException when [subject] covers
 *   files and none of them is one [format] reads. A subject that covers no file gives an empty list.
 */
@InternalKatachiApi
public fun filesOfFormat(subject: FileConstraintSubject, format: ContentFormat): List<String> {
    val files = subject.files.filter { file -> format.extensions.any { file.endsWith(it) } }
    // Covered files and none this format reads: the block would pass without looking at anything, so it is said out
    // loud. Nothing covered at all is a place that has not filled up yet, and says nothing.
    if (files.isEmpty() && subject.files.isNotEmpty()) {
        throw KatachiContentNoMatchingFilesException(
            role = subject.role.qualifiedName,
            constraintName = subject.name,
            declaredAt = subject.declaredAt,
            format = format.name,
            extensions = format.extensions,
            alternatives = format.alternatives,
            given = subject.files.size,
        )
    }
    throwWhenSkippedFilesAreUnread(subject, format)
    return files
}

// A role covering `.yml` files, under a block that reads `.yaml` only, and no other block of the role reading them:
// those files would pass every check without being looked at, which is the failure `filesOfFormat` exists to refuse.
private fun throwWhenSkippedFilesAreUnread(subject: FileConstraintSubject, format: ContentFormat) {
    if (format.skippedExtensions.isEmpty()) return
    val skipped = subject.files.filter { file -> format.skippedExtensions.any { file.endsWith(it) } }
    if (skipped.isEmpty()) return
    val readByAnother = subject.role.fileConstraints.any { declaration ->
        val reads = ((declaration.check as? me.tbsten.katachi.dsl.internal.KindedFileConstraint)?.inner as? FormatFileConstraint)?.format
        reads != null && skipped.all { file -> reads.extensions.any { file.endsWith(it) } }
    }
    if (readByAnother) return
    throw KatachiContentSkippedFilesException(
        role = subject.role.qualifiedName,
        constraintName = subject.name,
        declaredAt = subject.declaredAt,
        format = format.name,
        extensions = format.extensions,
        skippedExtensions = format.skippedExtensions,
        alternatives = format.alternatives,
        skipped = skipped,
    )
}

/**
 * Declares [constraint] the way every `<format>FileContent { }` does.
 *
 * An unnamed block is named after [kind]; a named one is `<name> (<kind>)`, so a role's several
 * constraints can be told apart and the reader still sees what kind of check each is. [kind] is also
 * what the definition JSON gives as the constraint's backend, and [spelling] is how a message
 * writes the block (two unnamed `jsonFileContent { }` on one role are refused as two
 * `jsonFileContent { }`, not as two `fileConstraint { }`).
 *
 * ## Example 1: declare the unnamed and the named form of a block
 * ```kt
 * declareContentFileConstraint(scope, "jsonFileContent", null, DeclarationSite.capture(), constraint)
 * declareContentFileConstraint(scope, "jsonFileContent", "the shape of a config", DeclarationSite.capture(), constraint)
 * ```
 *
 * ## Example 2: a block that is not written with braces
 * ```kt
 * declareContentFileConstraint(scope, "jsonFileSchema", null, DeclarationSite.capture(), constraint, spelling = "jsonFileSchema(...)")
 * ```
 */
@InternalKatachiApi
public fun declareContentFileConstraint(
    scope: FileConstraintScope,
    kind: String,
    name: String?,
    declaredAt: DeclarationSite,
    constraint: FileConstraint,
    spelling: String = "$kind { }",
) {
    val shown = when {
        name == null -> kind
        isRefusedName(name) -> name
        else -> "$name ($kind)"
    }
    scope.fileConstraint(name = shown, declaredAt = declaredAt, check = KindedFileConstraint(kind, spelling, constraint))
}

/**
 * Turns the violations found in one file into the failures a report prints.
 *
 * ## Example 1: report what a schema check found
 * ```kt
 * val failures = failuresOfViolations("config/app.json", violations)
 * ```
 */
@InternalKatachiApi
public fun failuresOfViolations(file: String, violations: List<ContentViolation>): List<FileConstraintFailure> =
    violations.map {
        FileConstraintFailure(
            file = file,
            declaration = it.path,
            line = it.location.line,
            reasons = it.reasons.map { (label, text) -> FileConstraintReason(label, text) },
            allowed = it.allowed?.let { (heading, entries) -> FileConstraintAllowedList(heading, entries) },
            howToFix = it.howToFix,
            ruleDeclaredAt = it.declaredAt,
        )
    }

private fun failuresOf(
    format: String,
    check: (ContentNode) -> List<ContentViolation>,
    parse: (String) -> ContentParseResult,
    subject: FileConstraintSubject,
    file: String,
): List<FileConstraintFailure> = when (val parsed = parse(subject.textOf(file))) {
    is ContentParseResult.Parsed -> failuresOfViolations(file, check(parsed.root))
    is ContentParseResult.Invalid -> listOf(
        FileConstraintFailure(
            file = file,
            line = parsed.location?.line,
            reasons = listOf((parsed.label ?: syntaxErrorLabel(format, parsed.location?.line)) to parsed.message),
            howToFix = listOf(parsed.howToFix ?: "Fix the syntax of the file; nothing else can be checked until it parses"),
        ),
    )
}

/**
 * The label of the reason a file that does not parse is reported with: `Invalid JSON (line 3)`.
 *
 * The failure of a whole file has no declaration to hang `line` on, so the line goes into the label,
 * or a broken file of a few hundred lines would have to be searched by hand.
 *
 * ## Example 1: where the parser gave up
 * ```kt
 * syntaxErrorLabel("JSON", 3) // "Invalid JSON (line 3)"
 * ```
 *
 * ## Example 2: a parser that cannot say where
 * ```kt
 * syntaxErrorLabel("YAML", null) // "Invalid YAML"
 * ```
 */
@InternalKatachiApi
public fun syntaxErrorLabel(format: String, line: Int?): String =
    if (line == null) "Invalid $format" else "Invalid $format (line $line)"

private fun isRefusedName(name: String): Boolean = me.tbsten.katachi.dsl.internal.isRefusedFileConstraintName(name)
