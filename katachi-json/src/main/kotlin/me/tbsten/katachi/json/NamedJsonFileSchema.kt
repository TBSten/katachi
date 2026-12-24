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
 * [jsonFileSchema] of a URL or a path, with a name for the constraint.
 *
 * ## The name
 * `this` is a sentence about the schema ("the tsconfig schema"), not an identifier. The report
 * prints it as `<name> (jsonFileSchema)`, next to the role. Everything else is as for the unnamed
 * form.
 *
 * ## Several constraints on one role
 * A role holds one unnamed constraint and any number of named ones, so a schema check can stand
 * beside a `jsonFileContent { }` or another schema.
 *
 * ## Example 1: name the schema
 * ```kt
 * "TsConfig".role {
 *     layout { "tsconfig".jsonFile() }
 *     "the tsconfig schema".jsonFileSchema("https://json.schemastore.org/tsconfig.json")
 * }
 * ```
 *
 * ## Example 2: a published schema, and a rule of the project on top of it
 * ```kt
 * "TsConfig".role {
 *     layout { "tsconfig".jsonFile() }
 *     "the tsconfig schema".jsonFileSchema("https://json.schemastore.org/tsconfig.json")
 *     "strict mode is on".jsonFileContent {
 *         required("compilerOptions") {
 *             obj { required("strict") { boolean() }; anythingElse() }
 *         }
 *         anythingElse()
 *     }
 * }
 * ```
 *
 * @param location a URL, or a path relative to the project root.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws KatachiJsonSchemaException (from the check) when the schema cannot be read or is not a valid JSON Schema.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.jsonFileSchema(location: String) {
    val declaredAt = DeclarationSite.capture()
    declareJsonFileSchema(fileConstraintScope, this, JsonSchemaSource.Located(location, declaredAt), declaredAt)
}

/**
 * [jsonFileSchema] of a schema value, with a name for the constraint.
 *
 * The name is as for the form that takes a location: a sentence, printed as
 * `<name> (jsonFileSchema)`.
 *
 * ## Example 1: name a schema written in the definition
 * ```kt
 * "Config".role {
 *     layout { "config".jsonFile() }
 *     "the shape of the config".jsonFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""))
 * }
 * ```
 *
 * ## Example 2: two schemas on one role
 * ```kt
 * "Config".role {
 *     layout { "config".jsonFile() }
 *     "a config is an object".jsonFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""))
 *     "a config names itself".jsonFileSchema(Json.parseToJsonElement("""{ "required": ["name"] }"""))
 * }
 * ```
 *
 * @param schema the JSON Schema, as the value `Json.parseToJsonElement` reads.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws KatachiJsonSchemaException when [schema] is not a valid JSON Schema.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.jsonFileSchema(schema: JsonElement) {
    val declaredAt = DeclarationSite.capture()
    declareJsonFileSchema(fileConstraintScope, this, JsonSchemaSource.Given(compileSchema(schema, "the given schema", declaredAt)), declaredAt)
}
