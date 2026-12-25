@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.refuseLine
import me.tbsten.katachi.markdown.internal.HEADING_LEVELS_PROBLEM
import me.tbsten.katachi.markdown.internal.HeadingLine
import me.tbsten.katachi.markdown.internal.SectionShape
import me.tbsten.katachi.markdown.internal.markdownPattern

internal class MarkdownSectionScopeImpl(private val declaredAt: DeclarationSite) : MarkdownSectionScope {
    private val headings = mutableListOf<HeadingLine>()
    private var open = false

    override fun allowHeading(level: Int, text: String, block: MarkdownSectionScope.() -> Unit) {
        headings += headingLine("allowHeading", level, text, required = false, block, DeclarationSite.capture())
    }

    override fun requiredHeading(level: Int, text: String, block: MarkdownSectionScope.() -> Unit) {
        headings += headingLine("requiredHeading", level, text, required = true, block, DeclarationSite.capture())
    }

    override fun anythingInside() {
        open = true
    }

    fun toSection(): SectionShape = SectionShape(headings.toList(), open, declaredAt)
}

private fun headingLine(
    verb: String,
    level: Int,
    text: String,
    required: Boolean,
    block: MarkdownSectionScope.() -> Unit,
    site: DeclarationSite,
): HeadingLine {
    if (level !in 1..6) refuseLine("$verb($level, \"$text\")", HEADING_LEVELS_PROBLEM, site)
    return HeadingLine(level, markdownPattern(text, site), required, MarkdownSectionScopeImpl(site).apply(block).toSection(), site)
}
