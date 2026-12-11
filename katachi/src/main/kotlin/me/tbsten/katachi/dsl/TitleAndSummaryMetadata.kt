@file:JvmName("WellKnownMetadataKt")
@file:JvmMultifileClass

package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import org.intellij.lang.annotations.Language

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
