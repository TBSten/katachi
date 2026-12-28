@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.yaml.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.filecontent.internal.ContentFormat
import me.tbsten.katachi.filecontent.internal.buildContentShape
import me.tbsten.katachi.filecontent.internal.contentFileConstraint
import me.tbsten.katachi.filecontent.internal.declareContentFileConstraint
import me.tbsten.katachi.json.internal.JsonSchemaSource
import me.tbsten.katachi.json.internal.schemaChecker

internal const val YAML_FILE_CONTENT_NAME: String = "yamlFileContent"
internal const val YML_FILE_CONTENT_NAME: String = "ymlFileContent"
internal const val YAML_FILE_SCHEMA_NAME: String = "yamlFileSchema"
internal const val YML_FILE_SCHEMA_NAME: String = "ymlFileSchema"

// The files a `yaml…` spelling reads: `.yaml`, and `.yml` only when asked. [otherwise] is what the error of a block
// that read nothing suggests, so it is dropped once both extensions are read.
internal fun yamlFiles(includeYml: Boolean, vararg otherwise: String): ContentFormat = ContentFormat(
    name = "YAML",
    extensions = if (includeYml) listOf(".yaml", ".yml") else listOf(".yaml"),
    alternatives = if (includeYml) emptyList() else otherwise.toList(),
    skippedExtensions = if (includeYml) emptyList() else listOf(".yml"),
)

// The mirror of [yamlFiles] for a `yml…` spelling: `.yml`, and `.yaml` only when asked.
internal fun ymlFiles(includeYaml: Boolean, vararg otherwise: String): ContentFormat = ContentFormat(
    name = "YAML",
    extensions = if (includeYaml) listOf(".yml", ".yaml") else listOf(".yml"),
    alternatives = if (includeYaml) emptyList() else otherwise.toList(),
    skippedExtensions = if (includeYaml) emptyList() else listOf(".yaml"),
)

internal fun declareYamlContent(
    scope: FileConstraintScope,
    kind: String,
    name: String?,
    files: ContentFormat,
    block: FileContentScope.() -> Unit,
    declaredAt: DeclarationSite,
) {
    val constraint = contentFileConstraint(files, buildContentShape(block), ::parseYaml)
    declareContentFileConstraint(scope, kind, name, declaredAt, constraint)
}

// The schema is loaded once per run, each file is parsed as YAML, and what the validator reports becomes the violations.
internal fun declareYamlSchema(
    scope: FileConstraintScope,
    kind: String,
    name: String?,
    files: ContentFormat,
    source: JsonSchemaSource,
    declaredAt: DeclarationSite,
) {
    val constraint = contentFileConstraint(files, ::parseYaml) { subject -> schemaChecker(source.load(subject)) }
    // A schema check is written with parentheses, which is how a message about it writes the block.
    declareContentFileConstraint(scope, kind, name, declaredAt, constraint, spelling = "$kind(...)")
}
