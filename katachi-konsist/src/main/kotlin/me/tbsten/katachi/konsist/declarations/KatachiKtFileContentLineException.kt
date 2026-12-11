package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.konsist.declarations.internal.lineMessage

/**
 * A line of `ktFileContent { }` written in a way that cannot mean anything, raised while the definition is read.
 *
 * Examples are `.except(...)` on an allowed line, two `{ }`, a `typealias` in a class, and the rest
 * of [KtFileContentLineProblem].
 *
 * ## Example 1: catch `.except(...)` on a line that does not start with `not.`
 * ```kt
 * val error = shouldThrow<KatachiKtFileContentLineException> {
 *     architecture {
 *         "Screen".role {
 *             layout { "*Screen".ktFile() }
 *             ktFileContent { `import`("kotlin.**").except("kotlin.io.**") }
 *         }
 *     }
 * }
 * error.problem shouldBe KtFileContentLineProblem.ExceptWithoutNot
 * ```
 */
@ExperimentalKatachiApi
public class KatachiKtFileContentLineException internal constructor(
    /** What is wrong with the line. */
    public val problem: KtFileContentLineProblem,
    /** The line as katachi reads it, with the stand-in values filled in: `import kotlin.**`. */
    public val line: String,
    /** Where the line was written. */
    public val declaredAt: DeclarationSite,
    /**
     * The parameter the problem is about, without surrounding spaces, or `null` when the problem is not about one.
     * For a problem of a detail (`DetailWrittenTwice`, `DetailNotForKind`, `DetailModifiers`) it is the name of the
     * detail's call, such as `"setter"`.
     *
     * For [KtFileContentLineProblem.ParameterWithoutName] it is, for example, `"String"`.
     */
    public val parameter: String? = null,
) : KatachiDeclarationException(message = lineMessage(problem, line, declaredAt, parameter))
