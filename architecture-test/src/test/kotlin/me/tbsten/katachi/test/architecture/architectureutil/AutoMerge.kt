package me.tbsten.katachi.test.architecture.architectureutil

import me.tbsten.katachi.dsl.Architecture

/**
 * What the diff report's JSON says about a pull request, as far as the auto-merge judge needs it.
 *
 * Read from `summary` of `build/katachi/diff/diff-report.json`: [changedRoles] is
 * `summary.changedRoles` (qualified names), the counts are the `summary.*FileCount` fields.
 */
data class DiffSummary(
    val changedRoles: List<String>,
    val noRoleFileCount: Int = 0,
    val noRoleDeletedFileCount: Int = 0,
    val ignoredFileCount: Int = 0,
)

/**
 * The answer of [judgeReview]. [reasons] says why in Japanese, one line each, for the log and the
 * label job.
 */
data class ReviewVerdict(
    val shouldReview: Boolean,
    val reasons: List<String>,
    val impactComponents: Set<ScopeOfImpactComponent>,
)

/** Components whose changes may be merged without a human review, until the answer DB says otherwise. */
val DefaultAutoMergeComponents: Set<ScopeOfImpactComponent> = setOf(
    ScopeOfImpactComponent.Docs,
    ScopeOfImpactComponent.CiAndDevSupport,
)

/**
 * Whether a pull request needs a human review. No file is read and nothing is written, so it is
 * the part to test.
 *
 * It is a review when any of these holds, and each one is a line of [ReviewVerdict.reasons]:
 * - a file belongs to no role, or is ignored (the architecture does not know what it touches)
 * - no role changed at all
 * - a changed role is not in [architecture]
 * - a changed role touches a component outside [allowed]
 */
fun judgeReview(
    summary: DiffSummary,
    architecture: Architecture,
    allowed: Set<ScopeOfImpactComponent> = DefaultAutoMergeComponents,
): ReviewVerdict {
    val reasons = mutableListOf<String>()
    val components = linkedSetOf<ScopeOfImpactComponent>()

    if (summary.noRoleFileCount > 0) reasons += "どの Role にも入らないファイルが ${summary.noRoleFileCount} 件ある"
    if (summary.noRoleDeletedFileCount > 0) {
        reasons += "どの Role にも入らない削除ファイルが ${summary.noRoleDeletedFileCount} 件ある"
    }
    if (summary.ignoredFileCount > 0) reasons += "ignore されたファイルが ${summary.ignoredFileCount} 件ある"
    if (summary.changedRoles.isEmpty()) reasons += "変わった Role が無い"

    val rolesByName = architecture.allRoles.associateBy { it.qualifiedName }
    for (name in summary.changedRoles) {
        val role = rolesByName[name]
        if (role == null) {
            reasons += "$name は定義に無い Role"
            continue
        }
        val impact = architecture.impactComponentsOf(role)
        components += impact
        val outside = impact - allowed
        if (outside.isNotEmpty()) reasons += "$name は ${outside.joinToString { it.name }} に影響する"
    }

    return ReviewVerdict(shouldReview = reasons.isNotEmpty(), reasons = reasons, impactComponents = components)
}

/** [judgeReview] reduced to the yes or no that a script wants. */
fun shouldReview(
    summary: DiffSummary,
    architecture: Architecture,
    allowed: Set<ScopeOfImpactComponent> = DefaultAutoMergeComponents,
): Boolean = judgeReview(summary, architecture, allowed).shouldReview
