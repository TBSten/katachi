@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.countBounds
import me.tbsten.katachi.filecontent.internal.refuseWrittenTwice
import me.tbsten.katachi.xml.internal.AttributeLine
import me.tbsten.katachi.xml.internal.ElementLine
import me.tbsten.katachi.xml.internal.ElementShape
import me.tbsten.katachi.xml.internal.TextLine
import me.tbsten.katachi.xml.internal.xmlPattern

internal class XmlElementScopeImpl(private val declaredAt: DeclarationSite) : XmlElementScope {
    private val attributes = mutableListOf<AttributeLine>()
    private val elements = mutableListOf<ElementLine>()
    private var text: TextLine? = null
    private var open = false

    override fun allowAttribute(name: String, value: String) {
        attributes += attributeLine(name, value, required = false, DeclarationSite.capture())
    }

    override fun requiredAttribute(name: String, value: String) {
        attributes += attributeLine(name, value, required = true, DeclarationSite.capture())
    }

    override fun allowElement(name: String, count: IntRange?, block: XmlElementScope.() -> Unit) {
        elements += elementLine("allowElement", name, required = false, count, block, DeclarationSite.capture())
    }

    override fun requiredElement(name: String, count: IntRange?, block: XmlElementScope.() -> Unit) {
        elements += elementLine("requiredElement", name, required = true, count, block, DeclarationSite.capture())
    }

    override fun text(pattern: String) {
        val site = DeclarationSite.capture()
        text?.let { refuseWrittenTwice("text()", it.declaredAt, site) }
        text = TextLine(xmlPattern(pattern, site), site)
    }

    override fun anythingInside() {
        open = true
    }

    fun toShape(): ElementShape = ElementShape(attributes.toList(), elements.toList(), text, open, declaredAt)
}

private fun attributeLine(name: String, value: String, required: Boolean, site: DeclarationSite): AttributeLine =
    AttributeLine(xmlPattern(name, site), xmlPattern(value, site), required, site)

private fun elementLine(
    verb: String,
    name: String,
    required: Boolean,
    count: IntRange?,
    block: XmlElementScope.() -> Unit,
    site: DeclarationSite,
): ElementLine = ElementLine(
    name = xmlPattern(name, site),
    required = required,
    count = count?.let { countBounds("$verb(\"$name\", count = ${it.first}..${it.last})", it.first, it.last, site) },
    shape = XmlElementScopeImpl(site).apply(block).toShape(),
    declaredAt = site,
)
