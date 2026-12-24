@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.yaml

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.yaml.internal.YML_FILE_CONTENT_NAME
import me.tbsten.katachi.yaml.internal.declareYamlContent
import me.tbsten.katachi.yaml.internal.ymlFiles

/**
 * Declares what the role's `.yml` files may hold: [yamlFileContent] for the short extension.
 *
 * ## The same block, other files
 * What the block says and how YAML is read are as for [yamlFileContent]. Only the files differ:
 * this one reads the files whose name ends in `.yml`, and the `.yaml` files too when
 * [includeYaml] is `true`.
 *
 * ## Which spelling to write
 * - The role holds `.yml` files only: `ymlFileContent { }`.
 * - The role holds `.yaml` files only: `yamlFileContent { }`.
 * - The role holds both, under one rule: either spelling with its `include…` set to `true`.
 * - The role holds both, under different rules: one block of each spelling.
 *
 * ## In the report
 * The block is called `ymlFileContent`, so it can stand on a role beside a `yamlFileContent { }`.
 *
 * ## Example 1: workflows named `*.yml`
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".ymlFile() } }
 *     ymlFileContent {
 *         required("name") { string() }
 *         required("on")
 *         required("jobs") { obj { allow("*") } }
 *     }
 * }
 * ```
 *
 * ## Example 2: the `.yaml` files of the role too
 * ```kt
 * ymlFileContent(includeYaml = true) {
 *     required("name") { string() }
 *     anythingElse()
 * }
 * ```
 *
 * ## Example 3: a different rule for each extension
 * ```kt
 * "Compose".role {
 *     layout { "compose".yamlFile(); "compose.override".ymlFile() }
 *     yamlFileContent { required("services") { obj { allow("*") } } }
 *     ymlFileContent { allow("services") { obj { allow("*") } } }
 * }
 * ```
 *
 * @param includeYaml `true` to read the `.yaml` files too. `false`, the default, reads `.yml` only.
 * @param block the lines, written in [FileContentScope].
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a key or a string pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means nothing.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 * @see yamlFileContent
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun ymlFileContent(includeYaml: Boolean = false, block: FileContentScope.() -> Unit) {
    val files = ymlFiles(includeYaml, "yamlFileContent { }", "ymlFileContent(includeYaml = true) { }")
    declareYamlContent(fileConstraintScope, YML_FILE_CONTENT_NAME, null, files, block, DeclarationSite.capture())
}

/**
 * [ymlFileContent] with a name for the block, printed in the report next to the role.
 *
 * `this` is a sentence about the shape, not an identifier, and the report prints it as
 * `<name> (ymlFileContent)`. A role holds one unnamed block and any number of named ones.
 *
 * ## Example 1: name the shape of a workflow
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".ymlFile() } }
 *     "the shape of a workflow".ymlFileContent {
 *         required("jobs") { obj { allow("*") } }
 *         anythingElse()
 *     }
 * }
 * ```
 *
 * ## Example 2: a named rule over both extensions
 * ```kt
 * "a workflow has a name".ymlFileContent(includeYaml = true) {
 *     required("name") { string() }
 *     anythingElse()
 * }
 * ```
 *
 * @param includeYaml `true` to read the `.yaml` files too. `false`, the default, reads `.yml` only.
 * @param block the lines, written in [FileContentScope].
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a key or a string pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means nothing.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.ymlFileContent(includeYaml: Boolean = false, block: FileContentScope.() -> Unit) {
    val files = ymlFiles(includeYaml, "yamlFileContent { }", "ymlFileContent(includeYaml = true) { }")
    declareYamlContent(fileConstraintScope, YML_FILE_CONTENT_NAME, this, files, block, DeclarationSite.capture())
}
