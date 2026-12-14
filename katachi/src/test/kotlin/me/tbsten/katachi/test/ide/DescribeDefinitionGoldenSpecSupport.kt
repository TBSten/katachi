package me.tbsten.katachi.test.ide

import java.io.File
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.ide.internal.DefinitionJson
import me.tbsten.katachi.ide.internal.DefinitionJsonOptions
import me.tbsten.katachi.ide.internal.DescribeDefinition
import me.tbsten.katachi.ide.internal.definitionJsonOf
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.processor.internal.projectWalk
import me.tbsten.katachi.template.internal.templateDescriptionOf
import me.tbsten.katachi.test.template.withTempProject

/*
 * Turns a definition into the JSON `DescribeDefinitionSpec` compares, and compares it with the
 * golden files under `definition/golden`.
 */

/** What [DescribeDefinition] writes for [this] over [fileSystem], `generatedAt` and `katachiVersion` masked. */
internal fun Architecture.definitionJsonText(
    fileSystem: KatachiFileSystem,
    args: (String) -> DescribeDefinition.Args = { output -> DescribeDefinition.Args(output = output) },
): String = withTempProject { root ->
    val output = File(root, "definition.json")
    val context = FakeArchitectureProcessContext(this, args(output.path), fileSystem)
    DescribeDefinition.process(context).getOrThrow()
    maskVolatile(output.readText())
}

/**
 * The JSON's two values that change from run to run, replaced by fixed ones. They are values of the real shape (an ISO-8601
 * instant, a version), not placeholders: the IDE plugin reads these files and a reader may not accept a time that is not one.
 */
internal fun maskVolatile(json: String): String = json
    .replace(Regex(""""generatedAt": "[^"]*""""), """"generatedAt": "$FIXED_GENERATED_AT"""")
    .replace(Regex(""""katachiVersion": "[^"]*""""), """"katachiVersion": "$FIXED_KATACHI_VERSION"""")

private const val FIXED_GENERATED_AT: String = "2026-10-04T00:30:12Z"
private const val FIXED_KATACHI_VERSION: String = "0.3.0"

/** The definition as the JSON's own types, for a spec that asserts on one part of it. */
internal fun Architecture.definitionOf(
    fileSystem: KatachiFileSystem,
    maxMatchedFiles: Int = 200,
    explainDeclarations: Boolean = true,
    maxExplainedFiles: Int = 2000,
): DefinitionJson {
    val context = FakeArchitectureProcessContext(this, DescribeDefinition.Args(output = "unused.json"), fileSystem)
    val described = templateDescriptionOf(context)
    return definitionJsonOf(
        walk = context.projectWalk,
        templates = described.json,
        previewFailures = me.tbsten.katachi.ide.internal.TemplatePreviewFailures(described.templateFailures, described.templateSetFailures),
        options = DefinitionJsonOptions(
            maxMatchedFiles = maxMatchedFiles,
            explainDeclarations = explainDeclarations,
            maxExplainedFiles = maxExplainedFiles,
            katachiVersion = "0.0.0-test",
            generatedAt = "2026-10-05T00:00:00Z",
        ),
    )
}

/** The golden directory, found from wherever the test happens to be run. */
private fun definitionGoldenDirectory(): File {
    val fromModule = File("src/test/resources/definition/golden")
    return if (fromModule.isDirectory) fromModule else File("katachi/src/test/resources/definition/golden")
}

/** Compares [actual] with the golden [name], or rewrites it under `-Dkatachi.golden.update=true`. */
internal fun checkDefinitionGolden(name: String, actual: String) {
    val file = definitionGoldenDirectory().resolve(name)
    if (System.getProperty("katachi.golden.update").equals("true", ignoreCase = true)) {
        file.parentFile.mkdirs()
        file.writeText(actual, Charsets.UTF_8)
        return
    }
    val expected = file.takeIf { it.isFile }?.readText(Charsets.UTF_8)
        ?: throw AssertionError("No golden at ${file.path}. Run `./gradlew :katachi:test -Dkatachi.golden.update=true` once to write it.")
    if (expected != actual) {
        throw AssertionError(
            "The definition JSON differs from golden ${file.path}. Re-run with -Dkatachi.golden.update=true if the change is intended.\n" +
                "--- expected\n$expected\n--- actual\n$actual",
        )
    }
}
