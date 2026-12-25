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
import me.tbsten.katachi.yaml.internal.YML_FILE_SCHEMA_NAME
import me.tbsten.katachi.yaml.internal.declareYamlSchema
import me.tbsten.katachi.yaml.internal.ymlFiles

/**
 * Checks the role's `.yml` files against a JSON Schema given as a value: [yamlFileSchema] for the short extension.
 *
 * ## The same check, other files
 * What is reported and what a schema may use are as for [yamlFileSchema]. Only the files differ:
 * this one reads the files whose name ends in `.yml`, and the `.yaml` files too when
 * [includeYaml] is `true`.
 *
 * ## In the report
 * The constraint is called `ymlFileSchema`, so it can stand on a role beside a `yamlFileSchema(...)`.
 *
 * ## Example 1: a schema written in the definition
 * ```kt
 * "Config".role {
 *     layout { "config".ymlFile() }
 *     ymlFileSchema(Json.parseToJsonElement("""{ "type": "object", "required": ["name"] }"""))
 * }
 * ```
 *
 * ## Example 2: the `.yaml` files of the role too
 * ```kt
 * ymlFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""), includeYaml = true)
 * ```
 *
 * @param schema the JSON Schema, as the value `Json.parseToJsonElement` reads.
 * @param includeYaml `true` to read the `.yaml` files too. `false`, the default, reads `.yml` only.
 * @throws KatachiJsonSchemaException when [schema] is not a valid JSON Schema.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun ymlFileSchema(schema: JsonElement, includeYaml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val source = JsonSchemaSource.Given(compileSchema(schema, "the given schema", declaredAt))
    val files = ymlFiles(includeYaml, "yamlFileSchema(...)", "ymlFileSchema(..., includeYaml = true)")
    declareYamlSchema(fileConstraintScope, YML_FILE_SCHEMA_NAME, null, files, source, declaredAt)
}

/**
 * Checks the role's `.yml` files against a JSON Schema that [location] names: a URL, or a path.
 *
 * A URL is fetched every time the check runs and a path is relative to the project root, as for
 * [yamlFileSchema]. Only the files differ: `.yml`, and `.yaml` too when [includeYaml] is `true`.
 *
 * ## Example 1: the schema GitHub Actions workflows are written against
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".ymlFile() } }
 *     ymlFileSchema("https://json.schemastore.org/github-workflow.json")
 * }
 * ```
 *
 * ## Example 2: workflows of either extension
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".ymlFile(); "*".yamlFile() } }
 *     ymlFileSchema("https://json.schemastore.org/github-workflow.json", includeYaml = true)
 * }
 * ```
 *
 * @param location a URL, or a path relative to the project root.
 * @param includeYaml `true` to read the `.yaml` files too. `false`, the default, reads `.yml` only.
 * @throws KatachiJsonSchemaException (from the check) when the schema cannot be read or is not a valid JSON Schema.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun ymlFileSchema(location: String, includeYaml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val files = ymlFiles(includeYaml, "yamlFileSchema(...)", "ymlFileSchema(..., includeYaml = true)")
    declareYamlSchema(fileConstraintScope, YML_FILE_SCHEMA_NAME, null, files, JsonSchemaSource.Located(location, declaredAt), declaredAt)
}

/**
 * [ymlFileSchema] of a URL or a path, with a name for the constraint.
 *
 * `this` is a sentence about the schema, not an identifier, and the report prints it as
 * `<name> (ymlFileSchema)`. A role holds one unnamed constraint and any number of named ones.
 *
 * ## Example 1: name the schema
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".ymlFile() } }
 *     "the workflow schema".ymlFileSchema("https://json.schemastore.org/github-workflow.json")
 * }
 * ```
 *
 * @param location a URL, or a path relative to the project root.
 * @param includeYaml `true` to read the `.yaml` files too. `false`, the default, reads `.yml` only.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws KatachiJsonSchemaException (from the check) when the schema cannot be read or is not a valid JSON Schema.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.ymlFileSchema(location: String, includeYaml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val files = ymlFiles(includeYaml, "yamlFileSchema(...)", "ymlFileSchema(..., includeYaml = true)")
    declareYamlSchema(fileConstraintScope, YML_FILE_SCHEMA_NAME, this, files, JsonSchemaSource.Located(location, declaredAt), declaredAt)
}

/**
 * [ymlFileSchema] of a schema value, with a name for the constraint.
 *
 * The name is a sentence, printed as `<name> (ymlFileSchema)`.
 *
 * ## Example 1: name a schema written in the definition
 * ```kt
 * "Config".role {
 *     layout { "config".ymlFile() }
 *     "the shape of the config".ymlFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""))
 * }
 * ```
 *
 * @param schema the JSON Schema, as the value `Json.parseToJsonElement` reads.
 * @param includeYaml `true` to read the `.yaml` files too. `false`, the default, reads `.yml` only.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws KatachiJsonSchemaException when [schema] is not a valid JSON Schema.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.ymlFileSchema(schema: JsonElement, includeYaml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val source = JsonSchemaSource.Given(compileSchema(schema, "the given schema", declaredAt))
    val files = ymlFiles(includeYaml, "yamlFileSchema(...)", "ymlFileSchema(..., includeYaml = true)")
    declareYamlSchema(fileConstraintScope, YML_FILE_SCHEMA_NAME, this, files, source, declaredAt)
}
