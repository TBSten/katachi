package me.tbsten.katachi.docs

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.docs.internal.DocumentSelection
import me.tbsten.katachi.docs.internal.compareDocuments
import me.tbsten.katachi.docs.internal.documentsOf
import me.tbsten.katachi.docs.internal.extensionOf
import me.tbsten.katachi.docs.internal.outputRootOf
import me.tbsten.katachi.docs.internal.pagesAlreadyIn
import me.tbsten.katachi.docs.internal.writeDocuments
import me.tbsten.katachi.internal.absolutePathOf
import me.tbsten.katachi.internal.fileUri
import me.tbsten.katachi.internal.runProcessorCatching
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor

/**
 * Writes the role reference of a definition to disk, as Markdown pages, HTML pages or one JSON file.
 *
 * Registered under the key `docs`, so a module that applies the Gradle plugin can run
 * `./gradlew katachiDocs` without registering anything.
 *
 * ## What it does and does not touch
 *
 * It reads the declarations and nothing else. File constraints are never run, no file of the
 * project is opened, and a repository full of violations still generates: documentation says
 * what the rules *are*.
 *
 * The one exception is a constraint that describes itself on its role's page
 * (`FileConstraint.documentSection`) with an example file, for a role that names no
 * `example(...)`: finding that file lists the project's files once. A project that cannot be
 * listed gives a stand-in example instead of a failure. Because of it, the Gradle plugin runs
 * `katachiDocs` every time instead of calling it up to date.
 *
 * ## What it answers
 *
 * `success` when the pages were written, or when [DocumentationMode.Check] found them up to date.
 * A stale directory under [DocumentationMode.Check] is a `failure` carrying
 * [KatachiStaleDocumentationException]. So is everything that stopped it from answering -- a
 * definition it cannot render, a file it cannot read or write: nothing is thrown out of
 * `process`.
 *
 * ## Example 1: generate into the default directory from code
 * ```kt
 * import me.tbsten.katachi.docs.GenerateDocumentation
 * import me.tbsten.katachi.processor.process
 *
 * projectArchitecture.process(GenerateDocumentation, GenerateDocumentation.Args()).getOrThrow()
 * ```
 *
 * ## Example 2: fail a test when the committed documentation is out of date
 * ```kt
 * import me.tbsten.katachi.docs.DocumentationMode
 * import me.tbsten.katachi.docs.GenerateDocumentation
 * import me.tbsten.katachi.processor.process
 *
 * class DocumentationSpec : FreeSpec({
 *     "docs/architecture が最新である" {
 *         projectArchitecture.process(
 *             GenerateDocumentation,
 *             GenerateDocumentation.Args(
 *                 outputDir = "docs/architecture",
 *                 mode = DocumentationMode.Check,
 *             ),
 *         ).getOrThrow()
 *     }
 * })
 * ```
 *
 * ## Example 3: run it from the command line
 * ```sh
 * # No registration needed: the Gradle plugin registers it under `docs`.
 * ./gradlew :architecture-test:katachiDocs
 *
 * # Compare instead of writing, and fail when the pages on disk are out of date.
 * ./gradlew :architecture-test:katachiDocs --arg mode=check
 *
 * # Only a group with everything in it, and one more role. Quoted, or the shell reads the `**`.
 * ./gradlew :architecture-test:katachiDocs --arg 'only=App.Feature.**,Domain.UseCase'
 * ```
 *
 * ## Example 4: write HTML pages, or one JSON file for a tool to read
 * ```sh
 * ./gradlew :architecture-test:katachiDocs --arg format=html
 * ./gradlew :architecture-test:katachiDocs --arg format=json
 * ```
 *
 * @see Args
 * @see DocumentationMode
 * @see DocumentationFormat
 * @see KatachiStaleDocumentationException
 * @see KatachiEmptyDocumentationOutputDirException
 * @see KatachiUnknownDocumentationNameException
 */
@ExperimentalKatachiApi
public object GenerateDocumentation : ArchitectureProcessor<GenerateDocumentation.Args, Unit> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<Unit> =
        runProcessorCatching {
            val outputDir = context.args.outputDir
            if (outputDir.isEmpty()) throw KatachiEmptyDocumentationOutputDirException()
            val format = context.args.format
            val extension = extensionOf(format)
            val selection = DocumentSelection.of(context.args.only, context.architecture)
            val documents = documentsOf(context, format, selection) { produced ->
                pagesAlreadyIn(outputRootOf(outputDir), produced, extension)
            }
            val outputRoot = outputRootOf(outputDir)
            val outputUri = fileUri(absolutePathOf(outputDir))
            when (context.args.mode) {
                DocumentationMode.Write -> {
                    context.log("Writing ${documents.describeCount()} pages to $outputUri")
                    writeDocuments(outputRoot, documents.pages, extension, documents.produced) { message -> context.log(message) }
                }

                DocumentationMode.Check -> {
                    context.log("Comparing ${documents.describeCount()} pages against $outputUri")
                    compareDocuments(outputRoot, documents.pages, extension, documents.produced).throwIfStale(outputDir)
                    context.log("$outputUri is up to date.")
                }
            }
        }

    /**
     * Where the pages go, whether they are written at all, what they are written as, and which ones.
     *
     * The same values can be given three ways: from code, as `--arg` on the command line, or
     * as the module's default in the Gradle plugin's `docs { }` block. A `--arg` wins over the
     * block, so one run can differ without the build file being touched.
     *
     * ## Example 1: from code
     * ```kt
     * import me.tbsten.katachi.docs.DocumentationMode
     * import me.tbsten.katachi.docs.GenerateDocumentation
     *
     * GenerateDocumentation.Args(outputDir = "docs/architecture", mode = DocumentationMode.Check)
     * ```
     *
     * ## Example 2: from the command line
     * ```sh
     * ./gradlew :architecture-test:katachiDocs \
     *     --arg outputDir=docs/architecture --arg mode=check --arg format=html
     * ```
     *
     * ## Example 3: as the module's default
     * ```kts
     * // architecture-test/build.gradle.kts
     * import me.tbsten.katachi.gradle.KatachiDocsMode
     *
     * katachi {
     *     processors {
     *         docs {
     *             outputDir = layout.projectDirectory.dir("docs/architecture")
     *             mode = KatachiDocsMode.CHECK
     *         }
     *     }
     * }
     * ```
     *
     * @constructor Takes where the pages go, whether and how they are written, and which ones.
     */
    @Serializable
    public data class Args(
        /**
         * Where the pages go, relative to the directory the processor was started in -- under
         * Gradle, the directory of the module the task belongs to.
         *
         * The default is below `build/`, which keeps the output out of `gitTracked()` and so out
         * of the check: a generated page does not have to be declared in a `layout { }` to stop
         * being an unexpected file. An empty value fails the run with
         * [KatachiEmptyDocumentationOutputDirException] before anything is written.
         */
        val outputDir: String = DEFAULT_OUTPUT_DIR,
        /** Whether to write the pages or to compare them against what is already there. */
        val mode: DocumentationMode = DocumentationMode.Write,
        /** What the output is written as. See [DocumentationFormat]. */
        val format: DocumentationFormat = DocumentationFormat.Markdown,
        /**
         * The groups and roles to write the pages of, by qualified name. Empty, the default, writes
         * every page. Several entries add up; `--arg only=` separates them with commas.
         *
         * | entry | what is written |
         * |---|---|
         * | `App.Feature.Screen` | the page of that role |
         * | `App.Feature` | the page of that group, without the pages of what is in it |
         * | `App.Feature.**` | the page of that group and of everything in it, nested groups included |
         *
         * An entry that no page answers to fails the run with [KatachiUnknownDocumentationNameException].
         * The pages left out are neither written nor removed, so a run can refresh some pages of a
         * directory that holds all of them. A link to a page that is not in the directory either
         * becomes plain text. The top page has no name, so it is always left out.
         */
        val only: List<String> = emptyList(),
    )
}

private const val DEFAULT_OUTPUT_DIR: String = "build/katachi/docs"
