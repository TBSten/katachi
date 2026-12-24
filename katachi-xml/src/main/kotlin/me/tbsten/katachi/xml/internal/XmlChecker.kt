@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentViolation
import me.tbsten.katachi.filecontent.internal.countViolation

/** One violation per way [root] differs from [shape], each placed at the element, attribute or text it is about. */
internal fun checkXml(root: XmlElement, shape: XmlFileShape): List<ContentViolation> {
    val path = "/${root.name}"
    val matching = shape.roots.filter { it.name.matches(root.name) }
    val violations = mutableListOf<ContentViolation>()
    if (matching.isEmpty()) {
        violations += ContentViolation(
            path = path,
            location = root.location,
            reasons = listOf("Not allowed" to "the root element <${root.name}>"),
            allowed = shape.roots.takeIf { it.isNotEmpty() }?.let { "Allowed root elements" to it.map { line -> line.name.source } },
            howToFix = listOf(FileConstraintFix("Rename the root element"), allowItFix(shape.declaredAt, "allow(\"${root.name}\")")),
            declaredAt = shape.declaredAt,
        )
    } else {
        violations += matching.map { checkElement(root, it.shape, path) }.minBy { it.size }
    }
    shape.roots.filter { it.required && !it.name.matches(root.name) }.forEach { line ->
        violations += violation(
            "/", root.location, line.declaredAt,
            "Missing" to "the root element <${line.name.source}>",
            fixes = listOf("Make the root element <${line.name.source}>", "Or write allow in place of required on the line at ${line.declaredAt}"),
        )
    }
    return violations
}

private fun checkElement(element: XmlElement, shape: ElementShape, path: String): List<ContentViolation> {
    if (shape.open) return emptyList()
    val out = mutableListOf<ContentViolation>()
    checkAttributes(element, shape, path, out)
    checkText(element, shape, path, out)
    checkChildren(element, shape, path, out)
    return out
}

private fun checkAttributes(element: XmlElement, shape: ElementShape, path: String, out: MutableList<ContentViolation>) {
    element.attributes.forEach { attribute ->
        val lines = shape.attributes.filter { it.name.matches(attribute.name) }
        val here = "$path/@${attribute.name}"
        when {
            lines.isEmpty() -> out += notAllowed(here, attribute.location, shape, "the attribute ${attribute.name}", "allowAttribute(\"${attribute.name}\")")
            lines.none { it.value.matches(attribute.value) } -> out += violation(
                here, attribute.location, lines.first().declaredAt,
                "Expected" to "a value matching ${lines.joinToString(" or ") { "\"${it.value.source}\"" }}",
                "Found" to "\"${attribute.value.take(40)}\"",
                fixes = listOf("Change the value of ${attribute.name}", "Or change the line at ${lines.first().declaredAt} if the value is right"),
            )
        }
    }
    shape.attributes.filter { it.required }.forEach { line ->
        if (element.attributes.none { line.name.matches(it.name) }) {
            out += violation(
                path, element.location, line.declaredAt,
                "Missing" to "the attribute ${line.name.source}",
                fixes = listOf(
                    "Add the attribute ${line.name.source} to <${element.name}>",
                    "Or write allowAttribute in place of requiredAttribute on the line at ${line.declaredAt}",
                ),
            )
        }
    }
}

private fun checkText(element: XmlElement, shape: ElementShape, path: String, out: MutableList<ContentViolation>) {
    if (element.text.isEmpty()) return
    val allowed = shape.text
    if (allowed == null) {
        out += notAllowed("$path/text()", element.textLocation, shape, "text \"${element.text.take(40)}\"", "text()")
    } else if (!allowed.pattern.matches(element.text)) {
        out += violation(
            "$path/text()", element.textLocation, allowed.declaredAt,
            "Expected" to "text matching \"${allowed.pattern.source}\"",
            "Found" to "\"${element.text.take(40)}\"",
            fixes = listOf("Change the text", "Or change the line at ${allowed.declaredAt} if the text is right"),
        )
    }
}

private fun checkChildren(element: XmlElement, shape: ElementShape, path: String, out: MutableList<ContentViolation>) {
    element.children.forEach { child ->
        val same = element.children.filter { it.name == child.name }
        val here = if (same.size > 1) "$path/${child.name}[${same.indexOf(child) + 1}]" else "$path/${child.name}"
        val lines = shape.elements.filter { it.name.matches(child.name) }
        if (lines.isEmpty()) {
            out += notAllowed(here, child.location, shape, "the element <${child.name}>", "allowElement(\"${child.name}\")")
        } else {
            out += lines.map { checkElement(child, it.shape, here) }.minBy { it.size }
        }
    }
    shape.elements.forEach { line ->
        val matched = element.children.count { line.name.matches(it.name) }
        val count = line.count
        when {
            count != null ->
                countViolation(matched, count, "<${line.name.source}> elements", "<${element.name}>", path, element.location)?.let { out += it }
            line.required && matched == 0 -> out += violation(
                path, element.location, line.declaredAt,
                "Missing" to "the element <${line.name.source}>",
                fixes = listOf(
                    "Add <${line.name.source}> to <${element.name}>",
                    "Or write allowElement in place of requiredElement on the line at ${line.declaredAt}",
                ),
            )
        }
    }
}

// What no line of the element's { } allows: the fix names the line that owns that { }, with the line to paste.
private fun notAllowed(path: String, location: ContentLocation, shape: ElementShape, what: String, line: String): ContentViolation = ContentViolation(
    path = path,
    location = location,
    reasons = listOf("Not allowed" to what),
    howToFix = listOf(FileConstraintFix("Remove it"), allowItFix(shape.declaredAt, line)),
    declaredAt = shape.declaredAt,
)

private fun allowItFix(site: DeclarationSite, line: String): FileConstraintFix =
    FileConstraintFix("Or allow it in the { } of the line at $site, giving the line one if it has none:", code = listOf(line))

private fun violation(
    path: String,
    location: ContentLocation,
    site: DeclarationSite,
    vararg reasons: Pair<String, String>,
    fixes: List<String>,
): ContentViolation =
    ContentViolation(path = path, location = location, reasons = reasons.toList(), howToFix = fixes.map { FileConstraintFix(it) }, declaredAt = site)
