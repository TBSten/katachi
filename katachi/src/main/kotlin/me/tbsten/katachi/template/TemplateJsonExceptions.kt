package me.tbsten.katachi.template

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * `--arg template=` named more than one template while describing (rather than generating).
 *
 * `katachiTemplates --arg template=` explains one template at a time. Pass one specifier, or none
 * to list every template.
 *
 * ## Example 1: catch a describe run given two templates
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.DescribeTemplates
 * import me.tbsten.katachi.template.KatachiMultipleTemplatesToDescribeException
 *
 * shouldThrow<KatachiMultipleTemplatesToDescribeException> {
 *     projectArchitecture.process(
 *         DescribeTemplates,
 *         DescribeTemplates.Args(template = "data.Repository.repository,data.Repository.repositoryImpl"),
 *     ).getOrThrow()
 * }
 * ```
 *
 * @see DescribeTemplates
 */
@ExperimentalKatachiApi
public class KatachiMultipleTemplatesToDescribeException internal constructor(
    /** The value `--arg template=` carried, as written. */
    public val template: String,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("""--arg template=$template names more than one template.""")
        appendLine(
            "katachiTemplates explains one template at a time -- its parameters, its captures, " +
                "the file it produces -- and a run of it says nothing about generating a set the " +
                "way katachiTemplate does.",
        )
        append("Pass one specifier, or drop --arg template= to list every template instead.")
    },
)
