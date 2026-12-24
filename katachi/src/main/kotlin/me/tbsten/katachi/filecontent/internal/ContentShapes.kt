package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite

internal sealed interface ValueShape {
    data class Text(val pattern: KeyPattern?) : ValueShape
    data object NumberValue : ValueShape
    data object BooleanValue : ValueShape
    data object NullValue : ValueShape
    data class OneOf(val values: List<String>) : ValueShape
    data object Anything : ValueShape

    // declaredAt is the line whose { } lists the keys: where a key nobody allowed would be added.
    class Obj(val lines: List<KeyLine>, val anythingElse: List<ValueShape>?, val declaredAt: DeclarationSite) : ValueShape
    class Arr(val items: List<ValueShape>?, val count: CountBounds?, val declaredAt: DeclarationSite) : ValueShape
}

internal class KeyLine(val pattern: KeyPattern, val required: Boolean, val value: List<ValueShape>, val declaredAt: DeclarationSite)

/**
 * What a content block allows, built once when the block is declared.
 *
 * Opaque: a format module passes it from `buildContentShape` to [checkContent] and
 * `contentFileConstraint`.
 *
 * ## Example 1: build the shape of a block and check a parsed file against it
 * ```kt
 * val shape = buildContentShape { allow("name") { string() } }
 * val violations = checkContent(root, shape)
 * ```
 */
@InternalKatachiApi
public class ContentShape internal constructor(internal val alternatives: List<ValueShape>, internal val declaredAt: DeclarationSite)
