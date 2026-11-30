package me.tbsten.katachi.test.docs

import java.io.File
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.processor.internal.KatachiEntryPoint
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/**
 * The documentation processor over a definition whose pages cannot be built: the root role named
 * README claims the path of the root page.
 */
internal object UnrenderableDocsEntryPoint : KatachiEntryPoint {
    override val architecture: Architecture = architecture { "README".role { } }
    override val processors: Map<String, Class<*>> = mapOf("docs" to GenerateDocumentation::class.java)
}

internal fun writeContextFor(
    architecture: Architecture,
    output: File,
    fileSystem: KatachiFileSystem = ForbiddenFileSystem,
) = FakeArchitectureProcessContext(
    architecture = architecture,
    args = GenerateDocumentation.Args(outputDir = output.path),
    fileSystem = fileSystem,
)

internal fun checkContextFor(
    architecture: Architecture,
    output: File,
    fileSystem: KatachiFileSystem = ForbiddenFileSystem,
) = FakeArchitectureProcessContext(
    architecture = architecture,
    args = GenerateDocumentation.Args(outputDir = output.path, mode = DocumentationMode.Check),
    fileSystem = fileSystem,
)
