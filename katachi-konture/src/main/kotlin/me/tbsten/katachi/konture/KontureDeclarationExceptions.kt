package me.tbsten.katachi.konture

import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * A `konture { }` block that declared no rule.
 *
 * A block that never calls [KontureConstraintScope.files], [KontureConstraintScope.classes],
 * [KontureConstraintScope.functions] or [KontureConstraintScope.properties] has nothing to
 * evaluate, which is indistinguishable in a report from a rule everything satisfies. Since this
 * backend can count its own rules, it says so instead of returning a green answer nobody asked
 * for.
 *
 * ## Example 1: catch a block that forgot to say what it wants
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKontureNoExpectationException>()
 * cause.declaredAt.fileName shouldBe "ProjectArchitecture.kt"
 * ```
 *
 * @property role the qualified name of the role whose layout the constraint was written in.
 * @property constraintName what the constraint was called: `konture` for a block written without a name.
 * @property declaredAt where the constraint was written.
 */
public class KatachiKontureNoExpectationException internal constructor(
    /** The qualified name of the role whose layout the constraint was written in. */
    public val role: String,
    /** What the constraint was called: the name it was given, or `konture` for a block written without one. */
    public val constraintName: String?,
    /** Where the constraint was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "Konture constraint ${namedFileConstraint(constraintName, declaredAt)} of role " +
                "\"$role\" declares no rule.",
        )
        appendLine(
            "A block that asks for nothing rejects nothing, which reads in a report exactly " +
                "like a rule every file satisfies. Katachi refuses to answer rather than let " +
                "the two look the same.",
        )
        append(
            "Write files { }, classes { }, functions { } or properties { } inside the block " +
                "at $declaredAt.",
        )
    },
)

/**
 * A `konture { }` constraint that covers files, none of which Konture can parse.
 *
 * Konture parses only files whose name ends in `.kt`; `.kts` scripts are skipped. A constraint
 * covering, say, only `build.gradle.kts` would see nothing and pass, so it is reported instead.
 *
 * A constraint covering **no** files at all is a different thing and is not an error: that is
 * a place waiting to fill up, and the layout check already treats it as normal.
 *
 * ## Example 1: catch a rule written over files Konture cannot read
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKontureNoKotlinFilesException>()
 * cause.given shouldBe 1
 * ```
 *
 * @property role the qualified name of the role whose layout the constraint was written in.
 * @property constraintName what the constraint was called: `konture` for a block written without a name.
 * @property declaredAt where the constraint was written.
 * @property given how many files the constraint covered.
 */
public class KatachiKontureNoKotlinFilesException internal constructor(
    /** The qualified name of the role whose layout the constraint was written in. */
    public val role: String,
    /** What the constraint was called: the name it was given, or `konture` for a block written without one. */
    public val constraintName: String?,
    /** Where the constraint was written. */
    public val declaredAt: DeclarationSite,
    /** How many files the constraint covered, none of which Konture parses. */
    public val given: Int,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "Konture constraint ${namedFileConstraint(constraintName, declaredAt)} of role " +
                "\"$role\" covers $given ${if (given == 1) "file" else "files"}, none of them " +
                "a .kt file Konture can parse.",
        )
        appendLine(
            "Konture 1.0.1 parses .kt files only, .kts scripts included in what it skips, so " +
                "this block would be asked of an empty graph and pass without looking at " +
                "anything.",
        )
        append(
            "Point the constraint at Kotlin sources, or write it as a plain `fileConstraint { }` " +
                "that reads the files itself.",
        )
    },
)

/**
 * Konture refused one of the rules in a `konture { }` block before evaluating it.
 *
 * Konture checks the shape of a rule when it runs it: a `files { }` without a `should()` is an
 * `AssertionError` rather than an empty result. katachi turns that into this exception so that
 * the report names the constraint, the role and the suite, and so that "refused before it
 * looked" cannot be read as "looked and found nothing".
 *
 * ## Example 1: catch a rule that never said what it wants
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKontureRuleRefusedException>().suite shouldBe "files"
 * ```
 *
 * @property role the qualified name of the role whose layout the constraint was written in.
 * @property constraintName what the constraint was called: `konture` for a block written without a name.
 * @property declaredAt where the constraint was written.
 * @property suite which kind of rule was refused: `files`, `classes`, `functions` or `properties`.
 */
public class KatachiKontureRuleRefusedException internal constructor(
    /** The qualified name of the role whose layout the constraint was written in. */
    public val role: String,
    /** What the constraint was called: the name it was given, or `konture` for a block written without one. */
    public val constraintName: String?,
    /** Where the constraint was written. */
    public val declaredAt: DeclarationSite,
    /** Which kind of rule was refused: `files`, `classes`, `functions` or `properties`. */
    public val suite: String,
    cause: AssertionError,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "Konture refused the $suite rule of constraint " +
                "${namedFileConstraint(constraintName, declaredAt)} of role \"$role\" " +
                "declared at $declaredAt: ${cause.firstLine()}",
        )
        appendLine("The rule was refused before it looked at a file, so nothing has been checked.")
        append("End the rule with should() followed by at least one assertion.")
    },
    cause = cause,
)

private fun namedFileConstraint(constraintName: String?, declaredAt: DeclarationSite): String =
    constraintName?.let { "\"$it\"" } ?: "declared at $declaredAt"

private fun Throwable.firstLine(): String = toString().lineSequence().first()
