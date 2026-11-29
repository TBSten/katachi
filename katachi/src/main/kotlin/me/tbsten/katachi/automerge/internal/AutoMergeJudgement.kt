package me.tbsten.katachi.automerge.internal

import me.tbsten.katachi.automerge.AutoMerge
import me.tbsten.katachi.automerge.AutoMergeVerdict
import me.tbsten.katachi.automerge.KatachiUnknownAutoMergeAllowException
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.Role

/**
 * What [judgeAutoMerge] reads from a diff: the roles it touched and the files no role owns.
 *
 * A changed file under an ignored directory counts for the role whose `ignore()` leaves the directory out
 * ([ignoringRoles]); only one no role ignores ([unownedIgnoredFileCount]) needs a review on its own.
 */
internal class AutoMergeInput(
    val changedRoles: List<Role>,
    val noRoleFileCount: Int = 0,
    val noRoleDeletedFileCount: Int = 0,
    val ignoringRoles: List<Role> = emptyList(),
    val unownedIgnoredFileCount: Int = 0,
)

internal fun judgeAutoMerge(
    architecture: Architecture,
    input: AutoMergeInput,
    allow: List<String> = emptyList(),
): AutoMergeVerdict {
    val allowed = allowedNames(architecture, allow)
    val touched = (input.changedRoles + input.ignoringRoles).distinct()
    val reasons = buildList {
        if (input.noRoleFileCount > 0) add("${input.noRoleFileCount} changed file(s) belong to no role.")
        if (input.noRoleDeletedFileCount > 0) add("${input.noRoleDeletedFileCount} deleted file(s) belonged to no role.")
        if (input.unownedIgnoredFileCount > 0) add("${input.unownedIgnoredFileCount} changed file(s) are under an ignored directory no role owns.")
        if (touched.isEmpty()) add("No role changed.")
        for (role in touched) {
            if (!isAutoMergeable(architecture, role, allowed)) add("${role.qualifiedName} is not marked autoMerge.")
        }
    }
    return AutoMergeVerdict(
        shouldReview = reasons.isNotEmpty(),
        changedRoles = touched.map { it.qualifiedName },
        reasons = reasons,
    )
}

private fun allowedNames(architecture: Architecture, allow: List<String>): Set<String> {
    val known = architecture.allGroups.map { it.qualifiedName } + architecture.allRoles.map { it.qualifiedName }
    return allow.map { it.trim() }.filter { it.isNotEmpty() }.onEach { name ->
        if (name !in known) throw KatachiUnknownAutoMergeAllowException(name, known)
    }.toSet()
}

// A role's own value wins over its groups', and a nearer group's over a farther one's.
private fun isAutoMergeable(architecture: Architecture, role: Role, allowed: Set<String>): Boolean {
    val ancestors = architecture.allGroups
        .filter { role.groupPath.take(it.path.size) == it.path }
        .sortedByDescending { it.path.size }
    if (role.qualifiedName in allowed || ancestors.any { it.qualifiedName in allowed }) return true
    return role[AutoMerge] ?: ancestors.firstNotNullOfOrNull { it[AutoMerge] } ?: false
}
