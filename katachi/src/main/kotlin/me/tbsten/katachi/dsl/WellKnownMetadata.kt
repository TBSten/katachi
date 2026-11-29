package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import org.intellij.lang.annotations.Language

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
 * Display name of a group or a role.
 *
 * Absent when it was not written. The fallback is the reader's: a documentation processor
 * shows `role[Title] ?: role.name`, because "the identifier will do" is a decision about how
 * documentation reads, not a property of the declaration.
 *
 * ## Example 1: read a declared display name, falling back to the identifier
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role { title = "Use case" }
 *         "Repository".role { }
 *     }
 * }
 * arch.allRoles.map { it[Title] ?: it.name } shouldContainExactly
 *     listOf("Use case", "Repository")
 * ```
 */
@ExperimentalKatachiApi
public val Title: MetadataKey<String> = metadata()


/**
 * Sets [Title] on a group: its display name. `null` when it was not written; the generated
 * documentation then shows the group name.
 *
 * ## Example 1: give a group a display name
 * ```kt
 * import me.tbsten.katachi.dsl.title
 *
 * "domain".group {
 *     title = "Domain"
 * }
 * ```
 */
@get:Language("markdown")
@set:Language("markdown")
@OptIn(ExperimentalKatachiApi::class)
public var GroupScope.title: String? by Title

/**
 * Sets [Title] on a role: its display name. `null` when it was not written; the generated
 * documentation then shows the role name.
 *
 * ## Example 1: give a role a display name
 * ```kt
 * import me.tbsten.katachi.dsl.title
 *
 * "UseCase".role {
 *     title = "Use case"
 * }
 * ```
 */
@get:Language("markdown")
@set:Language("markdown")
@OptIn(ExperimentalKatachiApi::class)
public var RoleScope.title: String? by Title

/**
 * One paragraph describing what a role is for.
 *
 * ## Example 1: read the summary of a role
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role { summary = "A single app-specific behavior that happens on a screen" }
 *     }
 * }
 * arch.allRoles.single()[Summary] shouldBe "A single app-specific behavior that happens on a screen"
 * ```
 */
@ExperimentalKatachiApi
public val Summary: MetadataKey<String> = metadata()


/**
 * Sets [Summary] on a group: one paragraph describing what the group is for.
 *
 * ## Example 1: describe a group in one line
 * ```kt
 * import me.tbsten.katachi.dsl.summary
 *
 * "domain".group {
 *     summary = "The rules of the product, with nothing about how they are delivered"
 * }
 * ```
 */
@get:Language("markdown")
@set:Language("markdown")
@OptIn(ExperimentalKatachiApi::class)
public var GroupScope.summary: String? by Summary

/**
 * Sets [Summary] on a role: one paragraph describing what the role is for.
 *
 * ## Example 1: describe a role in one line
 * ```kt
 * import me.tbsten.katachi.dsl.summary
 *
 * "UseCase".role {
 *     summary = "A single app-specific behavior that happens on a screen"
 * }
 * ```
 */
@get:Language("markdown")
@set:Language("markdown")
@OptIn(ExperimentalKatachiApi::class)
public var RoleScope.summary: String? by Summary

/**
 * Free-form Markdown about a role: what it is, what it may do, what it may not.
 *
 * The pair to [Summary], and the division of labour between them is where each one is
 * rendered. [Summary] is one line in a table cell — a group's README lists its roles as
 * `| Role | Summary |` — so a paragraph break would break the table. This one is the body of the
 * role's own page, where a paragraph break is just a paragraph break.
 *
 * The value is kept exactly as written, newlines included. katachi decides where the text is
 * placed, never what is inside it: a fixed set of sections (`## What it may do` and the rest)
 * would be right for one team and wrong for the next, so the sections are the writer's.
 *
 * ## Example 1: read the free-form body of a role
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role {
 *             summary = "A single app-specific behavior that happens on a screen"
 *             description = """
 *                 The UI calls use cases only; it never touches a repository directly.
 *
 *                 ### What it may do
 *                 - Spanning more than one repository
 *             """.trimIndent()
 *         }
 *     }
 * }
 * arch.allRoles.single()[Description].orEmpty().lines().first() shouldBe
 *     "The UI calls use cases only; it never touches a repository directly."
 * ```
 */
@ExperimentalKatachiApi
public val Description: MetadataKey<String> = metadata()


/**
 * Sets [Description] on a group: free-form Markdown about what it is, what belongs in it, and
 * what does not.
 *
 * Write [summary] for the one line, and this for everything that needs more room. The text is
 * kept exactly as written, newlines included, and katachi adds no structure of its own.
 *
 * ## Example 1: write what does not belong in a group
 * ```kt
 * import me.tbsten.katachi.dsl.description
 *
 * "domain".group {
 *     description = """
 *         ### What does not belong here
 *         - Anything about how the product is delivered
 *     """.trimIndent()
 * }
 * ```
 */
@get:Language("markdown")
@set:Language("markdown")
@OptIn(ExperimentalKatachiApi::class)
public var GroupScope.description: String? by Description

/**
 * Sets [Description] on a role: free-form Markdown about what it is, what it may do, and what
 * it may not.
 *
 * Write [summary] for the one line that lands in a table cell, and this for everything that
 * needs more room. The text is kept exactly as written, newlines included, and katachi adds no
 * structure of its own: the headings inside are yours to choose.
 *
 * ## Example 1: write the free-form body of a role
 * ```kt
 * import me.tbsten.katachi.dsl.description
 *
 * "UseCase".role {
 *     description = "The UI calls use cases only; it never touches a repository directly."
 * }
 * ```
 */
@get:Language("markdown")
@set:Language("markdown")
@OptIn(ExperimentalKatachiApi::class)
public var RoleScope.description: String? by Description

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
