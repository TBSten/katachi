@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.xml.internal.ElementLine
import me.tbsten.katachi.xml.internal.XmlFileShape
import me.tbsten.katachi.xml.internal.xmlPattern

internal class XmlFileContentScopeImpl(private val declaredAt: DeclarationSite) : XmlFileContentScope {
    private val roots = mutableListOf<ElementLine>()

    override fun allow(name: String, block: XmlElementScope.() -> Unit) {
        roots += rootLine(name, required = false, block, DeclarationSite.capture())
    }

    override fun required(name: String, block: XmlElementScope.() -> Unit) {
        roots += rootLine(name, required = true, block, DeclarationSite.capture())
    }

    fun toShape(): XmlFileShape = XmlFileShape(roots.toList(), declaredAt)
}

// A file has one root, so a root line has no count of its own.
private fun rootLine(name: String, required: Boolean, block: XmlElementScope.() -> Unit, site: DeclarationSite): ElementLine =
    ElementLine(xmlPattern(name, site), required, count = null, shape = XmlElementScopeImpl(site).apply(block).toShape(), declaredAt = site)
