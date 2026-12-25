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
 * Checks the role's `.yaml` files against a JSON Schema given as a value.
 *
 * ## A JSON Schema describes YAML too
 * A YAML file is read into the same values a JSON file holds (mappings, sequences, strings,
 * numbers, booleans, null) and held to the schema. Anchors, aliases and `<<` merge keys are
 * resolved first.
 *
 * ## What is reported
 * Every error the schema reports is a violation, placed at the line of the key or value it is
 * about. A file that is not valid YAML is a violation by itself.
 *
 * ## Which files it reads: `.yaml`, and `.yml` when asked
 * The files it covers whose name ends in `.yaml`, and those ending in `.yml` too when
 * [includeYml] is `true`. A check of `.yml` files alone is [ymlFileSchema]. A constraint that
 * covers files and reads none of them is reported instead of passing.
 *
 * ## The schema
 * It is checked while the constraint is declared, so an invalid schema stops the definition. The
 * drafts, `$ref`s, `format`s and `pattern`s a schema may use are those of
 * [jsonFileSchema][me.tbsten.katachi.json.jsonFileSchema].
 *
 * ## One unnamed constraint per role
 * A role holds one unnamed `yamlFileSchema(...)`; to write several, name each. It is checked by
 * `FileConstraintCheck()`.
 *
 * ## Example 1: a schema written in the definition
 * ```kt
 * "Config".role {
 *     layout { "config".yamlFile() }
 *     yamlFileSchema(Json.parseToJsonElement("""{ "type": "object", "required": ["name"] }"""))
 * }
 * ```
 *
 * ## Example 2: the `.yml` files of the role too
 * ```kt
 * "Config".role {
 *     layout { "config" { "*".yamlFile(); "*".ymlFile() } }
 *     yamlFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""), includeYml = true)
 * }
 * ```
 *
 * ## Example 3: what a file that breaks it is reported as
 * ```kt
 * // schema: { "properties": { "port": { "type": "integer" } } }
 * // config.yaml, line 2: port: eighty
 * //
 * // config.yaml:2 $.port: Schema: element is not a integer
 * ```
 *
 * @param schema the JSON Schema, as the value `Json.parseToJsonElement` reads.
 * @param includeYml `true` to read the `.yml` files too. `false`, the default, reads `.yaml` only.
 * @throws KatachiJsonSchemaException when [schema] is not a valid JSON Schema.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 * @featured
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun yamlFileSchema(schema: JsonElement, includeYml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val source = JsonSchemaSource.Given(compileSchema(schema, "the given schema", declaredAt))
    val files = yamlFiles(includeYml, "ymlFileSchema(...)", "yamlFileSchema(..., includeYml = true)")
    declareYamlSchema(fileConstraintScope, YAML_FILE_SCHEMA_NAME, null, files, source, declaredAt)
}

/**
 * Checks the role's `.yaml` files against a JSON Schema (written as JSON) that [location] names.
 *
 * What is reported, which files are read and what a schema may use are as for [yamlFileSchema]
 * given a schema value.
 *
 * ## A URL
 * A location starting with `http://` or `https://` is fetched **every time the check runs**
 * (within one run, once), so the schema that is current at the URL is the one used.
 *
 * ## A path
 * Any other location is a path relative to the project root. The schema file is JSON, not YAML.
 *
 * ## A schema that cannot be read
 * It stops the check with [KatachiJsonSchemaException] instead of passing every file.
 *
 * ## Example 1: the schema GitHub Actions workflows are written against
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile() } }
 *     yamlFileSchema("https://json.schemastore.org/github-workflow.json")
 * }
 * ```
 *
 * ## Example 2: workflows of either extension
 * ```kt
 * "Workflow".role {
 *     layout { ".github/workflows" { "*".yamlFile(); "*".ymlFile() } }
 *     yamlFileSchema("https://json.schemastore.org/github-workflow.json", includeYml = true)
 * }
 * ```
 *
 * ## Example 3: a schema kept in the repository
 * ```kt
 * "Config".role {
 *     layout { "config" / "*".yamlFile() }
 *     yamlFileSchema("schemas/config.schema.json")
 * }
 * ```
 *
 * @param location a URL, or a path relative to the project root.
 * @param includeYml `true` to read the `.yml` files too. `false`, the default, reads `.yaml` only.
 * @throws KatachiJsonSchemaException (from the check) when the schema cannot be read or is not a valid JSON Schema.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun yamlFileSchema(location: String, includeYml: Boolean = false) {
    val declaredAt = DeclarationSite.capture()
    val files = yamlFiles(includeYml, "ymlFileSchema(...)", "yamlFileSchema(..., includeYml = true)")
    declareYamlSchema(fileConstraintScope, YAML_FILE_SCHEMA_NAME, null, files, JsonSchemaSource.Located(location, declaredAt), declaredAt)
}
