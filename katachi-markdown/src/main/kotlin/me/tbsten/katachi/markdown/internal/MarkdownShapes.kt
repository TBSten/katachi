@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.ContentPattern
import me.tbsten.katachi.filecontent.internal.ContentShape
import me.tbsten.katachi.markdown.MarkdownFileContentScope
import me.tbsten.katachi.markdown.MarkdownFileContentScopeImpl

internal class HeadingLine(val level: Int, val text: ContentPattern, val required: Boolean, val section: SectionShape, val declaredAt: DeclarationSite)

/** What a section may hold; [open] is `anythingInside()`, and [declaredAt] the line whose `{ }` lists its headings. */
internal class SectionShape(val headings: List<HeadingLine>, val open: Boolean, val declaredAt: DeclarationSite)

internal class FrontMatterShape(val required: Boolean, val shape: ContentShape, val declaredAt: DeclarationSite)

internal class LinkLine(val destination: ContentPattern, val declaredAt: DeclarationSite)

/** [links] is `null` when the block has no `allowLink`, which leaves links unchecked. */
internal class MarkdownFileShape(val frontMatter: FrontMatterShape?, val root: SectionShape, val links: List<LinkLine>?, val declaredAt: DeclarationSite)

internal fun buildMarkdownShape(block: MarkdownFileContentScope.() -> Unit, declaredAt: DeclarationSite): MarkdownFileShape =
    MarkdownFileContentScopeImpl(declaredAt).apply(block).toShape()

internal fun markdownPattern(source: String, declaredAt: DeclarationSite): ContentPattern = ContentPattern.parse(source, declaredAt)

internal const val HEADING_LEVELS_PROBLEM: String = "A Markdown heading has a level from 1 (#) to 6 (######)."
