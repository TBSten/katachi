package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * Two templates chosen by the same run each declare a parameter of the same name, but with a
 * different type or a different default.
 *
 * A parameter's value arrives as `--arg <name>=...`, shared by every template of the run that
 * declares one under that name: across the templates of one run, a capture or a parameter is one
 * per name. Two declarations that only differ in type or default cannot both be "the" parameter
 * of that name: a `stringParameter()` and an `intParameter()` would
 * read the same `--arg` string two different ways, and two different defaults would leave one of
 * them silently unused whenever the run's `--arg` list leaves the value out.
 *
 * Thrown when the templates are generated or explained, not by `assert()`, the same way as
 * [KatachiTemplateParameterConflictException].
 *
 * ## Example 1: two templates disagree on a shared parameter's type
 * ```kt
 * import io.kotest.assertions.throwables.shouldThrow
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.dsl.template
 * import me.tbsten.katachi.processor.process
 * import me.tbsten.katachi.template.GenerateCodeFromTemplate
 *
 * val arch = architecture {
 *     "a".group {
 *         "A".role { layout { "a" / "A.kt".file()
 *             .template { val name by stringParameter(); "// $name" } } }
 *     }
 *     "b".group {
 *         "B".role { layout { "b" / "B.kt".file()
 *             .template { val name by intParameter(); "// $name" } } }
 *     }
 * }
 * val thrown = shouldThrow<KatachiTemplateParameterTypeConflictException> {
 *     arch.process(GenerateCodeFromTemplate, GenerateCodeFromTemplate.Args(template = listOf("a.A", "b.B"))).getOrThrow()
 * }
 * thrown.name shouldBe "name"
 * ```
 */
@ExperimentalKatachiApi
public class KatachiTemplateParameterTypeConflictException internal constructor(
    /** The name both parameters answer to. */
    public val name: String,
    /** The complete specifier (`--arg template=`) of the template this parameter was found on. */
    public val template: String,
    /** Where this parameter was declared. */
    public val declaredAt: DeclarationSite,
    /** This parameter's type: `String`, `Boolean`, `Int`, or the enum's simple name. */
    public val label: String,
    /** This parameter's default, spelled as `--arg` would take it, or `null` for none. */
    public val default: String?,
    /** The complete specifier of the template the first, conflicting declaration was found on. */
    public val conflictsWithTemplate: String,
    /** Where the first, conflicting declaration was declared. */
    public val conflictsWithDeclaredAt: DeclarationSite,
    /** The first, conflicting declaration's type. */
    public val conflictsWithLabel: String,
    /** The first, conflicting declaration's default, or `null` for none. */
    public val conflictsWithDefault: String?,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            """Parameter "$name" of template "$template" declared at $declaredAt """ +
                "(${label.asParameterSignature(default)}) conflicts with template " +
                """"$conflictsWithTemplate"'s parameter of the same name, declared at """ +
                "$conflictsWithDeclaredAt (${conflictsWithLabel.asParameterSignature(conflictsWithDefault)}).",
        )
        appendLine(
            "Both would receive their value as --arg $name=..., so a run could not give them the " +
                "type and default the other one expects.",
        )
        append("Give both declarations the same type and the same default, or rename one of them.")
    },
)

private fun String.asParameterSignature(default: String?): String = default?.let { "$this (default = $it)" } ?: this
