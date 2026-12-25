package me.tbsten.katachi.dsl

import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.internal.CUSTOM_KIND_SPELLING
import me.tbsten.katachi.dsl.internal.oneLine

/**
 * A constraint was given a name katachi cannot print on one line.
 *
 * ## Example 1: catch a constraint name holding a line break
 * ```kt
 * shouldThrow<KatachiFileConstraintNameException> {
 *     architecture {
 *         "UseCase".role {
 *             fileConstraint("has an invoke\nfunction") { emptyList() }
 *             layout { "useCase" { } }
 *         }
 *     }
 * }.declaredAt.fileName shouldBe "ProjectArchitecture.kt"
 * ```
 */
public class KatachiFileConstraintNameException internal constructor(
    /** The rejected name, as written. */
    public val name: String,
    /** Where the constraint was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("Invalid constraint name \"${oneLine(name)}\" declared at $declaredAt.")
        appendLine(
            "A constraint name is printed on one line of a report block, so it must hold at " +
                "least one non-whitespace character and no line break.",
        )
        append(
            "Shorten it, or leave the name out and let the declaration site name the " +
                "constraint instead.",
        )
    },
)

/**
 * A role declared a constraint but no `layout { }` to evaluate it over.
 *
 * A role with no layout matches no files, so the constraint could never run. A role whose layout
 * currently matches nothing is **not** rejected: that is a place waiting to fill up.
 *
 * ## Example 1: catch a constraint that has nothing to be about
 * ```kt
 * shouldThrow<KatachiFileConstraintWithoutLayoutException> {
 *     architecture {
 *         "domain".group {
 *             "UseCase".role { fileConstraint("has an invoke function") { emptyList() } }
 *         }
 *     }
 * }.role shouldBe "UseCase"
 * ```
 */
public class KatachiFileConstraintWithoutLayoutException internal constructor(
    /** The name of the role the constraint was written on. */
    public val role: String,
    /** Where the first constraint of that role was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("Role \"$role\" declares a constraint at $declaredAt but no `layout { }`.")
        appendLine(
            "A constraint is evaluated over the files the layout around it matched, so a role " +
                "that declares no layout has no files for it to be about and it could never run.",
        )
        append(
            "Add a `layout { }` to this role, or move the constraint to the role that owns " +
                "those files.",
        )
    },
)

/**
 * A role declared two constraints of the same name.
 *
 * The report and the baseline tell the constraints of a role apart by name alone, so two of one
 * name share their baseline entries: a violation recorded against one holds back a new violation
 * of the other. A `konsist { }` or `konture { }` written without a name is named after its kind
 * (`"konsist"`, `"konture"`), so two unnamed blocks of one kind on one role are refused too. Two
 * `ktFileContent { }` are not refused here: a role holds one, whatever its name, and
 * `ktFileContent` refuses a second one itself.
 *
 * The same declaration reached twice, as a loop in a `layout { }` does, is one constraint and is
 * not refused, and so is one [FileConstraint] object handed to two places under one name. Written
 * on a role, this is thrown while `architecture { }` is evaluated. Written inside a `layout { }`,
 * it is thrown when the layout is evaluated, because `layout { }` is deferred.
 *
 * ## Example 1: catch two constraints of one role sharing a name
 * ```kt
 * shouldThrow<KatachiDuplicateFileConstraintNameException> {
 *     architecture {
 *         "UseCase".role {
 *             fileConstraint("is public") { emptyList() }
 *             fileConstraint("is public") { emptyList() }
 *             layout { "useCase" { "*.kt".file() } }
 *         }
 *     }
 * }.name shouldBe "is public"
 * ```
 */
public class KatachiDuplicateFileConstraintNameException internal constructor(
    /** The qualified name of the role, as the report prints it (`domain.UseCase`). */
    public val role: String,
    /** The name both constraints have. */
    public val name: String,
    /**
     * The kind of the first constraint, as it is written: `konsist { }`, `konture { }`,
     * `ktFileContent { }`, a format block such as `jsonFileContent { }` or `jsonFileSchema(...)`, or
     * `fileConstraint { }` for any other.
     */
    public val firstKind: String,
    /**
     * The kind of the second constraint, spelled as
     * [firstKind][KatachiDuplicateFileConstraintNameException.firstKind] is.
     */
    public val kind: String,
    /** Where the first constraint was written. */
    public val firstDeclaredAt: DeclarationSite,
    /** Where the second constraint was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "Role \"$role\" declares two constraints named \"${oneLine(name)}\": $firstKind at " +
                "$firstDeclaredAt and $kind at $declaredAt.",
        )
        appendLine(
            "The report and the baseline tell the constraints of a role apart by name, so a " +
                "violation recorded against one would hold back a new violation of the other.",
        )
        append("Give each a distinct name, as in ${namedSpellingOf(kind)}.")
        val unnamedKind = "$name { }"
        if (kind == unnamedKind || firstKind == unnamedKind) {
            append(" A $unnamedKind written without a name is named \"$name\".")
        }
    },
)

private fun namedSpellingOf(kind: String): String =
    if (kind == CUSTOM_KIND_SPELLING) "fileConstraint(\"<what it checks>\") { ... }" else "\"<what it checks>\".$kind"
