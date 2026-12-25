@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.filecontent.internal.buildContentShape
import me.tbsten.katachi.filecontent.internal.refuseWrittenTwice
import me.tbsten.katachi.markdown.internal.FrontMatterShape
import me.tbsten.katachi.markdown.internal.LinkLine
import me.tbsten.katachi.markdown.internal.MarkdownFileShape
import me.tbsten.katachi.markdown.internal.markdownPattern

// The headings of the file are a section of their own, so its lines are the section's.
internal class MarkdownFileContentScopeImpl private constructor(
    private val declaredAt: DeclarationSite,
    private val section: MarkdownSectionScopeImpl,
) : MarkdownFileContentScope, MarkdownSectionScope by section {
    constructor(declaredAt: DeclarationSite) : this(declaredAt, MarkdownSectionScopeImpl(declaredAt))

    private var frontMatter: FrontMatterShape? = null
    private var links: MutableList<LinkLine>? = null

    override fun frontMatter(required: Boolean, block: FileContentScope.() -> Unit) {
        val site = DeclarationSite.capture()
        frontMatter?.let { refuseWrittenTwice("frontMatter { }", it.declaredAt, site) }
        frontMatter = FrontMatterShape(required, buildContentShape(block), site)
    }

    override fun allowLink(destination: String) {
        val site = DeclarationSite.capture()
        (links ?: mutableListOf<LinkLine>().also { links = it }) += LinkLine(markdownPattern(destination, site), site)
    }

    fun toShape(): MarkdownFileShape = MarkdownFileShape(frontMatter, section.toSection(), links?.toList(), declaredAt)
}
