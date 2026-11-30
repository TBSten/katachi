package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * What is wrong with how a line of `ktFileContent { }` is written: see
 * [KatachiKtFileContentLineException].
 *
 * ## Example 1: tell which mistake a line made
 * ```kt
 * val error = shouldThrow<KatachiKtFileContentLineException> {
 *     architecture { "Screen".role { layout { "*".ktFile() }; ktFileContent { `import`("kotlin.**").except("kotlin.io.**") } } }
 * }
 * error.problem shouldBe KtFileContentLineProblem.ExceptWithoutNot
 * ```
 */
@ExperimentalKatachiApi
public enum class KtFileContentLineProblem {
    /** `.except(...)` on an allowed line, where it has no effect. */
    ExceptWithoutNot,

    /** `.except()` with no pattern. */
    ExceptWithoutNames,

    /** A `{ }` given both to `allow(...)` and to `.superclass(...)`. */
    BodyWrittenTwice,

    /** A `{ }` on a prohibited line, whose members are never looked at. */
    BodyOnProhibited,

    /** The parameters of a `fun` line written twice. */
    ParametersWrittenTwice,

    /**
     * A parameter of a `fun` line with no name: `("String")`, which has no `:`, or `(": String")`. A
     * parameter is written `"name: Type"`, and `"*: String"` accepts any name.
     */
    ParameterWithoutName,

    /** A parameter of a `fun` line with no type after its `:`: `("id:")`. `"id: *"` accepts any type. */
    ParameterWithoutType,

    /** A parameter with nothing after its `=`: `("force: Boolean =")`. `"force: Boolean = *"` accepts any default value. */
    ParameterWithoutDefaultValue,

    /** `.returns(...)` written twice. */
    ReturnTypeWrittenTwice,

    /** `actualsIn()` with no source set, or one that is blank or holds a `/`: name a source set, such as `"androidMain"`. */
    ActualsWithoutSourceSets,

    /** A detail such as `.context(...)`, `.kdoc()` or `.setter(...)` written twice on one line. */
    DetailWrittenTwice,

    /**
     * A detail no declaration of the line's kinds has: `.setter()` on a `val` line, `.primaryConstructor(...)` on a line of
     * `interface` or `object` only.
     */
    DetailNotForKind,

    /**
     * Modifiers a detail does not take: `.setter(...)` and `.primaryConstructor(...)` take one visibility, not an `or`,
     * `.optional()` or `annotated(...)`.
     */
    DetailModifiers,

    /** `.superclass()` with no name. */
    SuperclassWithoutNames,

    /** `annotated()` with no name. */
    AnnotatedWithoutNames,

    /**
     * A value written on a line of its own and never passed to `allow(...)` or `required(...)`.
     *
     * The value is a modifier or annotations (`annotated("Inject")` or `private` alone), a kind
     * (`` `class` `` alone), or `anythingElse`. A value made and not used, as in
     * `` mapOf("a" to `class`) ``, is refused too: make only the values a line is written with.
     */
    DanglingModifiers,

    /** `not.allow(..., anythingElse)`, which names nothing to prohibit. */
    AnythingElseAfterNot,

    /**
     * `annotated("X").optional()`: an annotation not written is not asked about already, so an
     * optional one would mean nothing.
     */
    OptionalAnnotation,

    /** `.optional()` on a value that is `.optional()` already: `suspend.optional().optional()`. */
    OptionalTwice,

    /**
     * `.optional()` on one side of an `or`, as in `internal.optional() or private`.
     *
     * Put `.optional()` on the whole `or` instead: `(internal or private).optional()`.
     */
    OptionalInsideOr,

    /**
     * A `.optional()` modifier on an `allow(..., anythingElse)` line, which lets any modifier it
     * does not write be there already.
     */
    OptionalOnAnythingElse,

    /**
     * A `.optional()` modifier on a `not.allow(...)` line, where it changes nothing.
     *
     * A `not.allow(...)` line prohibits what carries the modifiers it writes whatever else it
     * carries, so an optional one adds nothing.
     */
    OptionalAfterNot,

    /** `.count()` with neither a minimum nor a maximum, which asks for nothing. */
    CountWithoutBounds,

    /**
     * A `.count(...)` that no number of declarations satisfies: an empty range (`5..2`), a negative minimum, a minimum above
     * the maximum, or a maximum below one (`not.allow(...)` prohibits a declaration).
     */
    CountOutOfRange,

    /** A `.count(...)` on a `not.allow(...)` line, which prohibits every declaration it matches whatever their number. */
    CountOnProhibited,

    /** A value of one block's vocabulary used to write a line in another block, or after its block ended. */
    OutsideItsBlock,
}
