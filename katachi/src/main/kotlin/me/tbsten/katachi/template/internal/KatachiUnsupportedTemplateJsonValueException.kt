package me.tbsten.katachi.template.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.KatachiInternalException

/**
 * The JSON form of the template list met a value it has no way to write, which is a bug in katachi.
 *
 * Nothing in a definition can cause this. Please report it at
 * https://github.com/TBSten/katachi/issues with [kind][KatachiUnsupportedTemplateJsonValueException.kind].
 *
 * ## Example 1: report it rather than treating it as a failed run
 * ```kt
 * try {
 *     projectArchitecture.process(
 *         DescribeTemplatesJson,
 *         DescribeTemplatesJson.Args(output = "out.json"),
 *     ).getOrThrow()
 * } catch (bug: KatachiUnsupportedTemplateJsonValueException) {
 *     println("Please report this at https://github.com/TBSten/katachi/issues: ${bug.kind}")
 * }
 * ```
 *
 * @see me.tbsten.katachi.ide.internal.DescribeTemplatesJson
 */
@InternalKatachiApi
public class KatachiUnsupportedTemplateJsonValueException internal constructor(
    /** What could not be written: a serial kind such as `MAP`, or a type such as `Double`. */
    public val kind: String,
) : KatachiInternalException(
    message = """
        The JSON form of the template list met $kind, which it has no way to write.
        Every value of katachi's template descriptions is one it supports, so a definition cannot
        cause this. This is a bug in katachi. Please report it at https://github.com/TBSten/katachi/issues.
    """.trimIndent(),
)
