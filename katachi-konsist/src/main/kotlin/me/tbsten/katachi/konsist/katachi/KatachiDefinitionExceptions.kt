package me.tbsten.katachi.konsist.katachi

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.dsl.DeclarationSite

/**
 * Arguments of [katachiDefinition] that cannot name a package, a directory or a file, all of them at once.
 *
 * The values end up in paths and in file name patterns of the group's layouts, so one that is
 * not path-shaped would declare roles covering nothing, and the files that should have been
 * theirs would be reported as covered by no role. Every argument is checked before this is
 * thrown, so one run lists each wrong value instead of stopping at the first.
 *
 * ## Example 1: catch a package that is a path, and a file name that ends in .kt
 * ```kt
 * val failure = shouldThrow<KatachiInvalidDefinitionArgumentException> {
 *   architecture { katachiDefinition(rootPackage = "com/example", group = { fileName = "Group.kt" }) }
 * }
 * failure.problems.map { it.argument } shouldBe listOf("rootPackage", "group.fileName")
 * ```
 *
 * @property problems every argument that was rejected, in the order of the call. Never empty.
 * @property declaredAt where the call was written.
 */
@ExperimentalKatachiApi
public class KatachiInvalidDefinitionArgumentException internal constructor(
    /** Every argument that was rejected, in the order of the call. Never empty. */
    public val problems: List<Problem>,
    /** Where the call was written. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("Invalid arguments of katachiDefinition declared at $declaredAt (${problems.size} found).")
        for (problem in problems) {
            appendLine("  - ${problem.argument} = \"${problem.value}\": it has to be ${problem.expected}.")
        }
        appendLine("They end up in the layouts of the roles katachiDefinition declares.")
        append("Change them at $declaredAt.")
    },
) {
    /**
     * One rejected argument of [katachiDefinition].
     *
     * ## Example 1: read what was wrong
     * ```kt
     * val problem = failure.problems.first()
     * problem.argument shouldBe "rootPackage"
     * ```
     *
     * @property argument the name of the argument, as written in the call.
     * @property value the rejected value, as written.
     * @property expected what the argument has to look like.
     */
    @ExperimentalKatachiApi
    public class Problem internal constructor(
        /** The name of the argument, as written in the call. */
        public val argument: String,
        /** The rejected value, as written. */
        public val value: String,
        /** What the argument has to look like. */
        public val expected: String,
    )
}
