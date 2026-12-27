package me.tbsten.katachi.docs

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * An entry of `only` names no group or role that has a page in the generated documentation.
 *
 * Usually a typo, or a group or role written with `documented = false`. Nothing is written.
 *
 * ## Example 1: what raises it
 * ```kt
 * import me.tbsten.katachi.docs.GenerateDocumentation
 * import me.tbsten.katachi.docs.KatachiUnknownDocumentationNameException
 * import me.tbsten.katachi.processor.process
 *
 * // ./gradlew katachiDocs --arg only=App.Featrue
 * val failure = projectArchitecture.process(
 *     GenerateDocumentation,
 *     GenerateDocumentation.Args(only = listOf("App.Featrue")),
 * ).exceptionOrNull() as? KatachiUnknownDocumentationNameException
 * println(failure?.knownNames.orEmpty())
 * ```
 *
 * @see GenerateDocumentation.Args.only
 */
@ExperimentalKatachiApi
public class KatachiUnknownDocumentationNameException internal constructor(
    /** The entry as given. */
    public val entry: String,
    /** Qualified names of every group and role that has a page, the names an entry may use. */
    public val knownNames: List<String>,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("No group or role with a documentation page is named \"$entry\", which was passed as `--arg only=`.")
        appendLine(
            "Each entry must be a qualified name, such as `App.Feature.Screen` for a role or `App.Feature` for a group, " +
                "or a group followed by `.**` for everything in it. One written with `documented = false` has no page.",
        )
        append("Known names: ${knownNames.joinToString(", ")}")
    },
)
