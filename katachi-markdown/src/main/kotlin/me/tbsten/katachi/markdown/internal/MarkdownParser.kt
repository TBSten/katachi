@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

private val HEADING_LEVELS = mapOf(
    MarkdownElementTypes.ATX_1 to 1, MarkdownElementTypes.ATX_2 to 2, MarkdownElementTypes.ATX_3 to 3,
    MarkdownElementTypes.ATX_4 to 4, MarkdownElementTypes.ATX_5 to 5, MarkdownElementTypes.ATX_6 to 6,
    MarkdownElementTypes.SETEXT_1 to 1, MarkdownElementTypes.SETEXT_2 to 2,
)

/**
 * Reads [text] into the front matter, the headings (nested by level) and the links of a Markdown file.
 *
 * The front matter is the block between a first line `---` and the next line `---` (or `...`).
 * Its lines are blanked before the Markdown is read, so every line number is the file's own.
 */
internal fun parseMarkdown(text: String): MdDocument {
    val clean = text.removePrefix("\uFEFF")
    val front = findFrontMatter(clean)
    val body = if (front == null) clean else blankLines(clean, front.endLine)
    val starts = lineStarts(body)
    val root = MarkdownParser(CommonMarkFlavourDescriptor(), false, CancellationToken.NonCancellable).buildMarkdownTreeFromString(body as CharSequence)
    val flat = mutableListOf<MdHeading>()
    val links = mutableListOf<MdLink>()
    collect(root, body, starts, flat, links)
    return MdDocument(front?.content, 2, nest(flat), links)
}

private class FrontMatter(val content: String, val endLine: Int)

private fun findFrontMatter(text: String): FrontMatter? {
    val lines = text.split("\n")
    if (lines.firstOrNull()?.trimEnd() != "---") return null
    val end = (1 until lines.size).firstOrNull { lines[it].trimEnd() == "---" || lines[it].trimEnd() == "..." } ?: return null
    return FrontMatter(lines.subList(1, end).joinToString("\n"), end + 1)
}

private fun blankLines(text: String, count: Int): String {
    var cut = 0
    repeat(count) { cut = text.indexOf('\n', cut).let { if (it < 0) text.length else it + 1 } }
    return "\n".repeat(count) + text.substring(cut)
}

private fun lineStarts(text: String): List<Int> = listOf(0) + text.indices.filter { text[it] == '\n' }.map { it + 1 }

private fun locationOf(offset: Int, starts: List<Int>): ContentLocation {
    val index = starts.indexOfLast { it <= offset }
    return ContentLocation(index + 1, offset - starts[index] + 1)
}

private fun collect(node: ASTNode, text: String, starts: List<Int>, headings: MutableList<MdHeading>, links: MutableList<MdLink>) {
    val level = HEADING_LEVELS[node.type]
    if (level != null) {
        val content = node.children.firstOrNull { it.type == MarkdownTokenTypes.ATX_CONTENT || it.type == MarkdownTokenTypes.SETEXT_CONTENT }
        val title = content?.let { text.substring(it.startOffset, it.endOffset).trim() }.orEmpty()
        headings += MdHeading(level, title, locationOf(node.startOffset, starts))
        return
    }
    when (node.type) {
        MarkdownElementTypes.INLINE_LINK, MarkdownElementTypes.LINK_DEFINITION ->
            node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_DESTINATION }?.let {
                links += MdLink(text.substring(it.startOffset, it.endOffset).removeSurrounding("<", ">"), locationOf(it.startOffset, starts))
            }
        MarkdownElementTypes.AUTOLINK ->
            links += MdLink(text.substring(node.startOffset, node.endOffset).removeSurrounding("<", ">"), locationOf(node.startOffset, starts))
    }
    node.children.forEach { collect(it, text, starts, headings, links) }
}

private fun nest(flat: List<MdHeading>): List<MdHeading> {
    val top = mutableListOf<MdHeading>()
    val stack = ArrayDeque<MdHeading>()
    flat.forEach { heading ->
        while (stack.isNotEmpty() && stack.last().level >= heading.level) stack.removeLast()
        if (stack.isEmpty()) top += heading else stack.last().children += heading
        stack.addLast(heading)
    }
    return top
}
