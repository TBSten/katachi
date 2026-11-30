package me.tbsten.katachi.template

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * A run gave no value for a capture its role's template needs.
 *
 * `capture("feature")` in a `layout { }` stands for a directory that the run names with
 * `--arg feature=...`. katachi does not pick one when the value is
 * missing, even if another place of the role names no capture.
 *
 * ## Example 1: catch a run that did not say which feature to generate into
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.dsl.template
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 * import me.tbsten.katachi.template.KatachiMissingTemplateCaptureException
 *
 * val arch = architecture {
 *     "feature".group {
 *         "ViewModel".role {
 *             layout {
 *                 "feature" / capture("feature") / "ViewModel.kt".file()
 *                     .template { "class ViewModel" }
 *             }
 *         }
 *     }
 * }
 * val thrown = shouldThrow<KatachiMissingTemplateCaptureException> {
 *     arch.process(GenerateCodeFromTemplate, GenerateCodeFromTemplate.Args(template = listOf("feature.ViewModel"))).getOrThrow()
 * }
 * thrown.names shouldBe listOf("feature")
 * ```
 *
 * @see GenerateCodeFromTemplate
 */
@ExperimentalKatachiApi
public class KatachiMissingTemplateCaptureException internal constructor(
    /** The role whose template needs the values, qualified. */
    public val role: String,
    /** The generated file name that could not be placed, or `null` when `captureValue(...)` read the capture. */
    public val fileName: String?,
    /** The capture names without a value, in declaration order. */
    public val names: List<String>,
    /** Each layout pattern that names a missing capture, written with `<name>` for each capture, to the names it holds. */
    public val missing: Map<String, List<String>>,
    /**
     * For each of [names][KatachiMissingTemplateCaptureException.names], where the layout declares
     * it.
     */
    public val captureDeclaredAt: Map<String, DeclarationSite>,
    /** For each missing capture, the values that pick an existing directory, sorted; empty when none could be listed. */
    public val existingValues: Map<String, List<String>>,
    internal val declaredWith: Map<String, String>,
    /**
     * Where the file declaration that could not be placed, or the `.template { }` that read the
     * capture, was written.
     */
    public val declaredAt: DeclarationSite,
    cause: Throwable? = null,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            """The run gave no value for capture ${names.joinToString(", ")}, which the template of """ +
                """role "$role" needs at $declaredAt.""",
        )
        appendLine("A capture is a level of the path the layout names, and each run chooses it with --arg:")
        for (name in names) {
            val pattern = missing.entries.firstOrNull { name in it.value }?.key
            append("  $name: ${declaredWith[name] ?: "capture(\"$name\")"}")
            captureDeclaredAt[name]?.let { append(" declared at $it") }
            pattern?.let { append(", in $it") }
            appendLine()
        }
        appendLine(
            "Without the value there is no directory to write into, and katachi does not pick one " +
                "-- not even another place of the role that names no capture.",
        )
        val existing = names.filter { existingValues[it].orEmpty().isNotEmpty() }
        if (existing.isNotEmpty()) {
            appendLine("Values that exist now:")
            for (name in existing) appendLine("  $name: ${existingValues.getValue(name).joinToString(", ")}")
        }
        append("Pass ")
        append(names.joinToString(" ") { "--arg $it=<$it>" })
        val example = names.mapNotNull { name -> existingValues[name]?.firstOrNull()?.let { "--arg $name=$it" } }
        if (example.size == names.size) append(", such as ${example.joinToString(" ")}")
        append(".")
    },
    cause = cause,
)
