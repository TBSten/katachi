package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * Why a line of `ktFileContent { }` cannot match anything because of its modifiers: see
 * [KatachiKtFileContentModifierException].
 *
 * ## Example 1: tell which modifier mistake a definition made
 * ```kt
 * val error = shouldThrow<KatachiKtFileContentModifierException> {
 *     architecture { "UiState".role { layout { "*".ktFile() }; ktFileContent { allow(data, `interface`, fileName) } } }
 * }
 * error.problem shouldBe KtFileContentModifierProblem.NotApplicable
 * ```
 */
@ExperimentalKatachiApi
public enum class KtFileContentModifierProblem {
    /**
     * Two modifiers no declaration carries together, such as `allow(public, internal, ...)` or `allow(data, sealed, ...)`.
     *
     * It is refused only when every candidate of the line conflicts: `allow(public or internal, internal, ...)`
     * keeps the internal one and is not refused.
     */
    Conflicting,

    /**
     * A modifier only a class member can carry, written directly in the file.
     *
     * That is `override`, `protected`, `inner`, `companion`, or `abstract` / `open` on a fun, val or var.
     */
    OnlyInClassBody,

    /** A modifier the kind cannot carry, such as `` allow(data, `interface`, ...) `` or `` allow(const, `fun`, ...) ``, leaving no candidate. */
    NotApplicable,
}

/**
 * Which part of a `ktFileContent { }` line a pattern was written for: see
 * [KatachiKtFileContentPatternException].
 *
 * ## Example 1: tell which pattern of a definition could not be read
 * ```kt
 * val error = shouldThrow<KatachiKtFileContentPatternException> {
 *     architecture { "Screen".role { layout { "*".ktFile() }; ktFileContent { `import`("a..b") } } }
 * }
 * error.what shouldBe KtFileContentPatternKind.Import
 * ```
 */
@ExperimentalKatachiApi
public enum class KtFileContentPatternKind(internal val label: String) {
    /** The name of a declaration line: `` allow(`class`, "*ViewModel") ``. */
    Name("name"),

    /** A package line: `` `package`("com.example.**") ``. */
    Package("package"),

    /** An import line: `` `import`("kotlinx.coroutines.**") ``. */
    Import("import"),

    /** A property type, a parameter type or a return type: `` allow(`val`, "state").type("StateFlow<*>") ``. */
    Type("type"),

    /** The name of a parameter of a `fun` line, before its `:`: `` allow(`fun`, "find")("*Id: String") ``. */
    ParameterName("parameter name"),

    /** A `.superclass("...")`. */
    Superclass("superclass"),

    /** The receiver of an extension, between the kind and the name: `` allow(`fun`, "User", "to*") ``. */
    Receiver("receiver"),

    /** A name of `annotated(...)`, with its use-site target and arguments when written: `annotated("get:JvmName(*)")`. */
    Annotation("annotation"),

    /** What is between the parentheses of `annotated("Name(...)")` or `fileAnnotation("Name(...)")`. */
    AnnotationArguments("annotation arguments"),

    /** The default value of a parameter, after its `=`: `` allow(`fun`, "load")("force: Boolean = *") ``. */
    DefaultValue("default value"),

    /** A type parameter of `.typeParameters(...)`: `"reified T : Any"`. */
    TypeParameter("type parameter"),

    /** A context parameter of `.context(...)`: `"logger: Logger"`. */
    ContextParameter("context parameter"),

    /** The name of what a property delegates to, in `.delegatedBy("lazy")`. */
    Delegate("delegate"),

    /** A file annotation line: `fileAnnotation("Suppress")`. */
    FileAnnotation("file annotation"),

    /** A pattern of `.except(...)`. */
    Except("except"),
}
