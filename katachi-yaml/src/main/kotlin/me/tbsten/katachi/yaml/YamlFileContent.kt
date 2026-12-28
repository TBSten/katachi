@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.yaml

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.yaml.internal.YAML_FILE_CONTENT_NAME
import me.tbsten.katachi.yaml.internal.declareYamlContent
import me.tbsten.katachi.yaml.internal.yamlFiles

/**
 * Declares what the role's `.yaml` files may hold, written the way the file itself is written.
 *
 * ## What the block says
 * - **Nothing is allowed that no line allows (deny by default).** An empty `yamlFileContent { }`
 *   rejects every key of the top-level mapping. `allow("name")` lets a key be and
 *   `required("name")` asks for it; a value block says what the key holds.
 * - **A key is a pattern**, the glob of a layout key and of a `ktFileContent { }` name: `*` (any
 *   characters), `?` (one character), `[abc]` (one of a list) and `{a,b}` (one of them).
 * - **A value defaults to anything**; write `string()`, `number()`, `boolean()`, `nullValue()`,
 *   `obj { }`, `array { }` or `oneOf(...)` to ask for more. A mapping is an `obj { }` and a
 *   sequence is an `array { }`.
 *
 * The words are those of [FileContentScope], where each is described.
 *
 * ## How YAML is read
 * - A scalar is the type YAML reads it as: `port: 80` is a number and `port: "80"` is a string.
 * - Anchors, aliases and `<<` merge keys are resolved before the check, so a file is checked as the
 *   tool reading it sees it.
 * - A file that is not valid YAML is a violation by itself (`Invalid YAML`), since nothing else
 *   can be checked.
 * - A file of several documents (`---` between them) is valid YAML but is read as one document per file, so it
 *   is reported as `Not supported` rather than as a syntax error.
 *
 * ## Which files it reads: `.yaml`, and `.yml` when asked
 * | spelling | `.yaml` | `.yml` |
 * |---|---|---|
 * | `yamlFileContent { }` | read | skipped |
 * | `yamlFileContent(includeYml = true) { }` | read | read |
 * | `ymlFileContent { }` | skipped | read |
 * | `ymlFileContent(includeYaml = true) { }` | read | read |
 *
 * Any other file it covers is skipped, as `ktFileContent { }` skips what is not `.kt`. Written on
 * the role it covers every file of the role, and written inside a directory of the layout only the
 * files under that directory. A block that covers files and reads none of them is reported instead
 * of passing ([me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException]).
 *
 * ## One unnamed block per role
 * A role holds one unnamed `yamlFileContent { }`. To write several, name each:
 * `"the shape of a workflow".yamlFileContent { }`. It is checked by `FileConstraintCheck()`.
 *
 * ## Example 1: the shape of a config
 * ```kt
 * "Config".role {
 *     layout { "config".yamlFile() }
 *     yamlFileContent {
 *         required("name") { string() }
 *         allow("port") { number() }
 *         allow("tags") { array { items { string() } } }
 *     }
 * }
 * ```
 *
 * ## Example 2: workflows written with either extension
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile(); "*".ymlFile() } }
 *     yamlFileContent(includeYml = true) {
 *         required("name") { string() }
 *         required("on")
 *         required("jobs") { obj { allow("*") } }
 *     }
 * }
 * ```
 *
 * ## Example 3: what a file that breaks it is reported as
 * ```kt
 * // config.yaml
 * // 1: name: app
 * // 2: port: "80"
 * // 3: debug: true
 * //
 * // config.yaml:2 $.port: Expected: a number / Found: a string "80"
 * // config.yaml:3 $.debug: Not allowed: key "debug" (Allowed here: name, port, tags)
 * ```
 *
 * @param includeYml `true` to read the `.yml` files too. `false`, the default, reads `.yaml` only.
 * @param block the lines, written in [FileContentScope].
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a key or a string pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means nothing.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 * @see ymlFileContent
 * @featured
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun yamlFileContent(includeYml: Boolean = false, block: FileContentScope.() -> Unit) {
    val files = yamlFiles(includeYml, "ymlFileContent { }", "yamlFileContent(includeYml = true) { }")
    declareYamlContent(fileConstraintScope, YAML_FILE_CONTENT_NAME, null, files, block, DeclarationSite.capture())
}

/**
 * [yamlFileContent] with a name for the block, printed in the report next to the role.
 *
 * ## The name
 * `this` is a sentence about the shape ("the shape of a workflow"), not an identifier. The report
 * prints it as `<name> (yamlFileContent)`. Everything else is as for the unnamed form.
 *
 * ## Several blocks on one role
 * A role holds one unnamed block and any number of named ones, each reported under its own name.
 *
 * ## Example 1: name the shape of a workflow
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile() } }
 *     "the shape of a workflow".yamlFileContent {
 *         required("jobs") { obj { allow("*") } }
 *         anythingElse()
 *     }
 * }
 * ```
 *
 * ## Example 2: two rules over both extensions
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile(); "*".ymlFile() } }
 *     "a workflow has a name".yamlFileContent(includeYml = true) {
 *         required("name") { string() }
 *         anythingElse()
 *     }
 *     "a workflow has jobs".yamlFileContent(includeYml = true) {
 *         required("jobs") { obj { allow("*") } }
 *         anythingElse()
 *     }
 * }
 * ```
 *
 * @param includeYml `true` to read the `.yml` files too. `false`, the default, reads `.yaml` only.
 * @param block the lines, written in [FileContentScope].
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a key or a string pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means nothing.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.yamlFileContent(includeYml: Boolean = false, block: FileContentScope.() -> Unit) {
    val files = yamlFiles(includeYml, "ymlFileContent { }", "yamlFileContent(includeYml = true) { }")
    declareYamlContent(fileConstraintScope, YAML_FILE_CONTENT_NAME, this, files, block, DeclarationSite.capture())
}
