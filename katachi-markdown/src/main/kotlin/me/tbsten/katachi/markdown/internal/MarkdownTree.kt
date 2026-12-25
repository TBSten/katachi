@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation

// The part of a Markdown file the check looks at: the front matter, the headings nested by level,
// and the destinations of the links, each with where it starts.

internal class MdHeading(val level: Int, val text: String, val location: ContentLocation) {
    val children: MutableList<MdHeading> = mutableListOf()
}

internal class MdLink(val destination: String, val location: ContentLocation)

/** [frontMatter] is the text between the `---` lines, [frontMatterLine] the line it starts on. */
internal class MdDocument(
    val frontMatter: String?,
    val frontMatterLine: Int,
    val headings: List<MdHeading>,
    val links: List<MdLink>,
)
