package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.filecontent.ValueShapeScope
import me.tbsten.katachi.filecontent.ValueShapeScopeImpl

// The shapes a value block writes. A block that writes none is refused: left as it is, it would read as "any value",
// which is what leaving the block out already says.
internal fun (ValueShapeScope.() -> Unit).shapesOf(line: String, declaredAt: DeclarationSite): List<ValueShape> =
    ValueShapeScopeImpl().apply(this).shapes.toList().ifEmpty {
        refuseLine(
            line,
            "Its { } is empty, which says nothing about the value. Leave the { } out for any value, or write what the value may be, such as { string() }.",
            declaredAt,
        )
    }
