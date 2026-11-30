package me.tbsten.katachi.template

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * The output format of [DescribeTemplates]: printed text only, or JSON written to a file as well.
 *
 * The JSON form is what the katachi IDE plugin reads; the Gradle plugin runs it for the IDE, so
 * there is no need to pass it by hand. With `Json`, a missing `output` fails with
 * [KatachiTemplateJsonOutputMissingException], a `template` given too with
 * [KatachiTemplateJsonWithTemplateException], and a file that cannot be written with
 * [KatachiTemplateJsonIoException].
 *
 * ## Example 1: write the JSON
 * ```kt
 * DescribeTemplates.Args(
 *     format = DescribeTemplatesFormat.Json,
 *     output = "build/katachi/templateDescription.json",
 * )
 * ```
 *
 * @see DescribeTemplates
 */
@ExperimentalKatachiApi
@Serializable
public enum class DescribeTemplatesFormat {
    /** Print the list or the detail, and write nothing. */
    @SerialName("text")
    Text,

    /**
     * Print the list, and write every template with its detail as JSON to `output`. Refuses a
     * `template`, since the JSON always holds every template.
     */
    @SerialName("json")
    Json,
}
