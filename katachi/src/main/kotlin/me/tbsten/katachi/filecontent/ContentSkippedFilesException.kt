package me.tbsten.katachi.filecontent

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.KatachiDeclarationException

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
