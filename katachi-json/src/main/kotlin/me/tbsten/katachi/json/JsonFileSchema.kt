@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json

import kotlinx.serialization.json.JsonElement
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.json.internal.JsonSchemaSource
import me.tbsten.katachi.json.internal.compileSchema
import me.tbsten.katachi.json.internal.declareJsonFileSchema

/**
 * Checks the role's JSON files against a JSON Schema given as a value.
 *
 * ## What is reported
 * Every error the schema reports is a violation, placed at the line of the key or value it is
 * about. A file that is not valid JSON is a violation by itself.
 *
 * ## Which files it reads
 * The files it covers whose name ends in `.json`, as `jsonFileContent { }` does. A constraint that
 * covers files and reads none of them is reported instead of passing.
 *
 * ## When the schema is checked
 * While the constraint is declared, so an invalid schema stops the definition with
 * [KatachiJsonSchemaException] rather than failing every file.
 *
 * ## What a schema may use
 * - **Drafts**: 4, 6, 7, 2019-09 and 2020-12, told apart by the schema's `$schema`. Without one it is
 *   read as 2020-12. Any other `$schema` stops the check with [KatachiJsonSchemaException].
 * - **`$ref`**: only to a place inside the same schema (`#/$defs/...`, or an `$id` it declares).
 *   A `$ref` to another file or URL is not fetched, and stops the check the same way.
 * - **`format`**: checked up to draft 7. From 2019-09 on it is only a note, as those drafts say.
 * - **`pattern`**: read as a Kotlin regular expression. One that only JavaScript accepts, such as
 *   `[*?[]` with its unescaped `[`, stops the check the same way.
 *
 * ## One unnamed constraint per role
 * A role holds one unnamed `jsonFileSchema(...)`; to write several, name each
 * (`"the config schema".jsonFileSchema(...)`). It is checked by `FileConstraintCheck()`.
 *
 * ## Example 1: a schema written in the definition
 * ```kt
 * "Config".role {
 *     layout { "config".jsonFile() }
 *     jsonFileSchema(Json.parseToJsonElement("""{ "type": "object", "required": ["name"] }"""))
 * }
 * ```
 *
 * ## Example 2: a schema built with `buildJsonObject`
 * ```kt
 * val portIsANumber = buildJsonObject {
 *     put("type", "object")
 *     putJsonObject("properties") { putJsonObject("port") { put("type", "integer") } }
 * }
 *
 * "Config".role {
 *     layout { "config".jsonFile() }
 *     jsonFileSchema(portIsANumber)
 * }
 * // config.json, line 3: "port": "eighty"  ->  config.json:3 $.port is reported
 * ```
 *
 * ## Example 3: a schema katachi cannot use stops the definition
 * ```kt
 * shouldThrow<KatachiJsonSchemaException> {
 *     architecture {
 *         "Config".role {
 *             layout { "config".jsonFile() }
 *             jsonFileSchema(Json.parseToJsonElement("""{ "type": 12 }"""))
 *         }
 *     }
 * }
 * ```
 *
 * @param schema the JSON Schema, as the value `Json.parseToJsonElement` reads.
 * @throws KatachiJsonSchemaException when [schema] is not a valid JSON Schema.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 * @featured
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun jsonFileSchema(schema: JsonElement) {
    val declaredAt = DeclarationSite.capture()
    declareJsonFileSchema(fileConstraintScope, null, JsonSchemaSource.Given(compileSchema(schema, "the given schema", declaredAt)), declaredAt)
}

/**
 * Checks the role's JSON files against a JSON Schema that [location] names.
 *
 * What is reported, which files are read and what a schema may use are as for [jsonFileSchema]
 * given a schema value.
 *
 * ## A URL
 * A location starting with `http://` or `https://` is fetched **every time the check runs**
 * (within one run, once), so the schema that is current at the URL is the one used.
 *
 * ## A path
 * Any other location is a path relative to the project root, so the schema can be a file of the
 * repository.
 *
 * ## A schema that cannot be read
 * It stops the check with [KatachiJsonSchemaException] instead of passing every file: the URL does
 * not answer, the file is missing, or what is there is not a JSON Schema katachi can use.
 *
 * ## Example 1: a schema published by its owner
 * ```kt
 * "TsConfig".role {
 *     layout { "tsconfig".jsonFile() }
 *     jsonFileSchema("https://json.schemastore.org/tsconfig.json")
 * }
 * ```
 *
 * ## Example 2: a schema kept in the repository
 * ```kt
 * "Config".role {
 *     layout { "config" / "*".jsonFile() }
 *     jsonFileSchema("schemas/config.schema.json")
 * }
 * ```
 *
 * ## Example 3: the schema file is a JSON file of the project too
 * ```kt
 * "ConfigSchema".role { layout { "schemas" / "config.schema".jsonFile() } }
 * "Config".role {
 *     layout { "config" / "*".jsonFile() }
 *     jsonFileSchema("schemas/config.schema.json") // checks config/, not schemas/
 * }
 * ```
 *
 * @param location a URL, or a path relative to the project root.
 * @throws KatachiJsonSchemaException (from the check) when the schema cannot be read or is not a valid JSON Schema.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun jsonFileSchema(location: String) {
    val declaredAt = DeclarationSite.capture()
    declareJsonFileSchema(fileConstraintScope, null, JsonSchemaSource.Located(location, declaredAt), declaredAt)
}
