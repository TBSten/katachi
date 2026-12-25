package me.tbsten.katachi.ide.internal

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri
import me.tbsten.katachi.internal.runProcessorCatching
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.template.TemplateList
import me.tbsten.katachi.template.internal.declaredTemplatesOf
import me.tbsten.katachi.template.internal.encodeTemplateDescriptionJson
import me.tbsten.katachi.template.internal.templateDescriptionJsonOf
import me.tbsten.katachi.template.internal.templateListLines
import me.tbsten.katachi.template.internal.templateSetSummaryOf
import me.tbsten.katachi.template.internal.templateSummaryOf
import me.tbsten.katachi.template.internal.writeFileAtomically

/**
 * Writes every template of a definition, with its detail, as JSON for the katachi IDE plugin.
 *
 * The IDE plugin runs it through the `katachiInternalTemplatesJson` task; there is no need to run
 * it by hand. To read the templates yourself, use [me.tbsten.katachi.template.DescribeTemplates].
 *
 * It reads only the declarations, so it walks no project files.
 *
 * ## What it answers
 *
 * A [TemplateList] of what was written. A file that cannot be written is a `failure` carrying
 * [KatachiTemplatesJsonIoException]. Nothing is thrown out of `process`.
 *
 * ## Example 1: write the JSON from code
 * ```kt
 * import me.tbsten.katachi.ide.internal.DescribeTemplatesJson
 * import me.tbsten.katachi.processor.process
 *
 * projectArchitecture.process(
 *     DescribeTemplatesJson,
 *     DescribeTemplatesJson.Args(output = "build/katachi/templateDescription.json"),
 * ).getOrThrow()
 * ```
 *
 * ## Example 2: from the command line, where the Gradle plugin passes `output` for you
 * ```sh
 * ./gradlew :architecture-test:katachiInternalTemplatesJson
 * ```
 *
 * @see DescribeTemplatesJson.Args
 * @see me.tbsten.katachi.template.DescribeTemplates
 */
@InternalKatachiApi
@OptIn(ExperimentalKatachiApi::class)
public object DescribeTemplatesJson : ArchitectureProcessor<DescribeTemplatesJson.Args, TemplateList> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<TemplateList> = runProcessorCatching {
        val output = context.args.output
        val table = declaredTemplatesOf(context.declaredEntries)
        val json = encodeTemplateDescriptionJson(templateDescriptionJsonOf(context, table))
        writeFileAtomically(output, json) { failure -> KatachiTemplatesJsonIoException(output = output, cause = failure) }
        val list = TemplateList(
            templates = table.map(::templateSummaryOf),
            templateSets = context.architecture.allTemplateSets.map { templateSetSummaryOf(it, table) },
        )
        templateListLines(list).forEach(context::log)
        context.log("Wrote ${fileUri(absolutePathOf(output))}")
        list
    }

    /**
     * Where [DescribeTemplatesJson] writes the JSON.
     *
     * ## Example 1: in code
     * ```kt
     * DescribeTemplatesJson.Args(output = "build/katachi/templateDescription.json")
     * ```
     *
     * ## Example 2: on the command line
     * ```sh
     * ./gradlew :architecture-test:katachiInternalTemplatesJson --arg output=build/templates.json
     * ```
     *
     * ## Example 3: as a default in `build.gradle.kts`
     * ```kts
     * katachi {
     *     processors {
     *         args("internalTemplatesJson") { arg("output", "build/templates.json") }
     *     }
     * }
     * ```
     *
     * A `--arg` of the same name wins over the build script.
     *
     * @constructor Takes the file to write.
     */
    @Serializable
    public data class Args(
        /**
         * The file to write, relative to the working directory (under Gradle, the module directory) or
         * absolute. The Gradle task passes it for you.
         */
        val output: String,
    )
}
