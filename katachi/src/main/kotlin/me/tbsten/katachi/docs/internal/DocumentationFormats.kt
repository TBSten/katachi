package me.tbsten.katachi.docs.internal

import me.tbsten.katachi.docs.DocumentationFormat
import me.tbsten.katachi.processor.ArchitectureProcessContext

// `alreadyThere` answers which of the given pages the output directory holds. Asked only when the
// selection leaves pages out: a page that is there can still be linked to.
internal fun documentsOf(
    context: ArchitectureProcessContext<*>,
    format: DocumentationFormat,
    selection: DocumentSelection = DocumentSelection.Everything,
    alreadyThere: (Set<String>) -> Set<String> = { emptySet() },
): GeneratedDocuments = when (format) {
    DocumentationFormat.Markdown -> selectedDocuments(context, selection, alreadyThere)

    DocumentationFormat.Html -> {
        val markdown = selectedDocuments(context, selection) { produced ->
            val markdownPaths = produced.associateBy(::htmlPathOf)
            alreadyThere(markdownPaths.keys).mapNotNullTo(mutableSetOf()) { markdownPaths[it] }
        }
        GeneratedDocuments(
            pages = htmlDocuments(markdown.pages),
            produced = markdown.produced.mapTo(mutableSetOf(), ::htmlPathOf),
        )
    }

    DocumentationFormat.Json -> GeneratedDocuments(
        pages = mapOf(JSON_PATH to roleReferenceJson(referenceOf(context), selection)),
        produced = setOf(JSON_PATH),
    )
}

private fun selectedDocuments(
    context: ArchitectureProcessContext<*>,
    selection: DocumentSelection,
    alreadyThere: (Set<String>) -> Set<String>,
): GeneratedDocuments {
    val documents = selectedRoleReferenceDocuments(context, selection)
    if (selection.isEverything) return documents
    val reachable = documents.pages.keys + alreadyThere(documents.produced)
    return GeneratedDocuments(
        pages = documents.pages.mapValues { (path, content) -> withoutLinksToMissingPages(path, content, reachable) },
        produced = documents.produced,
    )
}

internal fun extensionOf(format: DocumentationFormat): String = when (format) {
    DocumentationFormat.Markdown -> PAGE_EXTENSION
    DocumentationFormat.Html -> HTML_EXTENSION
    DocumentationFormat.Json -> JSON_EXTENSION
}

private const val JSON_EXTENSION: String = ".json"
