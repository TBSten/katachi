package me.tbsten.katachi.filecontent

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.KeyLine
import me.tbsten.katachi.filecontent.internal.KeyPattern
import me.tbsten.katachi.filecontent.internal.ValueShape
import me.tbsten.katachi.filecontent.internal.refuseWrittenTwice
import me.tbsten.katachi.filecontent.internal.shapesOf

internal open class ObjectShapeScopeImpl(private val declaredAt: DeclarationSite) : ObjectShapeScope {
    private val lines: MutableList<KeyLine> = mutableListOf()
    private var anythingElse: List<ValueShape>? = null
    private var anythingElseAt: DeclarationSite? = null

    override fun allow(key: String, value: ValueShapeScope.() -> Unit) {
        lines += keyLine("allow", key, required = false, value, DeclarationSite.capture())
    }

    override fun required(key: String, value: ValueShapeScope.() -> Unit) {
        lines += keyLine("required", key, required = true, value, DeclarationSite.capture())
    }

    override fun anythingElse(value: ValueShapeScope.() -> Unit) {
        val site = DeclarationSite.capture()
        anythingElseAt?.let { refuseWrittenTwice("anythingElse", it, site) }
        anythingElse = value.shapesOf("anythingElse { }", site)
        anythingElseAt = site
    }

    fun toShape(): ValueShape.Obj = ValueShape.Obj(lines.toList(), anythingElse, declaredAt)
}

internal class FileContentScopeImpl(declaredAt: DeclarationSite) : ObjectShapeScopeImpl(declaredAt), FileContentScope {
    private var rootArray: ValueShape.Arr? = null

    override fun array(block: ArrayShapeScope.() -> Unit) {
        val site = DeclarationSite.capture()
        rootArray?.let { refuseWrittenTwice("array { }", it.declaredAt, site) }
        rootArray = ArrayShapeScopeImpl(site).apply(block).toShape()
    }

    fun alternatives(): List<ValueShape> = listOfNotNull(toShape(), rootArray)
}

private fun keyLine(verb: String, key: String, required: Boolean, value: ValueShapeScope.() -> Unit, site: DeclarationSite): KeyLine =
    KeyLine(KeyPattern.parse(key, site), required, value.shapesOf("$verb(\"$key\") { }", site), site)
