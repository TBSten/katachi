package me.tbsten.katachi.dsl.xml

import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope

/**
 * Declares a file with `.xml` appended: `"AndroidManifest".xmlFile()` is `AndroidManifest.xml`.
 *
 * The same as `"AndroidManifest.xml".file()`, and produces the same declaration. `this` may be a
 * pattern, as in any file name: `"*".xmlFile()` is every `.xml` file of the directory.
 *
 * ## What it does not do
 * It says where the file is, not what is in it. What an XML file may hold is written with
 * `xmlFileContent { }` of the `katachi-xml` module, which reads the `.xml` files only: a file of
 * another extension that holds XML (`.svg`, `.csproj`) is declared with `file()`.
 *
 * ## Example 1: declare an Android manifest
 * ```kt
 * import me.tbsten.katachi.dsl.xml.xmlFile
 *
 * "app" / "src" / "main" / "AndroidManifest".xmlFile()
 * ```
 *
 * ## Example 2: every XML file of a directory
 * ```kt
 * "res" / "layout" / "*".xmlFile()   // res/layout/activity_main.xml, res/layout/item_user.xml, ...
 * ```
 *
 * ## Example 3: a role of XML files, and what they hold
 * ```kt
 * "Manifest".role {
 *     layout { "AndroidManifest".xmlFile() }
 *     xmlFileContent { required("manifest") }
 * }
 * ```
 */
context(layoutScope: LayoutScope)
public fun String.xmlFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.xml".file() }
}
