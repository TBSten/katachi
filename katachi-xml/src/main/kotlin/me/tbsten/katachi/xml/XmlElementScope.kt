package me.tbsten.katachi.xml

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * What one element may hold: its attributes, its child elements and its text.
 *
 * ## Deny by default
 * An empty block is an element with no attribute, no child element and no text. Each of the three
 * is allowed by its own line, and [anythingInside] is the way out for an element whose inside is
 * not the concern of the block.
 *
 * ## `allow…` and `required…`
 * `allowAttribute` / `allowElement` let one be, `requiredAttribute` / `requiredElement` ask for it.
 * A required element asks for at least one match.
 *
 * ## How many
 * A line holds any number of the elements it matches, unless `count` says how many: `count = 1..3`
 * is one to three, and a count that starts at `1` asks for the element even on an `allowElement`.
 * Too many and too few are reported as a `ktFileContent { }` count is: `Too many: <item> elements`
 * with `Count: 4 found, at most 3 allowed`. A `count` no number is in (`3..1`, a negative minimum)
 * is refused where the line is declared.
 *
 * ## Several lines for one name
 * An attribute or a child that several lines match has to fit one of them. So a `"*"` line next to
 * a stricter one lets through whatever the stricter line would reject: list the other names instead.
 *
 * ## Example 1: an element with a mandatory attribute and one to three children
 * ```kt
 * xmlFileContent {
 *     required("settings") {
 *         requiredAttribute("version", "{1,2}.*")
 *         allowElement("item", count = 1..3) { text() }
 *     }
 * }
 * ```
 *
 * ## Example 2: text held to a pattern, and an element with nothing inside
 * ```kt
 * xmlFileContent {
 *     required("project") {
 *         requiredElement("modelVersion") { text("4.0.0") }
 *         requiredElement("packaging") { text("{jar,pom}") }
 *         allowElement("{groupId,artifactId,version}") { text() }
 *         allowElement("dependencies")            // inside unchecked
 *         allowElement("properties") { }          // <properties/> only: no attribute, child or text
 *     }
 * }
 * ```
 *
 * ## Example 3: what each line reports
 * ```kt
 * // settings.xml
 * // 1: <settings version="3.0" debug="true">
 * // 2:   <item>a</item>
 * // 3:   <group/>
 * // 4: </settings>
 * //
 * // with the block of Example 1:
 * // settings.xml:1 /settings/@version: Expected: a value matching "{1,2}.*" / Found: "3.0"
 * // settings.xml:1 /settings/@debug: Not allowed: the attribute debug
 * // settings.xml:3 /settings/group: Not allowed: the element <group>
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface XmlElementScope {
    /**
     * Lets the attribute [name] be, with a value [value] matches.
     *
     * [value] is a pattern over the whole decoded value: `"{true,false}"`, `"com.example.*"`.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [name] or [value] is not a pattern katachi reads.
     */
    public fun allowAttribute(name: String, value: String = "*")

    /**
     * Asks for the attribute [name], with a value [value] matches.
     *
     * An element without it is reported at the line of the element.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [name] or [value] is not a pattern katachi reads.
     */
    public fun requiredAttribute(name: String, value: String = "*")

    /**
     * Lets child elements named [name] be, [count] of them when it is given, with what [block] describes inside each.
     *
     * With no [count] any number is fine, none included. With no [block] the inside of the child
     * is not checked.
     *
     * ## Example 1: at most one `<description>`, holding text only
     * ```kt
     * allowElement("description", count = 0..1) { text() }
     * ```
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [name] is not a pattern katachi reads.
     * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when no number of elements is in [count].
     */
    public fun allowElement(name: String, count: IntRange? = null, block: XmlElementScope.() -> Unit = { anythingInside() })

    /**
     * Asks for child elements named [name], at least one or [count] of them when it is given, with what [block] describes inside each.
     *
     * Too few or too many is reported at the line of the parent, with the count found.
     *
     * ## Example 1: exactly one `<application>`
     * ```kt
     * requiredElement("application", count = 1..1) { anythingInside() }
     * ```
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [name] is not a pattern katachi reads.
     * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when no number of elements is in [count].
     */
    public fun requiredElement(name: String, count: IntRange? = null, block: XmlElementScope.() -> Unit = { anythingInside() })

    /**
     * Lets the element hold text that [pattern] matches. An element with no `text()` line holds no text.
     *
     * The text is the element's own character data, decoded, without the white space around it.
     * White space between child elements is not text.
     *
     * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when [pattern] is not a pattern katachi reads.
     * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when the block already has a `text()`.
     */
    public fun text(pattern: String = "*")

    /** Lets the element hold any attribute, child element and text, unchecked. */
    public fun anythingInside()
}
