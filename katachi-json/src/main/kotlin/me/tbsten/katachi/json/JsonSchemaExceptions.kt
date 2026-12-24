package me.tbsten.katachi.json

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * A JSON Schema that `jsonFileSchema(...)` could not use.
 *
 * ## When it is thrown
 * - **While the definition is declared**, when the schema given as a value is not a valid JSON
 *   Schema.
 * - **By the check**, when the schema named by a URL or a project relative path cannot be read, is
 *   not JSON, or is not a valid JSON Schema. The check reports the constraint as unchecked
 *   (`UncheckedFileConstraint`) with this exception as its cause, instead of passing every file.
 *
 * ## What katachi cannot use
 * Besides a schema that is simply wrong: a `$schema` of a draft katachi does not read, a `$ref` to
 * another file or URL, and a `pattern` that only JavaScript accepts. `jsonFileSchema` lists them.
 *
 * ## Example 1: a schema that cannot be fetched
 * ```kt
 * jsonFileSchema("https://example.invalid/schema.json") // the check reports KatachiJsonSchemaException
 * ```
 *
 * ## Example 2: read it from the result of the check
 * ```kt
 * val cause = projectArchitecture.validate(fileSystem, FileConstraintCheck())
 *     .filterIsInstance<UncheckedFileConstraint>().single().cause
 *     .shouldBeInstanceOf<KatachiJsonSchemaException>()
 * cause.source shouldBe "https://example.invalid/schema.json"
 * ```
 *
 * ## Example 3: a schema value that is not a schema
 * ```kt
 * shouldThrow<KatachiJsonSchemaException> {
 *     architecture {
 *         "Config".role {
 *             layout { "config".jsonFile() }
 *             jsonFileSchema(Json.parseToJsonElement("""{ "type": 12 }"""))
 *         }
 *     }
 * }.source shouldBe "the given schema"
 * ```
 *
 * @property source what the schema was asked for: a URL, a project relative path or `the given schema`.
 * @property problem what went wrong with it.
 * @property declaredAt the line that declared the schema.
 */
@ExperimentalKatachiApi
public class KatachiJsonSchemaException internal constructor(
    public val source: String,
    public val problem: String,
    public val declaredAt: DeclarationSite,
    cause: Throwable? = null,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("The JSON Schema $source declared at $declaredAt cannot be used.")
        append(problem)
    },
    cause = cause,
)
