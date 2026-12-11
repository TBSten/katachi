@file:JvmName("WellKnownMetadataKt")
@file:JvmMultifileClass

package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import org.intellij.lang.annotations.Language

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
