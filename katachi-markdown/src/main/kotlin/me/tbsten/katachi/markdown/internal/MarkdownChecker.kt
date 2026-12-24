@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentParseResult
import me.tbsten.katachi.filecontent.internal.ContentViolation
import me.tbsten.katachi.filecontent.internal.checkContent
import me.tbsten.katachi.yaml.internal.parseYaml

/** One violation per way [document] differs from [shape], each placed at the heading, link or front matter it is about. */
internal fun checkMarkdown(document: MdDocument, shape: MarkdownFileShape): List<ContentViolation> {
    val out = mutableListOf<ContentViolation>()
    checkFrontMatter(document, shape, out)
    checkSection(document.headings, shape.root, "", ContentLocation(1, 1), out)
    shape.links?.let { allowed -> checkLinks(document.links, allowed, shape.declaredAt, out) }
    return out
}

private fun checkFrontMatter(document: MdDocument, file: MarkdownFileShape, out: MutableList<ContentViolation>) {
    val shape = file.frontMatter
    val text = document.frontMatter
    val start = ContentLocation(1, 1)
    when {
        text == null && shape?.required == true -> out += violation(
            "front matter", start, shape.declaredAt,
            "Missing" to "the front matter",
            fixes = listOf(
                FileConstraintFix("Add a `---` block at the top of the file"),
                FileConstraintFix("Or leave required = true out of the frontMatter line at ${shape.declaredAt}, if a file may go without it"),
            ),
        )
        text == null || shape == null && text.isBlank() -> Unit
        shape == null -> out += violation(
            "front matter", start, file.declaredAt,
            "Not allowed" to "front matter",
            fixes = listOf(FileConstraintFix("Remove it"), allowItFix(file.declaredAt, "frontMatter { }")),
        )
        else -> {
            // The front matter's lines are padded in front, so its locations are the file's own.
            val padded = "\n".repeat(document.frontMatterLine - 1) + text
            when (val parsed = if (text.isBlank()) ContentParseResult.Parsed(ContentObject(ContentLocation(2, 1), emptyList())) else parseYaml(padded)) {
                is ContentParseResult.Parsed -> out += checkContent(parsed.root, shape.shape).map { it.copy(path = "front matter ${it.path}") }
                is ContentParseResult.Invalid -> out += violation(
                    "front matter", parsed.location ?: ContentLocation(2, 1), shape.declaredAt,
                    "Invalid YAML" to parsed.message,
                    fixes = listOf(FileConstraintFix("Fix the YAML between the `---` lines")),
                )
            }
        }
    }
}

private fun checkSection(headings: List<MdHeading>, shape: SectionShape, path: String, at: ContentLocation, out: MutableList<ContentViolation>) {
    if (shape.open) return
    headings.forEach { heading ->
        val written = "${"#".repeat(heading.level)} ${heading.text}"
        val here = "$path/$written"
        val line = shape.headings.firstOrNull { it.level == heading.level && it.text.matches(heading.text) }
        if (line == null) {
            out += violation(
                here, heading.location, shape.declaredAt,
                "Not allowed" to "the heading \"$written\"",
                fixes = listOf(
                    FileConstraintFix("Remove or rename it"),
                    allowItFix(shape.declaredAt, "allowHeading(${heading.level}, \"${heading.text.escaped()}\")"),
                ),
            )
        } else {
            checkSection(heading.children, line.section, here, heading.location, out)
        }
    }
    shape.headings.filter { it.required }.forEach { line ->
        if (headings.none { it.level == line.level && line.text.matches(it.text) }) {
            out += violation(
                path.ifEmpty { "/" }, at, line.declaredAt,
                "Missing" to "the heading level ${line.level} \"${line.text.source}\"",
                fixes = listOf(
                    FileConstraintFix("Add the heading"),
                    FileConstraintFix("Or write allowHeading in place of requiredHeading on the line at ${line.declaredAt}"),
                ),
            )
        }
    }
}

private fun checkLinks(links: List<MdLink>, allowed: List<LinkLine>, block: DeclarationSite, out: MutableList<ContentViolation>) {
    links.filter { link -> allowed.none { it.destination.matches(link.destination) } }.forEach { link ->
        out += ContentViolation(
            path = "link ${link.destination}",
            location = link.location,
            reasons = listOf("Not allowed" to "the link to ${link.destination}"),
            allowed = "Allowed link destinations" to allowed.map { it.destination.source },
            howToFix = listOf(FileConstraintFix("Change the link"), allowItFix(block, "allowLink(\"${link.destination.escaped()}\")")),
            declaredAt = block,
        )
    }
}

private fun allowItFix(site: DeclarationSite, line: String): FileConstraintFix =
    FileConstraintFix("Or allow it in the { } of the line at $site, giving the line one if it has none:", code = listOf(line))

private fun violation(
    path: String,
    location: ContentLocation,
    site: DeclarationSite,
    vararg reasons: Pair<String, String>,
    fixes: List<FileConstraintFix>,
): ContentViolation = ContentViolation(path = path, location = location, reasons = reasons.toList(), howToFix = fixes, declaredAt = site)

private fun String.escaped(): String = replace("\\", "\\\\").replace("\"", "\\\"")
