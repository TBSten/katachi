package me.tbsten.katachi.filecontent

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.internal.KeyPattern
import me.tbsten.katachi.filecontent.internal.ValueShape
import me.tbsten.katachi.filecontent.internal.refuseLine

internal class ValueShapeScopeImpl : ValueShapeScope {
    val shapes: MutableList<ValueShape> = mutableListOf()

    override fun string(pattern: String) {
        shapes += ValueShape.Text(if (pattern == "*") null else KeyPattern.parse(pattern, DeclarationSite.capture()))
    }

    override fun number() {
        shapes += ValueShape.NumberValue
    }

    override fun boolean() {
        shapes += ValueShape.BooleanValue
    }

    override fun nullValue() {
        shapes += ValueShape.NullValue
    }

    override fun oneOf(vararg values: String) {
        if (values.isEmpty()) {
            refuseLine("oneOf()", "A oneOf() with no value allows nothing; write the values it may be.", DeclarationSite.capture())
        }
        shapes += ValueShape.OneOf(values.toList())
    }

    override fun anything() {
        shapes += ValueShape.Anything
    }

    override fun obj(block: ObjectShapeScope.() -> Unit) {
        shapes += ObjectShapeScopeImpl(DeclarationSite.capture()).apply(block).toShape()
    }

    override fun array(block: ArrayShapeScope.() -> Unit) {
        shapes += ArrayShapeScopeImpl(DeclarationSite.capture()).apply(block).toShape()
    }
}
