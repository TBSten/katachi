package me.tbsten.katachi.dsl.yaml

import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope

/**
 * Declares a file with `.yaml` appended: `"config".yamlFile()` is `config.yaml`.
 *
 * The same as `"config.yaml".file()`, and produces the same declaration. `this` may be a pattern,
 * as in any file name: `"*".yamlFile()` is every `.yaml` file of the directory.
 *
 * ## `.yaml` and `.yml`
 * A file written with the short extension is [ymlFile]. A directory that holds both declares both.
 *
 * ## What it does not do
 * It says where the file is, not what is in it. What a YAML file may hold is written with
 * `yamlFileContent { }` or `yamlFileSchema(...)` of the `katachi-yaml` module.
 *
 * ## Example 1: declare a YAML file by name
 * ```kt
 * import me.tbsten.katachi.dsl.yaml.yamlFile
 *
 * "deploy" / "config".yamlFile()
 * ```
 *
 * ## Example 2: a directory of files written with either extension
 * ```kt
 * ".github/workflows" {
 *     "*".yamlFile()
 *     "*".ymlFile()
 * }
 * ```
 *
 * ## Example 3: a role of YAML files, and what they hold
 * ```kt
 * "Config".role {
 *     layout { "deploy" / "config".yamlFile() }
 *     yamlFileContent { required("name") { string() } }
 * }
 * ```
 */
context(layoutScope: LayoutScope)
public fun String.yamlFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.yaml".file() }
}

/**
 * Declares a file with `.yml` appended: `"ci".ymlFile()` is `ci.yml`.
 *
 * The same as `"ci.yml".file()`, and produces the same declaration. A file written with the long
 * extension is [yamlFile].
 *
 * ## What a `.yml` file may hold
 * It is written with `ymlFileContent { }` or `ymlFileSchema(...)` of the `katachi-yaml` module, or
 * with `yamlFileContent(includeYml = true) { }` when the `.yaml` files follow the same rule.
 *
 * ## Example 1: declare a workflow file
 * ```kt
 * import me.tbsten.katachi.dsl.yaml.ymlFile
 *
 * ".github" / "workflows" / "ci".ymlFile()
 * ```
 *
 * ## Example 2: every `.yml` file of a directory, and what they hold
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".ymlFile() } }
 *     ymlFileContent { required("jobs") { obj { allow("*") } }; anythingElse() }
 * }
 * ```
 */
context(layoutScope: LayoutScope)
public fun String.ymlFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.yml".file() }
}
