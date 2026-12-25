@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.filecontent.internal.buildContentShape
import me.tbsten.katachi.filecontent.internal.contentFileConstraint
import me.tbsten.katachi.filecontent.internal.declareContentFileConstraint
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.json.internal.JSON_FORMAT
import me.tbsten.katachi.json.internal.parseJson

private const val JSON_FILE_CONTENT_NAME: String = "jsonFileContent"

/**
 * Declares what the role's JSON files may hold, written the way the file itself is written.
 *
 * ## What the block says
 * - **Nothing is allowed that no line allows (deny by default).** An empty `jsonFileContent { }`
 *   rejects every member of the top-level object. `allow("name")` lets a member be and
 *   `required("name")` asks for it; a value block says what the member holds.
 * - **A key is a pattern**, the glob of a layout key and of a `ktFileContent { }` name: `*` (any
 *   characters), `?` (one character), `[abc]` (one of a list) and `{a,b}` (one of them).
 * - **A value defaults to anything**; write `string()`, `number()`, `boolean()`, `nullValue()`,
 *   `obj { }`, `array { }` or `oneOf(...)` to ask for more.
 *
 * The words are those of [FileContentScope], where each is described.
 *
 * ## What a violation names
 * The place in the file as a path (`$.scripts.build`) with its line, and as `Declared at:` the
 * line of the block it comes from, as a `ktFileContent { }` violation names the line that decided it.
 *
 * ## Which files it reads
 * The files it covers whose name ends in `.json`; any other file is skipped, as
 * `ktFileContent { }` skips what is not `.kt`. Written on the role it covers every file of the
 * role, and written inside a directory of the layout only the files under that directory. A block
 * that covers files and reads none of them is reported instead of passing
 * ([me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException]).
 *
 * ## A file that is not valid JSON
 * It is a violation by itself (`Invalid JSON`, with the line the parser gave up at), since nothing
 * else can be checked. JSON is read strictly: a comment or a trailing comma is not valid.
 *
 * ## One unnamed block per role
 * A role holds one unnamed `jsonFileContent { }`. To write several, name each:
 * `"the required keys".jsonFileContent { }`. It is checked by `FileConstraintCheck()`.
 *
 * ## Example 1: the shape of a package.json
 * ```kt
 * "Manifest".role {
 *     layout { "package".jsonFile() }
 *     jsonFileContent {
 *         required("name") { string() }
 *         required("version") { string("*.*.*") }
 *         allow("scripts") { obj { allow("*") { string() } } }
 *     }
 * }
 * ```
 *
 * ## Example 2: what a file that breaks it is reported as
 * ```kt
 * // package.json
 * // 1: {
 * // 2:   "name": 1,
 * // 3:   "private": true
 * // 4: }
 * //
 * // package.json:2 $.name: Expected: a string / Found: a number 1
 * // package.json:3 $.private: Not allowed: key "private" (Allowed here: name, version, scripts)
 * // package.json:1 $: Missing: key "version"
 * ```
 *
 * ## Example 3: only the files of one directory
 * ```kt
 * "Manifest".role {
 *     layout {
 *         "web" {
 *             "package".jsonFile()
 *             jsonFileContent { required("name") { string() } } // web/package.json only
 *         }
 *         "api" { "package".jsonFile() }
 *     }
 * }
 * ```
 *
 * @param block the lines, written in [FileContentScope].
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a key or a string pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means nothing.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 * @featured
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun jsonFileContent(block: FileContentScope.() -> Unit) {
    declare(fileConstraintScope, null, block, DeclarationSite.capture())
}

/**
 * [jsonFileContent] with a name for the block, printed in the report next to the role.
 *
 * ## The name
 * `this` is a sentence about the shape ("the shape of a package.json"), not an identifier. The
 * report prints it as `<name> (jsonFileContent)`. Everything else is as for the unnamed form.
 *
 * ## Several blocks on one role
 * A role holds one unnamed block and any number of named ones, each reported under its own name,
 * so a file that breaks one rule is told which.
 *
 * ## Example 1: name the shape of a manifest
 * ```kt
 * "Manifest".role {
 *     layout { "package".jsonFile() }
 *     "the shape of a package.json".jsonFileContent {
 *         required("name") { string() }
 *     }
 * }
 * ```
 *
 * ## Example 2: two rules, told apart in the report
 * ```kt
 * "Manifest".role {
 *     layout { "package".jsonFile() }
 *     "a manifest names itself".jsonFileContent {
 *         required("name") { string() }
 *         anythingElse()
 *     }
 *     "scripts are plain strings".jsonFileContent {
 *         allow("scripts") { obj { allow("*") { string() } } }
 *         anythingElse()
 *     }
 * }
 * // a manifest names itself (jsonFileContent) package.json:1 $: Missing: key "name"
 * ```
 *
 * @param block the lines, written in [FileContentScope].
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a key or a string pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means nothing.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.jsonFileContent(block: FileContentScope.() -> Unit) {
    declare(fileConstraintScope, this, block, DeclarationSite.capture())
}

private fun declare(
    scope: FileConstraintScope,
    name: String?,
    block: FileContentScope.() -> Unit,
    declaredAt: DeclarationSite,
) {
    val constraint = contentFileConstraint(JSON_FORMAT, buildContentShape(block), ::parseJson)
    declareContentFileConstraint(scope, JSON_FILE_CONTENT_NAME, name, declaredAt, constraint)
}
