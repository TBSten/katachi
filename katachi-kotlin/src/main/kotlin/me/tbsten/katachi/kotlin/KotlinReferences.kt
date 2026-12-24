package me.tbsten.katachi.kotlin

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.KatachiDsl
import me.tbsten.katachi.kotlin.internal.KotlinReferencesConstraint

/**
 * Says which roles the Kotlin files of this place may refer to, judged by what each written name resolves to.
 *
 * A name is followed to the file that declares it, and that file to its role. So a rule holds
 * whether the name is imported, written in full, or reached with no import at all from the same
 * package, and two classes of one simple name in two roles are told apart. A file no role
 * allows, and a name that resolves into a library or the JDK, are not what this rule is about.
 *
 * **Prototype.** The names of this DSL are provisional, and the engine behind it is loaded from
 * the system property `katachi.kotlin.engine.classpath` rather than set up by the Gradle plugin.
 *
 * ## Example 1: a view model must not reach a repository implementation
 * ```kt
 * architecture {
 *     "ui".group {
 *         "ViewModel".role {
 *             layout { mainSourceSet / kotlin / "**" / "*ViewModel".ktFile() }
 *             kotlinReferences {
 *                 deny("data.RepositoryImpl")
 *             }
 *         }
 *     }
 *     "data".group {
 *         "RepositoryImpl".role { layout { mainSourceSet / kotlin / "**" / "*RepositoryImpl".ktFile() } }
 *     }
 * }
 * ```
 *
 * ## Example 2: a use case may refer to its own role and the domain model only, and only its signatures are read
 * ```kt
 * "UseCase".role {
 *     layout { mainSourceSet / kotlin / "**" / "*UseCase".ktFile() }
 *     kotlinReferences(reach = KotlinReferenceReach.Signatures) {
 *         allowOnly("domain.Model")
 *     }
 * }
 * ```
 *
 * @param scope how far below the surrounding directory block the rule reaches.
 * @param reach how far into each file its names are followed. [KotlinReferenceReach.Bodies], the default, costs about
 *   what compiling the front end of those files costs.
 * @param block the rule, in the words of [KotlinReferencesScope].
 * @see KotlinReferencesScope
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun kotlinReferences(
    scope: FileConstraintRange = FileConstraintRange.Subtree,
    reach: KotlinReferenceReach = KotlinReferenceReach.Bodies,
    block: KotlinReferencesScope.() -> Unit,
) {
    fileConstraintScope.fileConstraint(name = CONSTRAINT_NAME, scope = scope, check = KotlinReferencesConstraint(reach, block))
}

private const val CONSTRAINT_NAME: String = "kotlinReferences"

/**
 * How far into a file `kotlinReferences { }` follows its names.
 *
 * ## Example 1: follow only what the declarations promise
 * ```kt
 * kotlinReferences(reach = KotlinReferenceReach.Signatures) {
 *     deny("data.RepositoryImpl")
 * }
 * ```
 *
 * @see kotlinReferences
 */
@ExperimentalKatachiApi
public enum class KotlinReferenceReach {
    /** Imports and the types written in declarations: supertypes, parameters, return and property types, annotations. */
    Signatures,

    /** [Signatures], and every name in a body, an initializer or a default value. */
    Bodies,
}

/**
 * The words of a `kotlinReferences { }` block: the roles the covered files may or may not refer to.
 *
 * A role is named by its qualified name, the groups around it joined with `.` (`data.RepositoryImpl`).
 * A file always may refer to the files of its own role.
 *
 * ## Example 1: forbid two roles
 * ```kt
 * kotlinReferences {
 *     deny("data.RepositoryImpl", "data.Dao")
 * }
 * ```
 *
 * @see kotlinReferences
 */
@ExperimentalKatachiApi
@KatachiDsl
public class KotlinReferencesScope internal constructor() {
    internal val denied: MutableSet<String> = LinkedHashSet()

    internal var allowed: MutableSet<String>? = null

    /** The covered files must not refer to a declaration in a file of any of [roles]. */
    public fun deny(vararg roles: String) {
        denied += roles
    }

    /**
     * The covered files may refer to the files of their own role and of [roles], and to the files of no other role.
     *
     * Called more than once, the lists add up.
     */
    public fun allowOnly(vararg roles: String) {
        allowed = (allowed ?: LinkedHashSet()).also { it += roles }
    }
}
