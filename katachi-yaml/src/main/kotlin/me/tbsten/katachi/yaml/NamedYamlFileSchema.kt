@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.yaml

import kotlinx.serialization.json.JsonElement
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.json.KatachiJsonSchemaException
import me.tbsten.katachi.json.internal.JsonSchemaSource
import me.tbsten.katachi.json.internal.compileSchema
import me.tbsten.katachi.yaml.internal.YAML_FILE_SCHEMA_NAME
import me.tbsten.katachi.yaml.internal.declareYamlSchema
import me.tbsten.katachi.yaml.internal.yamlFiles

/**
 * [yamlFileSchema] of a URL or a path, with a name for the constraint.
 *
 * ## The name
 * `this` is a sentence about the schema ("the workflow schema"), not an identifier. The report
 * prints it as `<name> (yamlFileSchema)`, next to the role. Everything else is as for the unnamed
 * form.
 *
 * ## Several constraints on one role
 * A role holds one unnamed constraint and any number of named ones, so a schema check can stand
 * beside a `yamlFileContent { }` or another schema.
 *
 * ## Example 1: name the schema
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile() } }
 *     "the workflow schema".yamlFileSchema("https://json.schemastore.org/github-workflow.json")
 * }
 * ```
 *
 * ## Example 2: a published schema, and a rule of the project on top of it
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile(); "*".ymlFile() } }
 *     "the workflow schema".yamlFileSchema("https://json.schemastore.org/github-workflow.json", includeYml = true)
 *     "a workflow has a name".yamlFileContent(includeYml = true) {
 *         required("name") { string() }
 *         anythingElse()
 *     }
 * }
 * ```
 *
 * @param location a URL, or a path relative to the project root.
 * @param includeYml `true` to read the `.yml` files too. `false`, the default, reads `.yaml` only.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws KatachiJsonSchemaException (from the check) when the schema cannot be read or is not a valid JSON Schema.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.yamlFileSchema(location: String, includeYml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val files = yamlFiles(includeYml, "ymlFileSchema(...)", "yamlFileSchema(..., includeYml = true)")
    declareYamlSchema(fileConstraintScope, YAML_FILE_SCHEMA_NAME, this, files, JsonSchemaSource.Located(location, declaredAt), declaredAt)
}

/**
 * [yamlFileSchema] of a schema value, with a name for the constraint.
 *
 * The name is as for the form that takes a location: a sentence, printed as
 * `<name> (yamlFileSchema)`.
 *
 * ## Example 1: name a schema written in the definition
 * ```kt
 * "Config".role {
 *     layout { "config".yamlFile() }
 *     "the shape of the config".yamlFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""))
 * }
 * ```
 *
 * ## Example 2: two schemas on one role
 * ```kt
 * "Config".role {
 *     layout { "config".yamlFile() }
 *     "a config is a mapping".yamlFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""))
 *     "a config names itself".yamlFileSchema(Json.parseToJsonElement("""{ "required": ["name"] }"""))
 * }
 * ```
 *
 * @param schema the JSON Schema, as the value `Json.parseToJsonElement` reads.
 * @param includeYml `true` to read the `.yml` files too. `false`, the default, reads `.yaml` only.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws KatachiJsonSchemaException when [schema] is not a valid JSON Schema.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.yamlFileSchema(schema: JsonElement, includeYml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val source = JsonSchemaSource.Given(compileSchema(schema, "the given schema", declaredAt))
    val files = yamlFiles(includeYml, "ymlFileSchema(...)", "yamlFileSchema(..., includeYml = true)")
    declareYamlSchema(fileConstraintScope, YAML_FILE_SCHEMA_NAME, this, files, source, declaredAt)
}
