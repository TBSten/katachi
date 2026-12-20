package buildsrc.convention

import java.io.File

/**
 * Adds a `description` and a `canonical` link to the `<head>` of the HTML pages Dokka wrote, which have neither.
 *
 * A page that already has a canonical link is left as it is, so running it twice changes nothing.
 */
object ApiDocsHead {
    private val title = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)

    /** Rewrites every page under [apiDocs] that has a `<head>`; [baseUrl] is where [apiDocs] is published. */
    fun apply(apiDocs: File, baseUrl: String, summary: String) {
        apiDocs.walkTopDown().filter { it.isFile && it.extension == "html" }.forEach { page ->
            val html = page.readText()
            val relative = page.relativeTo(apiDocs).invariantSeparatorsPath
            val rewritten = inject(html, canonicalUrl(baseUrl, relative), summary)
            if (rewritten != html) page.writeText(rewritten)
        }
    }

    /** The URL of `index.html` is its directory's, as the site links it. */
    fun canonicalUrl(baseUrl: String, relativePath: String): String =
        baseUrl.removeSuffix("/") + "/" + relativePath.removeSuffix("index.html")

    fun inject(html: String, canonicalUrl: String, summary: String): String {
        if ("rel=\"canonical\"" in html) return html
        val headEnd = html.indexOf("</head>")
        if (headEnd < 0) return html
        val pageName = title.find(html)?.groupValues?.get(1)?.trim().orEmpty()
        val description = escape(listOf(pageName, "katachi API reference", summary).filter { it.isNotEmpty() }.joinToString(". "))
        val tags = "    <meta name=\"description\" content=\"$description\">\n" +
            "    <link rel=\"canonical\" href=\"${escape(canonicalUrl)}\">\n"
        return html.substring(0, headEnd) + tags + html.substring(headEnd)
    }

    // The title is already HTML text, so only the quote that would end the attribute is added to.
    private fun escape(text: String) = text.replace("\"", "&quot;")
}
