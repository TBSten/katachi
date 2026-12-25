@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.filecontent.internal.contentFileConstraint
import me.tbsten.katachi.filecontent.internal.declareContentFileConstraint

internal const val JSON_FILE_SCHEMA_NAME: String = "jsonFileSchema"

// The one way every `jsonFileSchema(...)` overload declares its constraint: the schema is loaded once per run, each
// `.json` file is parsed, and what the validator reports becomes the violations.
internal fun declareJsonFileSchema(scope: FileConstraintScope, name: String?, source: JsonSchemaSource, declaredAt: DeclarationSite) {
    val constraint = contentFileConstraint(JSON_FORMAT, ::parseJson) { subject -> schemaChecker(source.load(subject)) }
    // A schema check is written with parentheses, which is how a message about it writes the block.
    declareContentFileConstraint(scope, JSON_FILE_SCHEMA_NAME, name, declaredAt, constraint, spelling = "$JSON_FILE_SCHEMA_NAME(...)")
}
