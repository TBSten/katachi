@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.ContentPattern
import me.tbsten.katachi.filecontent.internal.CountBounds
import me.tbsten.katachi.xml.XmlFileContentScope
import me.tbsten.katachi.xml.XmlFileContentScopeImpl

internal class AttributeLine(val name: ContentPattern, val value: ContentPattern, val required: Boolean, val declaredAt: DeclarationSite)

// count is what the line wrote; a required line that wrote none asks for at least one.
internal class ElementLine(
    val name: ContentPattern,
    val required: Boolean,
    val count: CountBounds?,
    val shape: ElementShape,
    val declaredAt: DeclarationSite,
)

internal class TextLine(val pattern: ContentPattern, val declaredAt: DeclarationSite)

/** What an element may hold; [open] is `anythingInside()`, and [declaredAt] the line whose `{ }` lists it. */
internal class ElementShape(
    val attributes: List<AttributeLine>,
    val elements: List<ElementLine>,
    val text: TextLine?,
    val open: Boolean,
    val declaredAt: DeclarationSite,
)

internal class XmlFileShape(val roots: List<ElementLine>, val declaredAt: DeclarationSite)

internal fun buildXmlShape(block: XmlFileContentScope.() -> Unit, declaredAt: DeclarationSite): XmlFileShape =
    XmlFileContentScopeImpl(declaredAt).apply(block).toShape()

internal fun xmlPattern(source: String, declaredAt: DeclarationSite): ContentPattern = ContentPattern.parse(source, declaredAt)
