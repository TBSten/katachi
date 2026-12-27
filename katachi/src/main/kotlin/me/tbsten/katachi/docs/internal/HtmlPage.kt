package me.tbsten.katachi.docs.internal

// Each Markdown page becomes the page of the same name with `.html`, in the same directory, so the
// links between pages (already checked as Markdown) keep leading where they led.
internal fun htmlDocuments(markdownPages: Map<String, String>): Map<String, String> =
    markdownPages.entries.associate { (path, markdown) ->
        htmlPathOf(path) to htmlPageOf(markdown)
    }

internal fun htmlPathOf(markdownPath: String): String = markdownPath.removeSuffix(PAGE_EXTENSION) + HTML_EXTENSION

private fun htmlPageOf(markdown: String): String {
    val title = headingTitles(markdown).firstOrNull()?.let { inlineHtml(it).replace(TAG, "") }.orEmpty()
    return buildString {
        append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
        append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
        append("<title>").append(title).append("</title>\n")
        append("<style>\n").append(STYLE).append("</style>\n</head>\n<body>\n<main>\n")
        append(HtmlBlocks(markdown.lines(), HeadingSlugger()).render())
        append("</main>\n</body>\n</html>\n")
    }
}

private val TAG: Regex = Regex("<[^>]+>")

private val STYLE: String = """
    :root { color-scheme: light dark; }
    body { margin: 0; font: 16px/1.6 system-ui, sans-serif; }
    main { max-width: 56rem; margin: 0 auto; padding: 1.5rem 1rem 4rem; }
    h1, h2, h3, h4, h5, h6 { line-height: 1.3; }
    a { color: #0969da; }
    code { font: 0.9em ui-monospace, monospace; background: rgba(128, 128, 128, 0.18); padding: 0.1em 0.3em; border-radius: 4px; }
    pre { overflow-x: auto; padding: 0.75rem 1rem; background: rgba(128, 128, 128, 0.14); border-radius: 6px; }
    pre code { background: none; padding: 0; }
    table { border-collapse: collapse; display: block; overflow-x: auto; }
    th, td { border: 1px solid rgba(128, 128, 128, 0.5); padding: 0.3rem 0.6rem; text-align: left; vertical-align: top; }
    blockquote { margin-left: 0; padding-left: 1rem; border-left: 4px solid rgba(128, 128, 128, 0.5); }
    @media (prefers-color-scheme: dark) { a { color: #58a6ff; } }
""".trimIndent() + "\n"
