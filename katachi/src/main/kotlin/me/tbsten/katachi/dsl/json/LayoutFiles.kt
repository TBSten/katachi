package me.tbsten.katachi.dsl.json

import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope

/**
 * Declares a file with `.json` appended: `"package".jsonFile()` is `package.json`.
 *
 * The same as `"package.json".file()`, and produces the same declaration. `this` may be a
 * pattern, as in any file name: `"*".jsonFile()` is every `.json` file of the directory.
 *
 * ## What it does not do
 * It says where the file is, not what is in it. What a JSON file may hold is written with
 * `jsonFileContent { }` or `jsonFileSchema(...)` of the `katachi-json` module.
 *
 * ## Example 1: declare a JSON file by name
 * ```kt
 * import me.tbsten.katachi.dsl.json.jsonFile
 *
 * "web" / "package".jsonFile()
 * ```
 *
 * ## Example 2: every JSON file of a directory
 * ```kt
 * "config" / "*".jsonFile()   // config/app.json, config/db.json, ...
 * ```
 *
 * ## Example 3: a role of JSON files, and what they hold
 * ```kt
 * "Manifest".role {
 *     layout { "package".jsonFile() }
 *     jsonFileContent { required("name") { string() } }
 * }
 * ```
 */
context(layoutScope: LayoutScope)
public fun String.jsonFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.json".file() }
}
