package me.tbsten.katachi.docs.internal

import me.tbsten.katachi.docs.DocumentationFormat
import me.tbsten.katachi.processor.ArchitectureProcessContext

internal fun documentsOf(
    context: ArchitectureProcessContext<*>,
    format: DocumentationFormat,
): Map<String, String> = when (format) {
    DocumentationFormat.Markdown -> roleReferenceDocuments(context)
    DocumentationFormat.Html -> htmlDocuments(roleReferenceDocuments(context))
    DocumentationFormat.Json -> mapOf(JSON_PATH to roleReferenceJson(referenceOf(context)))
}

internal fun extensionOf(format: DocumentationFormat): String = when (format) {
    DocumentationFormat.Markdown -> PAGE_EXTENSION
    DocumentationFormat.Html -> HTML_EXTENSION
    DocumentationFormat.Json -> JSON_EXTENSION
}

private const val JSON_EXTENSION: String = ".json"
