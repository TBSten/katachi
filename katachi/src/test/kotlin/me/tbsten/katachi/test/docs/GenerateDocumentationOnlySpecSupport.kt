package me.tbsten.katachi.test.docs

import java.io.File
import me.tbsten.katachi.docs.DocumentationFormat
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Eleven pages: nested groups, a group beside them, and a role in no group. */
internal val selectionArchitecture: Architecture = architecture {
    "App".group {
        "Feature".group {
            "Screen".role { }
            "ViewModel".role { }
            "parts".group { "Button".role { } }
        }
        "Theme".role { }
    }
    "Domain".group { "UseCase".role { } }
    "Entry".role { }
}

/** Runs the documentation of this definition into [output] with `only` set to [only], and answers its log. */
internal fun Architecture.runDocs(
    output: File,
    vararg only: String,
    format: DocumentationFormat = DocumentationFormat.Markdown,
    mode: DocumentationMode = DocumentationMode.Write,
): List<String> {
    val context = FakeArchitectureProcessContext(
        architecture = this,
        args = GenerateDocumentation.Args(
            outputDir = output.path,
            mode = mode,
            format = format,
            only = only.toList(),
        ),
        fileSystem = ForbiddenFileSystem,
    )
    GenerateDocumentation.process(context).getOrThrow()
    return context.logs
}
