@file:JvmName("WellKnownMetadataKt")
@file:JvmMultifileClass

package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * One concrete example of a role, as `example("GetUserUseCase", "Fetches a user")`.
 *
 * Name and description are separate arguments so that a description may contain anything, `...`
 * included. [description][RoleExample.description] is `null`, not an empty string, when it was left
 * out -- generated documentation then shows the name alone.
 *
 * ## Example 1: attach one concrete example to a role, with and without a description
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role {
 *             example("GetUserUseCase", "Fetches a user")
 *             example("SignOutUseCase")
 *         }
 *     }
 * }
 * arch.allRoles.single()[Examples] shouldContainExactly
 *     listOf(RoleExample("GetUserUseCase", "Fetches a user"), RoleExample("SignOutUseCase", null))
 * ```
 *
 * @property name the example itself, such as `GetUserUseCase`.
 * @property description one sentence about it, or `null` when it was left out.
 * @constructor Takes the name and, optionally, the description; `example(...)` builds one.
 */
public data class RoleExample(
    public val name: String,
    public val description: String? = null,
)

/**
 * Whether a group or a role is rendered into the generated documentation.
 *
 * Absent when it was not written, and absent means yes: a reader spells that as
 * `group[Documented] ?: true`. The value is also kept exactly as written — a role inside a
 * group that opted out has not opted out itself — so combining the two is the reader's job.
 *
 * ## Example 1: find the declarations that opted out
 * ```kt
 * val arch = architecture {
 *     "build".group {
 *         documented = false
 *         "GradleModule".role { documented = false }
 *     }
 *     "domain".group { "UseCase".role { } }
 * }
 * arch.allGroups.filterNot { it[Documented] ?: true }.map { it.name } shouldContainExactly
 *     listOf("build")
 * ```
 */
@ExperimentalKatachiApi
public val Documented: MetadataKey<Boolean> = metadata()

/**
 * Sets [Documented] on a group: `false` keeps the group out of the generated documentation. It
 * still takes part in the check. `null` when it was not written, which reads as `true`.
 *
 * The generated documentation leaves out everything inside the group with it: its roles and
 * nested groups, whatever they wrote themselves. The value itself is not copied onto them
 * (each keeps what it wrote, as all metadata does), so a processor of your own that reads it
 * walks up [Role.groupPath].
 *
 * ## Example 1: keep a group out of the documentation
 * ```kt
 * import me.tbsten.katachi.dsl.documented
 *
 * "build".group {
 *     documented = false
 * }
 * ```
 */
@OptIn(ExperimentalKatachiApi::class)
public var GroupScope.documented: Boolean? by Documented

/**
 * Sets [Documented] on a role: `false` keeps the role out of the generated documentation. It
 * still takes part in the check. `null` when it was not written, which reads as `true`.
 *
 * ## Example 1: keep a role out of the documentation
 * ```kt
 * import me.tbsten.katachi.dsl.documented
 *
 * "Generated".role {
 *     documented = false
 * }
 * ```
 */
@OptIn(ExperimentalKatachiApi::class)
public var RoleScope.documented: Boolean? by Documented

/**
 * The examples of a role, in the order `example()` added them.
 *
 * Absent rather than empty when `example()` was never called, so a reader writes
 * `role[Examples].orEmpty()`.
 *
 * ## Example 1: read the examples of a role
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role {
 *             example("GetUserUseCase", "Fetches a user")
 *             example("SignOutUseCase", "Signs the user out")
 *         }
 *     }
 * }
 * arch.allRoles.single()[Examples].orEmpty().map { it.name } shouldContainExactly
 *     listOf("GetUserUseCase", "SignOutUseCase")
 * ```
 */
@ExperimentalKatachiApi
public val Examples: MetadataKey<List<RoleExample>> = metadata()
