package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.konsist.declarations.DeclarationListScope
import me.tbsten.katachi.konsist.declarations.DeclarationVocabulary
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentModifierException
import me.tbsten.katachi.konsist.declarations.KtFileContentModifierProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.Modifiers

/*
 * Which modifier can be on which kind, and where. The table below is written out again from the
 * design's table rather than read from the implementation, so a slip on either side shows.
 */

internal val EVERY_KIND: Set<String> = setOf("class", "interface", "object", "fun", "val", "var", "typealias")

/** The kinds each modifier can be on, as the design lists them. */
internal val APPLICABLE: Map<String, Set<String>> = buildMap {
    for (it in listOf("public", "internal", "protected", "private", "expect", "actual")) put(it, EVERY_KIND)
    put("data", setOf("class", "object"))
    put("sealed", setOf("class", "interface"))
    for (it in listOf("enum", "value", "annotation")) put(it, setOf("class"))
    for (it in listOf("abstract", "open", "final")) put(it, setOf("class", "fun", "val", "var"))
    put("inner", setOf("class"))
    put("companion", setOf("object"))
    put("override", setOf("fun", "val", "var"))
    for (it in listOf("operator", "infix", "suspend", "tailrec")) put(it, setOf("fun"))
    put("inline", setOf("fun", "val", "var"))
    put("external", setOf("class", "interface", "object", "fun", "val", "var"))
    put("const", setOf("val"))
    put("lateinit", setOf("var"))
}

/** Modifiers only a member can carry. */
internal val CLASS_BODY_ONLY: Set<String> = setOf("protected", "inner", "companion", "override")

/** Each of the 25 modifier words, by its keyword. */
internal val MODIFIERS: Map<String, DeclarationVocabulary.() -> Modifiers> = mapOf(
    "public" to { public }, "protected" to { protected }, "private" to { private }, "internal" to { internal },
    "expect" to { expect }, "actual" to { actual }, "abstract" to { abstract }, "open" to { open },
    "sealed" to { sealed }, "const" to { const }, "external" to { external }, "override" to { override },
    "lateinit" to { lateinit }, "tailrec" to { tailrec }, "suspend" to { suspend }, "inner" to { inner },
    "enum" to { enum }, "annotation" to { annotation }, "companion" to { companion }, "inline" to { inline },
    "value" to { value }, "infix" to { infix }, "operator" to { operator }, "data" to { data },
    "final" to { final },
)

/** Writes a line of each kind, by its keyword, named `X`, with the modifier given in front. */
internal val KINDS: Map<String, DeclarationListScope.(Modifiers) -> Unit> = mapOf(
    "class" to { required(it, `class`, "X") },
    "interface" to { required(it, `interface`, "X") },
    "object" to { required(it, `object`, "X") },
    "fun" to { required(it, `fun`, "X") },
    "val" to { required(it, `val`, "X") },
    "var" to { required(it, `var`, "X") },
    "typealias" to { required(it, `typealias`, "X") },
)

/** What writing [modifier] in front of [kind] comes to, as one word, in the file or in a class. */
internal fun outcomeOf(modifier: String, kind: String, inClassBody: Boolean): String {
    val line: KtFileContentScope.() -> Unit = {
        val write: DeclarationListScope.() -> Unit = { KINDS.getValue(kind)(this, MODIFIERS.getValue(modifier)(this)) }
        if (inClassBody) required(`class`, "Host") { write() } else write()
    }
    return try {
        val rules = rulesOf(block = line)
        val written = if (inClassBody) rules.firstDeclaration.members?.lines?.single() else rules.firstDeclaration
        "ok ${written?.shapes?.joinToString { it.kind.keyword }}"
    } catch (error: KatachiKtFileContentModifierException) {
        "${error.problem} ${error.modifiers} ${error.kind}"
    } catch (error: KatachiKtFileContentLineException) {
        "${error.problem}"
    }
}

/** What the design says writing [modifier] in front of [kind] comes to. */
internal fun expectedOutcomeOf(modifier: String, kind: String, inClassBody: Boolean): String = when {
    !inClassBody && modifier in CLASS_BODY_ONLY -> "${KtFileContentModifierProblem.OnlyInClassBody} [$modifier] null"
    !inClassBody && modifier in setOf("abstract", "open") && kind in setOf("fun", "val", "var") ->
        "${KtFileContentModifierProblem.OnlyInClassBody} [$modifier] $kind"
    kind in APPLICABLE.getValue(modifier) -> "ok $kind"
    else -> "${KtFileContentModifierProblem.NotApplicable} [$modifier] $kind"
}
