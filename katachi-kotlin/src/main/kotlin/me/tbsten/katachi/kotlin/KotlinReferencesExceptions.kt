package me.tbsten.katachi.kotlin

import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineLoader

/**
 * A `kotlinReferences { }` block that says nothing.
 *
 * A block with neither `deny` nor `allowOnly` rejects nothing, which reads in a report exactly
 * like a rule every file satisfies, so it is refused instead.
 *
 * ## Example 1: catch a block that forgot its rule
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKotlinReferencesNoRuleException>()
 * cause.role shouldBe "ui.ViewModel"
 * ```
 *
 * @property role the qualified name of the role the block was written in.
 * @property declaredAt where the block was written.
 */
public class KatachiKotlinReferencesNoRuleException internal constructor(
    /** The qualified name of the role the block was written in. */
    public val role: String,
    /** Where the block was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = """
        kotlinReferences { } of role "$role" declared at $declaredAt calls neither deny nor allowOnly.
        A block that asks for nothing rejects nothing, which reads in a report exactly like a rule every file satisfies.
        Name the roles at $declaredAt with deny("...") or allowOnly("..."), or remove the block.
    """.trimIndent(),
)

/**
 * A `kotlinReferences { }` block names a role the definition does not declare.
 *
 * A misspelt role matches no file, so the rule would pass without rejecting anything.
 *
 * ## Example 1: catch a misspelt role
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKotlinReferencesUnknownRoleException>()
 * cause.unknown shouldBe listOf("data.RepositoryImpls")
 * ```
 *
 * @property role the qualified name of the role the block was written in.
 * @property unknown the names written that no role has.
 * @property known the qualified names of the roles the definition declares.
 * @property declaredAt where the block was written.
 */
public class KatachiKotlinReferencesUnknownRoleException internal constructor(
    /** The qualified name of the role the block was written in. */
    public val role: String,
    /** The names written that no role has. */
    public val unknown: List<String>,
    /** The qualified names of the roles the definition declares. */
    public val known: List<String>,
    /** Where the block was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "kotlinReferences { } of role \"$role\" declared at $declaredAt names " +
                "${unknown.joinToString { "\"$it\"" }}, which ${if (unknown.size == 1) "is no role" else "are no roles"} " +
                "of this definition.",
        )
        appendLine("A role that does not exist owns no file, so the rule would pass without rejecting anything.")
        append("Write a role's qualified name, its groups joined with '.'. The roles declared are: ${known.joinToString()}.")
    },
)

/**
 * A `kotlinReferences { }` block was asked, and the run has no Kotlin engine to resolve names with.
 *
 * The engine is not a dependency of `katachi-kotlin`: its jars cannot share a classpath with
 * Konsist, so the build resolves them apart and names them in a system property.
 *
 * ## Example 1: catch a build that did not set the engine up
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKotlinEngineMissingException>()
 * cause.property shouldBe "katachi.kotlin.engine.classpath"
 * ```
 *
 * @property role the qualified name of the role the block was written in.
 * @property declaredAt where the block was written.
 * @property property the system property the engine's classpath is read from.
 */
public class KatachiKotlinEngineMissingException internal constructor(
    /** The qualified name of the role the block was written in. */
    public val role: String,
    /** Where the block was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = """
        kotlinReferences { } of role "$role" declared at $declaredAt needs the Kotlin engine, and the system property "${KotlinEngineLoader.CLASSPATH_PROPERTY}" is not set.
        The engine resolves names with the Kotlin Analysis API, whose jars cannot share a classpath with Konsist, so katachi-kotlin loads them from that property in a class loader of their own.
        Resolve katachi-kotlin-engine in a configuration of its own and pass its files to the test task as that property.
    """.trimIndent(),
) {
    /** The system property the engine's classpath is read from. */
    public val property: String get() = KotlinEngineLoader.CLASSPATH_PROPERTY
}
