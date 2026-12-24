package me.tbsten.katachi.filecontent

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * What a file may hold, written the way the file is written: its top-level object, or its top-level array.
 *
 * The block of `jsonFileContent { }` and `yamlFileContent { }`.
 *
 * ## The lines describe the top-level object
 * It is an [ObjectShapeScope]: `allow(key)`, `required(key)` and `anythingElse()` name the keys of
 * the top level, deny by default. A value block ([ValueShapeScope]) says what a key holds, and
 * `obj { }` and `array { }` go as deep as the file does.
 *
 * ## A file whose top level is an array
 * It says so with [array], written once. A block that writes both key lines and [array] is
 * satisfied by a file of either kind.
 *
 * ## Where a violation points
 * Each violation names the place in the file as a path (`$.scripts.build`, `$.files[2]`) and the
 * line it is written on, and its `Declared at:` is the line of the block it comes from: the key
 * line for a value of the wrong shape, the line whose `{ }` lists the keys for a key nobody allowed.
 *
 * ## Example 1: a file that is an object
 * ```kt
 * jsonFileContent {
 *     required("name") { string() }
 *     allow("scripts") { obj { allow("*") { string() } } }
 * }
 * ```
 *
 * ## Example 2: a file that is a list
 * ```kt
 * jsonFileContent {
 *     array { items { string() } }
 * }
 * ```
 *
 * ## Example 3: what a nested value of the wrong shape is reported as
 * ```kt
 * // package.json, line 3: "build": 1
 * jsonFileContent {
 *     allow("scripts") { obj { allow("*") { string() } } }
 * }
 * // package.json:3 $.scripts.build: Expected: a string / Found: a number 1
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface FileContentScope : ObjectShapeScope {
    /**
     * The top level of the file is an array that [block] describes.
     *
     * @param block the shape of the elements and how many there may be.
     * @throws KatachiContentLineException when the block already has an `array { }`.
     */
    public fun array(block: ArrayShapeScope.() -> Unit)
}
