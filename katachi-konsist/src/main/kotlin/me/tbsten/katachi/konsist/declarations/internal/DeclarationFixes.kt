package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.FileConstraintFix

internal fun notRequiredFix(rule: DeclarationRule): FileConstraintFix =
    FileConstraintFix("If some files do not need it, write allow(...) in place of required(...) at ${rule.declaredAt}")

internal fun foundFixes(found: DeclarationFact, rule: DeclarationRule): List<FileConstraintFix> = extraModifierFixes(rule, found) + listOf(
    FileConstraintFix("Change the declaration" + (found.line?.let { " at line $it" } ?: "") + " to: ${renderRuleAsDeclaration(rule)}"),
    FileConstraintFix("Or change the line at ${rule.declaredAt} if the declaration is right"),
    notRequiredFix(rule),
)

// A fun interface's `fun` is a kind of the vocabulary, not a modifier value, so it cannot be `.optional()`:
// the line is told to write `fun`, `interface` instead.
internal fun extraModifierFixes(rule: DeclarationRule, fact: DeclarationFact): List<FileConstraintFix> {
    val extra = extraModifiersOf(closestShapeOf(rule, fact).modifiers, fact).takeIf { it.isNotEmpty() } ?: return emptyList()
    val optional = extra.filter { it != ModifierName.Fun }
    return listOfNotNull(
        optional.takeIf { it.isNotEmpty() }?.let { modifiers ->
            FileConstraintFix("Add ${modifiers.joinToString(", ") { "${it.keyword}.optional()" }} to the line at ${rule.declaredAt}")
        },
        FileConstraintFix(
            "Write `fun`, `interface` in the line at ${rule.declaredAt} (two lines if an interface without fun is allowed too)",
        ).takeIf { ModifierName.Fun in extra },
        FileConstraintFix("Remove ${extra.joinToString(", ") { it.keyword }} from the declaration"),
    )
}

internal fun allowLineOf(fact: DeclarationFact): String {
    when (fact.kind) {
        DeclarationKindName.EnumEntry -> return "allow(entry, ${namePatternLiteral(fact.name)})"
        DeclarationKindName.Init -> return "allow(init)"
        DeclarationKindName.Constructor -> {
            val modifiers = fact.modifiers.sortedBy { it.ordinal }.map { it.keyword }
            val parameters = fact.parameters.orEmpty().joinToString(", ") { kotlinString(renderParameter(it)) }
            return "allow(${(modifiers + "constructor").joinToString(", ")})($parameters)"
        }
        else -> Unit
    }
    val modifiers = fact.modifiers.filter { it != ModifierName.Fun }.sortedBy { it.ordinal }.map { it.keyword }
    val kinds = listOfNotNull("`fun`".takeIf { ModifierName.Fun in fact.modifiers }, "`${fact.kind.keyword}`")
    val plain = "allow(${(modifiers + kinds + namePatternLiteral(fact.name)).joinToString(", ")})"
    // A line without { } allows no member, so an enum line alone would turn this one failure into one per entry.
    if (fact.hasEnumEntries()) return "$plain { allow(entry, \"*\") }"
    // Same reason for a class: a line without { } allows no member, so offering it alone fails once per member.
    memberLinesOf(fact)?.let { return "$plain { $it }" }
    val receiver = fact.receiver ?: return plain
    val arguments = modifiers + kinds + kotlinString(receiver.written) + namePatternLiteral(fact.name)
    // The type of an extension property is chained after it; no type pattern matches an inferred one, so that is left out.
    val isProperty = fact.kind == DeclarationKindName.Val || fact.kind == DeclarationKindName.Var
    val type = fact.propertyType?.written?.takeIf { isProperty }?.let { ".type(${kotlinString(it)})" }.orEmpty()
    return "allow(${arguments.joinToString(", ")})$type"
}

private fun DeclarationFact.hasEnumEntries(): Boolean =
    kind == DeclarationKindName.Class && ModifierName.Enum in modifiers && members.orEmpty().any { it.kind == DeclarationKindName.EnumEntry }

internal fun nothingWrittenFix(list: DeclarationListContext): FileConstraintFix? {
    val rules = list.rules
    if (rules.entries.isNotEmpty()) return null
    val site = rules.declaredAt
    val container = list.container
    return when {
        container == null -> FileConstraintFix(
            "No declaration line is written, so every declaration is rejected. To allow any, add at $site:",
            code = listOf("allow(anythingElse)"),
        )
        rules.withoutBody -> FileConstraintFix(
            "The line at $site has no { }, so ${renderContainer(container)} may have no members. To allow any, give it:",
            code = listOf("{ allow(anythingElse) }"),
        )
        else -> FileConstraintFix(
            "No line is written in the { } at $site, so every member is rejected. To allow any, add there:",
            code = listOf("allow(anythingElse)"),
        )
    }
}

// One `allow(<kind>, "*")` per kind of member the declaration has, or null when it has none this can write
// (a constructor takes its parameters, so it is left to the next report).
private fun memberLinesOf(fact: DeclarationFact): String? {
    if (fact.kind !in setOf(DeclarationKindName.Class, DeclarationKindName.Object, DeclarationKindName.Interface)) return null
    val kinds = fact.members.orEmpty().map { it.kind }.distinct().filter {
        it != DeclarationKindName.Constructor && it != DeclarationKindName.EnumEntry
    }
    if (kinds.isEmpty()) return null
    return kinds.joinToString("; ") { kind -> if (kind == DeclarationKindName.Init) "allow(init)" else "allow(`${kind.keyword}`, \"*\")" }
}
