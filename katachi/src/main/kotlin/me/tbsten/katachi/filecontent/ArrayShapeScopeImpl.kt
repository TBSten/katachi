package me.tbsten.katachi.filecontent

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.CountBounds
import me.tbsten.katachi.filecontent.internal.ValueShape
import me.tbsten.katachi.filecontent.internal.countBounds
import me.tbsten.katachi.filecontent.internal.refuseWrittenTwice
import me.tbsten.katachi.filecontent.internal.shapesOf

internal class ArrayShapeScopeImpl(private val declaredAt: DeclarationSite) : ArrayShapeScope {
    private var items: List<ValueShape>? = null
    private var itemsAt: DeclarationSite? = null
    private var count: CountBounds? = null

    override fun items(value: ValueShapeScope.() -> Unit) {
        val site = DeclarationSite.capture()
        itemsAt?.let { refuseWrittenTwice("items { }", it, site) }
        items = value.shapesOf("items { }", site)
        itemsAt = site
    }

    override fun count(range: IntRange) {
        declareCount("count(${range.first}..${range.last})", range.first, range.last, DeclarationSite.capture())
    }

    override fun count(min: Int?, max: Int?) {
        val written = listOfNotNull(min?.let { "min = $it" }, max?.let { "max = $it" }).joinToString(", ")
        declareCount("count($written)", min, max, DeclarationSite.capture())
    }

    private fun declareCount(written: String, min: Int?, max: Int?, site: DeclarationSite) {
        count?.let { refuseWrittenTwice(written, it.declaredAt, site) }
        count = countBounds(written, min, max, site)
    }

    fun toShape(): ValueShape.Arr = ValueShape.Arr(items, count, declaredAt)
}
