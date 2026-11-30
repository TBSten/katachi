package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * A `capture(...)` token sits inside `{...}` or `[...]` of a layout key.
 *
 * A wildcard in there only takes part in matching and is never handed back as a value, so a name
 * given to it could never be read.
 *
 * ## Example 1: catch a capture written inside braces
 * ```kt
 * shouldThrow<KatachiCaptureInsideBracketsException> {
 *     architecture {
 *         "ui".group {
 *             "Screen".role {
 *                 layout { "{${capture("name")},Home}Screen".ktFile() }
 *             }
 *         }
 *     }.validate(fakeFileSystem)
 * }.opening shouldBe '{'
 * ```
 *
 * @property key the segment the token was found in, with each token shown as `${capture("name")}`.
 * @property name the capture that sits inside the brackets.
 * @property opening `{` or `[`, whichever the capture sits in.
 * @property declaredAt where the segment was written.
 */
@ExperimentalKatachiApi
public class KatachiCaptureInsideBracketsException internal constructor(
    public val key: String,
    public val name: String,
    public val opening: Char,
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("The capture \"$name\" in the layout key `$key` at $declaredAt sits inside `$opening...`.")
        appendLine(
            "A wildcard inside {...} or [...] only takes part in matching and is never read back, " +
                "so the capture would never get a value.",
        )
        append("Move the capture out, such as \"\${capture(\"name\")}{Screen,Route}\".")
    },
)

/**
 * `capture(...)` was used outside a layout key, such as in a `description`, a `fileConstraint` name or a template's text.
 *
 * `capture(...)` only has a meaning inside a layout key. To read a captured value in a template,
 * use `captureValue("name")` inside the `.template { }` block.
 *
 * ## Example 1: catch a capture read outside a layout key
 * ```kt
 * shouldThrow<KatachiStrayCaptureTokenException> {
 *     architecture {
 *         "ui".group {
 *             "Screen".role {
 *                 layout {
 *                     "feature" / capture("feature") / "*Screen".ktFile()
 *                     description = "for ${capture("feature")}"
 *                 }
 *             }
 *         }
 *     }.validate(fakeFileSystem)
 * }.name shouldBe "feature"
 * ```
 *
 * @property where what the token was found in: `"description"`, `"fileConstraint name"`, or
 *   `"template"`.
 * @property name the capture name the stray token carried.
 * @property declaredAt where the text holding it was written.
 */
@ExperimentalKatachiApi
public class KatachiStrayCaptureTokenException internal constructor(
    public val where: String,
    public val name: String,
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("""capture("$name") was read into $where at $declaredAt, not into a layout key.""")
        appendLine(
            "capture(...) returns a token meant for a layout key -- a directory, a file name or " +
                "a module path -- which reads it back out before the check ever sees it. Nothing " +
                "else does that, so it would otherwise show up as itself.",
        )
        append("Read the value instead, with captureValue(\"$name\") inside a .template { } block.")
    },
)
