package me.tbsten.katachi.template

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiCheckException
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.displayExistingPath
import me.tbsten.katachi.internal.fileUri

/**
 * A name katachi needs while it works is already taken by a file in the source tree.
 *
 * While a template runs, katachi writes through files ending in `.katachi-new` and
 * `.katachi-old`. A file of yours with such a name would be overwritten and removed, so the run
 * stops before writing anything. Move or rename the file.
 *
 * ## Example 1: stop rather than write over a file wearing a reserved suffix
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiReservedTemplatePathException
 *
 * val thrown = shouldThrow<KatachiReservedTemplatePathException> {
 *     projectArchitecture.process(
 *         GenerateCodeFromTemplate,
 *         GenerateCodeFromTemplate.Args(template = listOf("UseCase")),
 *     ).getOrThrow()
 * }
 * thrown.reserved.single() shouldBe "src/main/kotlin/GreetUseCase.kt.katachi-new"
 * ```
 *
 * @see OnExisting
 */
@ExperimentalKatachiApi
public class KatachiReservedTemplatePathException internal constructor(
    /** The taken paths, relative to the project root, sorted. */
    public val reserved: List<String>,
    /** The project root the paths are relative to, absolute. */
    public val projectRoot: String,
) : KatachiCheckException(
    message = buildString {
        val root = absolutePathOf(projectRoot)
        appendLine("${reserved.size} path(s) katachi writes through are already taken under ${fileUri(root)}:")
        for (path in reserved) appendLine("  ${displayExistingPath(root, path)}")
        appendLine(
            "The suffixes .katachi-new and .katachi-old are katachi's while a template runs: the " +
                "first holds a file before it is in place, the second holds the file it replaces " +
                "until the whole set has landed. Reusing one would write over these files and " +
                "then remove them.",
        )
        append(
            "Nothing was written. Move or delete these files, or rename them to something that " +
                "does not end in .katachi-new or .katachi-old.",
        )
    },
)

/**
 * A generated file resolved to somewhere outside the project, through a link in the source tree.
 *
 * A directory along the declared path is a symbolic link out of the project, so the file would land
 * where the definition does not describe. Nothing is written.
 * [resolved][KatachiTemplateEscapesProjectException.resolved] is where the file would actually go.
 *
 * ## Example 1: refuse to follow a link out of the project
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiTemplateEscapesProjectException
 *
 * val thrown = shouldThrow<KatachiTemplateEscapesProjectException> {
 *     projectArchitecture.process(
 *         GenerateCodeFromTemplate,
 *         GenerateCodeFromTemplate.Args(template = listOf("UseCase")),
 *     ).getOrThrow()
 * }
 * thrown.path shouldBe "src/main/kotlin/GreetUseCase.kt"
 * ```
 *
 * @see GenerateCodeFromTemplate
 */
@ExperimentalKatachiApi
public class KatachiTemplateEscapesProjectException internal constructor(
    /** The file's path as the layout declares it, relative to the project root. */
    public val path: String,
    /** The directory it actually resolves to, absolute and with every link followed. */
    public val resolved: String,
    /** The project root the path is relative to, absolute. */
    public val projectRoot: String,
) : KatachiCheckException(
    message = buildString {
        val root = absolutePathOf(projectRoot)
        appendLine("""The generated file "${displayExistingPath(root, path)}" does not land inside the project.""")
        appendLine("  project root: ${fileUri(root)}")
        appendLine("  resolves to:  ${fileUri(absolutePathOf(resolved))}")
        appendLine(
            "A directory on the way is a symbolic link out of the tree. Generation writes source " +
                "the user owns, and a file that lands where the definition does not describe is " +
                "one nothing will check afterwards.",
        )
        append(
            "Nothing was written. Point the link inside the project, or declare the layout so it " +
                "resolves where the file should go.",
        )
    },
)

/**
 * Something that is not a regular file is sitting where a generated file goes.
 *
 * Usually a directory. It is never replaced, even under [OnExisting.Overwrite]. Nothing is
 * written; move what is there, or change the layout.
 *
 * ## Example 1: refuse a target that is a directory
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiTemplateTargetNotAFileException
 *
 * val thrown = shouldThrow<KatachiTemplateTargetNotAFileException> {
 *     projectArchitecture.process(
 *         GenerateCodeFromTemplate,
 *         GenerateCodeFromTemplate.Args(template = listOf("UseCase")),
 *     ).getOrThrow()
 * }
 * thrown.blocked.single() shouldBe "useCase/GetUserUseCase.kt"
 * ```
 *
 * @see OnExisting
 */
@ExperimentalKatachiApi
public class KatachiTemplateTargetNotAFileException internal constructor(
    /** The paths taken by something other than a regular file, relative to the project root. */
    public val blocked: List<String>,
    /** The project root the paths are relative to, absolute. */
    public val projectRoot: String,
) : KatachiCheckException(
    message = buildString {
        val root = absolutePathOf(projectRoot)
        appendLine("${blocked.size} generated file(s) are blocked by a directory under ${fileUri(root)}:")
        for (path in blocked) appendLine("  ${displayExistingPath(root, path)}")
        appendLine(
            "onExisting decides what happens to a file that is already there, and the answer for " +
                "overwrite is that the old contents are put back if the run fails. A directory " +
                "holds files this run did not write and cannot account for, so it is never " +
                "replaced, whatever onExisting says.",
        )
        append(
            "Nothing was written. Move what is there, or declare a layout that puts the generated " +
                "file somewhere else.",
        )
    },
)
