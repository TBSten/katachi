package me.tbsten.katachi.konsist.declarations.internal

import java.util.Collections
import java.util.IdentityHashMap

// Decision order matters: a `not.` line, a full allowed line, an `allow(..., anythingElse)`, otherwise wrong (mismatched or unexpected).
// A required line that nothing matches and no mismatched declaration claims is missing.

internal class DeclarationFindings(
    val located: List<KtFileFinding>,
    val missing: List<KtFileFinding>,
    val fileLevel: List<JudgedDeclaration>,
    val fileLevelMissing: List<DeclarationListEntry>,
)

// members: how the members of an allowed class were judged, in the order they are written; empty for a declaration that has none to judge.
internal class JudgedDeclaration(
    val fact: DeclarationFact,
    val outcome: DeclarationOutcome,
    val members: List<JudgedDeclaration> = emptyList(),
)

internal sealed interface DeclarationOutcome {
    class Prohibited(val rule: DeclarationRule) : DeclarationOutcome

    class Allowed(val rules: List<DeclarationRule>) : DeclarationOutcome

    class AllowedByAnythingElse(val rules: List<AnythingElseRule>) : DeclarationOutcome

    class Mismatched(val rule: DeclarationRule, val differences: List<String>) : DeclarationOutcome

    data object Unexpected : DeclarationOutcome
}

internal fun judgeDeclarations(rules: DeclarationListRules, facts: List<DeclarationFact>): DeclarationFindings {
    val located = mutableListOf<KtFileFinding>()
    val missingByDepth = sortedMapOf<Int, MutableList<KtFileFinding>>()
    val fileLevel = judgeList(rules, facts, containers = emptyList(), located) { depth, finding ->
        missingByDepth.getOrPut(depth) { mutableListOf() } += finding
    }
    return DeclarationFindings(
        located = located,
        missing = missingByDepth.values.flatten(),
        fileLevel = fileLevel.judged,
        fileLevelMissing = fileLevel.missing,
    )
}

private sealed interface Decision {
    // The lines the declaration counts for.
    val countedBy: List<DeclarationListEntry> get() = emptyList()

    class Prohibited(val rule: DeclarationRule) : Decision

    class Allowed(val rules: List<DeclarationRule>) : Decision {
        override val countedBy: List<DeclarationListEntry> get() = rules
    }

    class AllowedByAnythingElse(val rules: List<AnythingElseRule>) : Decision {
        override val countedBy: List<DeclarationListEntry> get() = rules
    }

    class Wrong(val nameMatched: List<DeclarationRule>) : Decision
}

private class ListJudgement(val judged: List<JudgedDeclaration>, val missing: List<DeclarationListEntry>)

private fun judgeList(
    rules: DeclarationListRules,
    facts: List<DeclarationFact>,
    containers: List<DeclarationFact>,
    located: MutableList<KtFileFinding>,
    missing: (depth: Int, KtFileFinding) -> Unit,
): ListJudgement {
    val allowedLines = rules.lines.filterNot { it.prohibited }
    val decisions = facts.map { fact -> decide(rules, allowedLines, fact) }
    val matched = identityCountsOf(decisions.flatMap { it.countedBy })
    val list = DeclarationListContext(rules, containers, matched)

    // A mismatched declaration claims the line its name matches -- the first one still missing,
    // or the first one at all -- so that line is not also reported missing.
    val claims = decisions.map { decision ->
        (decision as? Decision.Wrong)?.nameMatched?.let { lines -> lines.firstOrNull(list::isMissing) ?: lines.firstOrNull() }
    }
    val claimed = identitySetOf(claims.filterNotNull())
    val unclaimed = allowedLines.filter { list.isMissing(it) && it !in claimed }

    val judged = facts.mapIndexed { index, fact ->
        var judgedMembers: List<JudgedDeclaration> = emptyList()
        val outcome = when (val decision = decisions[index]) {
            is Decision.Prohibited -> {
                located += ProhibitedDeclaration(fact, decision.rule, list)
                DeclarationOutcome.Prohibited(decision.rule)
            }
            is Decision.Allowed -> {
                // The declaration itself is fine; its members may not be. A line without `{ }` allows none.
                val members = fact.members
                if (members != null) {
                    val memberRules = decision.rules.firstNotNullOfOrNull { it.members }
                        ?: DeclarationListRules.membersOfBodilessLine(decision.rules.first())
                    judgedMembers = judgeList(memberRules, members, containers + fact, located, missing).judged
                }
                DeclarationOutcome.Allowed(decision.rules)
            }
            is Decision.AllowedByAnythingElse -> DeclarationOutcome.AllowedByAnythingElse(decision.rules)
            is Decision.Wrong -> {
                val rule = claims[index]
                if (rule == null) {
                    located += UnexpectedDeclaration(fact, list, unclaimed)
                    DeclarationOutcome.Unexpected
                } else {
                    val differences = differencesOf(rule, fact)
                    located += MismatchedDeclaration(fact, rule, list, differences)
                    DeclarationOutcome.Mismatched(rule, differences)
                }
            }
        }
        JudgedDeclaration(fact, outcome, judgedMembers)
    }

    // A declaration two lines allow counts for both, as it satisfies both.
    for (entry in allowedLines + rules.anythingElse) {
        val max = entry.maxCount ?: continue
        if (list.matchedBy(entry) <= max) continue
        val matches = facts.filterIndexed { index, _ -> decisions[index].countedBy.any { it === entry } }
        located += TooManyDeclarations(entry, list, max, matches)
    }

    for (rule in unclaimed) {
        // A name that is a pattern names no one declaration, so none is "the one meant, in another shape". Nor is one the line
        // already allows: it counts for the line, and the line wants more of them, not another shape of this one.
        val found = if (rule.name.hasWildcard || list.matchedBy(rule) > 0) {
            null
        } else {
            facts.withIndex().firstOrNull { (index, fact) ->
                nameMatches(rule, fact) && decisions[index].let { it is Decision.Allowed || it is Decision.AllowedByAnythingElse }
            }?.value
        }
        missing(containers.size, MissingDeclaration(rule, list, found))
    }
    val missingAnythingElse = rules.anythingElse.filter(list::isMissing)
    for (rule in missingAnythingElse) missing(containers.size, MissingAnythingElse(rule, list))
    return ListJudgement(judged, unclaimed + missingAnythingElse)
}

private fun decide(rules: DeclarationListRules, allowedLines: List<DeclarationRule>, fact: DeclarationFact): Decision {
    rules.lines.firstOrNull { it.prohibited && fullMatch(it, fact) }?.let { return Decision.Prohibited(it) }
    allowedLines.filter { fullMatch(it, fact) }.takeIf { it.isNotEmpty() }?.let { return Decision.Allowed(it) }
    rules.anythingElse.filter { anythingElseMatches(it, fact) }.takeIf { it.isNotEmpty() }
        ?.let { return Decision.AllowedByAnythingElse(it) }
    // A line with `*` in its name matches names it was never written for, so a declaration it does not fully match is not
    // "the one this line meant": it is an extra one, not a wrong version of it. A choice such as {A,B} still names its
    // declarations one by one, and stays a candidate.
    return Decision.Wrong(allowedLines.filter { !it.name.hasStar && nameMatches(it, fact) })
}

// Compares by identity: a line is the same line only as itself.
private fun <T> identitySetOf(items: List<T>): Set<T> =
    Collections.newSetFromMap(IdentityHashMap<T, Boolean>()).apply { addAll(items) }

private fun identityCountsOf(items: List<DeclarationListEntry>): Map<DeclarationListEntry, Int> =
    IdentityHashMap<DeclarationListEntry, Int>().apply { items.forEach { merge(it, 1, Int::plus) } }
