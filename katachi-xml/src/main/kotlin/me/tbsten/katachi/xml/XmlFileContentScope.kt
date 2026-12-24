package me.tbsten.katachi.xml

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * What an XML file may start with: one line for each element it may have as its root.
 *
 * ## Deny by default
 * A root no line allows is rejected, and an empty block rejects every file. A file has one root,
 * so several `allow` lines mean "one of these".
 *
 * ## `allow` and `required`
 * `allow(name)` lets an element be the root. `required(name)` also reports a file whose root is
 * something else as missing it. The block of either says what is inside the root, in
 * [XmlElementScope]; with no block the inside is not checked.
 *
 * ## A name is a pattern
 * The glob of a layout key and of a `ktFileContent { }` name: `*` is any run of characters, `?` one
 * character, `[abc]` one of a list and `{a,b}` one of a few alternatives. A name is written as the
 * file writes it, so `android:name` is the name `android:name`.
 *
 * ## What a violation names
 * The place in the file as a path (`/manifest/application/@android:label`) with its line, and as
 * `Declared at:` the line of the block it comes from: the line whose `{ }` would have to allow what
 * was rejected, or the line that asked for what is missing.
 *
 * ## Example 1: the shape of an Android manifest
 * ```kt
 * xmlFileContent {
 *     required("manifest") {
 *         requiredAttribute("package", "com.example.*")
 *         allowAttribute("xmlns:android")
 *         allowElement("uses-permission") { requiredAttribute("android:name") }
 *         allowElement("application") {
 *             allowAttribute("android:label")
 *             allowElement("activity", count = 1..10) { anythingInside() }
 *         }
 *     }
 * }
 * ```
 *
 * ## Example 2: one of several roots
 * ```kt
 * xmlFileContent {
 *     allow("resources")              // <resources> ... </resources>, inside unchecked
 *     allow("{selector,shape,vector}") { anythingInside() }
 * }
 * ```
 *
 * ## Example 3: only the root is the concern
 * ```kt
 * xmlFileContent {
 *     required("project")             // a pom.xml starts with <project>; what it holds is not checked
 * }
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface XmlFileContentScope {
    /**
     * Lets an element named [name] be the root, with what [block] describes inside it.
     *
     * With no [block] the inside is not checked, as if it were `{ anythingInside() }`. An empty
     * block `{ }` is an element with nothing inside.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [name] is not a pattern katachi reads.
     */
    public fun allow(name: String, block: XmlElementScope.() -> Unit = { anythingInside() })

    /**
     * Asks for a root element named [name], with what [block] describes inside it.
     *
     * A file whose root has another name is reported twice: its root is not allowed, and the
     * required one is missing. With no [block] the inside is not checked.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [name] is not a pattern katachi reads.
     */
    public fun required(name: String, block: XmlElementScope.() -> Unit = { anythingInside() })
}
