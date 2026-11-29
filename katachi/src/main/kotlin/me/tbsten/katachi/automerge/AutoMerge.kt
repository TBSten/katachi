package me.tbsten.katachi.automerge

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.dsl.MetadataKey
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.metadata

/**
 * Whether a change that touches only this group or role may be merged without a human review,
 * written in the definition itself and read by [AutoMergeJudge].
 *
 * Absent means `false`: a role nobody marked always needs a review. A role takes its own value,
 * else the nearest group's that has one, so `false` on a role turns off a `true` its group wrote.
 * Names passed as `--arg allow=` are counted as `true` on top of what is written here.
 *
 * ## Example 1: let changes to the docs and to the CI through
 * ```kt
 * import me.tbsten.katachi.automerge.autoMerge
 *
 * val projectArchitecture = architecture {
 *     "Docs".group {
 *         autoMerge = true
 *         "Guide".role { layout { "docs" / "**" / "*.md".file() } }
 *     }
 *     "Ci".group {
 *         autoMerge = true
 *         "Workflow".role { layout { ".github" / "workflows" / "*.yml".file() } }
 *         "ReleaseWorkflow".role {
 *             autoMerge = false // releases always get a review
 *             layout { ".github" / "workflows" / "publish.yml".file() }
 *         }
 *     }
 * }
 * ```
 *
 * @see AutoMergeJudge
 */
@ExperimentalKatachiApi
public val AutoMerge: MetadataKey<Boolean> = metadata()

/**
 * Sets [AutoMerge] on a group: every role of the group takes it, unless the role writes its own.
 *
 * ## Example 1: every role of the group needs no review
 * ```kt
 * "Docs".group {
 *     autoMerge = true
 *     "Guide".role { layout { "docs" / "**" / "*.md".file() } }
 * }
 * ```
 *
 * @see AutoMergeJudge
 */
@ExperimentalKatachiApi
public var GroupScope.autoMerge: Boolean? by AutoMerge

/**
 * Sets [AutoMerge] on a role. Left out, the role takes the nearest group's, else `false`.
 *
 * ## Example 1: one role that needs no review
 * ```kt
 * "Changelog".role {
 *     autoMerge = true
 *     layout { "CHANGELOG.md".file() }
 * }
 * ```
 *
 * @see AutoMergeJudge
 */
@ExperimentalKatachiApi
public var RoleScope.autoMerge: Boolean? by AutoMerge
// KATACHI-518 test: flip step 2
