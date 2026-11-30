package me.tbsten.katachi.test.architecture.processor.reviewlevel

import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.dsl.MetadataKey
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.metadata

/**
 * How closely a change to a group or role of this repository needs a human review, read by [ReviewLevelJudge].
 *
 * Only this repository's own CI uses it (KATACHI-518): katachi does not ship it to its users.
 * A change takes the strictest level among the roles it touches.
 */
enum class ReviewLevel {
    /** The change may be merged without a human review. */
    Skip,

    /** The change needs a human review. A role nobody marked is at this level. */
    Required,
}

/** The [ReviewLevel] written on a group or a role. Absent means [ReviewLevel.Required]. */
val ReviewLevelMetadata: MetadataKey<ReviewLevel> = metadata()

/** Every role of the group takes it, unless the role writes its own. */
var GroupScope.reviewLevel: ReviewLevel? by ReviewLevelMetadata

/** Left out, the role takes the nearest group's, else [ReviewLevel.Required]. */
var RoleScope.reviewLevel: ReviewLevel? by ReviewLevelMetadata

/** A role's own value wins over its groups', and a nearer group's over a farther one's. */
fun reviewLevelOf(role: Role, allGroups: List<Group>): ReviewLevel =
    role[ReviewLevelMetadata]
        ?: allGroups
            .filter { role.groupPath.take(it.path.size) == it.path }
            .sortedByDescending { it.path.size }
            .firstNotNullOfOrNull { it[ReviewLevelMetadata] }
        ?: ReviewLevel.Required
