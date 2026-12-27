package me.tbsten.katachi.filecontent

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.KatachiDeclarationException

/**
 * A key or value pattern in a content block that katachi cannot read.
 *
 * Thrown while the block is declared, before any file is read, so a mistyped pattern stops the
 * definition instead of matching nothing.
 *
 * ## What a pattern is
 * The glob of a layout key and of a `ktFileContent { }` name
 * ([NamePattern][me.tbsten.katachi.dsl.NamePattern]): literal characters, `*` (any run), `?` (one
 * character), `[abc]` (one of a list) and `{a,b}` (one of a few alternatives). `\` before a
 * character takes it literally. An empty pattern is refused too.
 *
 * ## Example 1: an unclosed brace
 * ```kt
 * allow("{a,b") // throws KatachiContentPatternException
 * ```
 *
 * ## Example 2: a key that holds a brace, taken literally
 * ```kt
 * allow("\\{id\\}") // fine: the key `{id}`
 * ```
 *
 * ## Example 3: read what was wrong
 * ```kt
 * val failure = shouldThrow<KatachiContentPatternException> {
 *     architecture { "Config".role { layout { "app".jsonFile() }; jsonFileContent { allow("a{b") } } }
 * }
 * failure.pattern shouldBe "a{b"
 * failure.cause.shouldBeInstanceOf<KatachiGlobSyntaxException>()
 * ```
 *
 * @property pattern the pattern as written.
 * @property declaredAt the line that wrote it.
 */
@ExperimentalKatachiApi
public class KatachiContentPatternException internal constructor(
    public val pattern: String,
    public val declaredAt: DeclarationSite,
    cause: KatachiGlobSyntaxException,
) : KatachiDeclarationException(
    message = listOfNotNull(
        "The pattern \"$pattern\" at $declaredAt cannot be read.",
        problemOf(cause).takeIf { it.isNotBlank() },
        "Escape a literal *, ?, [, ], {, }, , or \\ with \\.",
    ).joinToString("\n"),
    cause = cause,
) {
    /** What is wrong with the pattern: the first line of what the glob said. */
    public val problem: String = problemOf(cause)
}

private fun problemOf(cause: KatachiGlobSyntaxException): String = cause.message?.lineSequence()?.firstOrNull().orEmpty()

/**
 * A line of a content block that means nothing as written.
 *
 * Thrown while the block is declared, before any file is read, the way `ktFileContent { }` refuses
 * a line it cannot make sense of.
 *
 * ## The lines that are refused
 * - A `oneOf()` with no value, which would allow nothing.
 * - A `{ }` that is written and left empty (`allow("name") { }`, `items { }`), which says nothing
 *   about the value.
 * - A line a block holds one of, written twice: `anythingElse`, `items { }`, `count(...)`, the
 *   top-level `array { }`.
 * - A `count(...)` with no bound, or one no number satisfies (`count(5..2)`, a negative minimum).
 * - What a format adds of its own, such as a Markdown heading level outside 1 to 6.
 *
 * ## Example 1: a `oneOf()` with nothing to choose from
 * ```kt
 * allow("mode") { oneOf() } // throws KatachiContentLineException
 * ```
 *
 * ## Example 2: a range no number is in
 * ```kt
 * allow("files") { array { count(5..2) } } // throws KatachiContentLineException
 * ```
 *
 * ## Example 3: read which line it was
 * ```kt
 * val failure = shouldThrow<KatachiContentLineException> {
 *     architecture { "Config".role { layout { "app".jsonFile() }; jsonFileContent { allow("mode") { oneOf() } } } }
 * }
 * failure.line shouldBe "oneOf()"
 * ```
 *
 * @property line the line as written.
 * @property problem what is wrong with it.
 * @property declaredAt the line that wrote it.
 */
@ExperimentalKatachiApi
public class KatachiContentLineException internal constructor(
    public val line: String,
    public val problem: String,
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("The line `$line` at $declaredAt cannot be read.")
        append(problem)
    },
)

/**
 * A content block that covers files, none of which is a file the block reads.
 *
 * A block reads the files of its role by the end of their name (`jsonFileContent { }` reads
 * `.json`) and skips the rest, the way `ktFileContent { }` reads `.kt` files. A block whose files
 * are all skipped would pass without looking at anything, so the check reports it instead.
 *
 * A block covering **no** files at all is a different thing and is not an error: that is a place
 * waiting to fill up.
 *
 * ## Example 1: a block for `.yaml` files over `.yml` files
 * ```kt
 * "Workflow".role {
 *     layout { ".github" / "workflows" / "*".ymlFile() }
 *     yamlFileContent { allow("*") } // reads .yaml only: the check reports this exception
 * }
 * ```
 *
 * ## Example 2: read it from the result of the check
 * ```kt
 * val cause = projectArchitecture.validate(fileSystem, FileConstraintCheck())
 *     .filterIsInstance<UncheckedFileConstraint>().single().cause
 *     .shouldBeInstanceOf<KatachiContentNoMatchingFilesException>()
 * cause.extensions shouldBe listOf(".yaml")
 * cause.given shouldBe 3
 * ```
 *
 * @property role the qualified name of the role whose layout the block was written in.
 * @property constraintName what the block is called in the report.
 * @property declaredAt the line that wrote the block.
 * @property format what the report calls the format, such as `YAML`.
 * @property extensions the endings of the file names the block reads.
 * @property alternatives the spellings that read the files this one skips; empty when there is none.
 * @property given how many files the block covered, none of which it reads.
 */
@ExperimentalKatachiApi
public class KatachiContentNoMatchingFilesException internal constructor(
    public val role: String,
    public val constraintName: String?,
    public val declaredAt: DeclarationSite,
    public val format: String,
    public val extensions: List<String>,
    public val alternatives: List<String>,
    public val given: Int,
) : KatachiDeclarationException(
    message = buildString {
        val named = constraintName?.let { "\"$it\"" } ?: "declared at $declaredAt"
        val endings = extensions.joinToString(" or ")
        appendLine(
            "Constraint $named of role \"$role\" covers $given ${if (given == 1) "file" else "files"}, " +
                "none of them a $endings file.",
        )
        appendLine(
            "It reads the $format files whose name ends in $endings and skips the rest, so it would " +
                "pass without looking at anything.",
        )
        if (alternatives.isNotEmpty()) {
            appendLine("To read the files it skips, write ${alternatives.joinToString(" or ") { "`$it`" }}.")
        }
        append("For a file named some other way, write a plain `fileConstraint { }` that reads the files itself.")
    },
)

/**
 * A content block whose role also covers files of the same format that nothing on the role reads.
 *
 * `yamlFileContent { }` reads `.yaml` and skips `.yml` (`ymlFileContent { }` is the other way round). A role that
 * lists both kinds of file under only one of them would pass the files it skips without looking at them, so the
 * check reports it instead.
 *
 * ## Example 1: `.yaml` and `.yml` under a block for `.yaml`
 * ```kt
 * "Config".role {
 *     layout { "a".yamlFile(); "b".ymlFile() }
 *     yamlFileContent { allow("name") } // b.yml is not read: the check reports this exception
 * }
 * ```
 *
 * ## Example 2: read it from the result of the check
 * ```kt
 * val cause = projectArchitecture.validate(fileSystem, FileConstraintCheck())
 *     .filterIsInstance<UncheckedFileConstraint>().single().cause
 *     .shouldBeInstanceOf<KatachiContentSkippedFilesException>()
 * cause.skipped shouldBe listOf("b.yml")
 * ```
 *
 * @property role the qualified name of the role whose layout the block was written in.
 * @property constraintName what the block is called in the report.
 * @property declaredAt the line that wrote the block.
 * @property format what the report calls the format, such as `YAML`.
 * @property extensions the endings of the file names the block reads.
 * @property skippedExtensions the endings of the file names of the format that it does not read.
 * @property alternatives the spellings that read the files this one skips.
 * @property skipped the files of the role that nothing reads.
 */
@ExperimentalKatachiApi
public class KatachiContentSkippedFilesException internal constructor(
    public val role: String,
    public val constraintName: String?,
    public val declaredAt: DeclarationSite,
    public val format: String,
    public val extensions: List<String>,
    public val skippedExtensions: List<String>,
    public val alternatives: List<String>,
    public val skipped: List<String>,
) : KatachiDeclarationException(
    message = buildString {
        val named = constraintName?.let { "\"$it\"" } ?: "declared at $declaredAt"
        val endings = skippedExtensions.joinToString(" or ")
        appendLine(
            "Constraint $named of role \"$role\" reads ${extensions.joinToString(" or ")} files only, " +
                "but the role also covers ${skipped.size} $endings ${if (skipped.size == 1) "file" else "files"}: " +
                skipped.take(SKIPPED_SHOWN).joinToString(", ") +
                if (skipped.size > SKIPPED_SHOWN) ", ..." else "",
        )
        appendLine("Nothing on the role reads them, so they would pass without being looked at.")
        append(
            if (alternatives.isNotEmpty()) {
                "Write ${alternatives.joinToString(" or ") { "`$it`" }} to read them."
            } else {
                "Write a block for them as well."
            },
        )
    },
)

private const val SKIPPED_SHOWN: Int = 3
