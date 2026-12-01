package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentPatternKind

// parameters: null asks nothing about them (`anyArgs()`). A parameter's `val` or `var` is compared as written: `"id: Int"` is not a property.
internal class PrimaryConstructorRule(val modifiers: Set<ModifierName>, val parameters: List<ParameterRule>?) : DetailRule {
    override val call: String get() = "primaryConstructor"

    override val rendered: String
        get() {
            val parts = modifiers.sortedBy { it.ordinal }.map { it.keyword } +
                (parameters?.map { it.written } ?: listOf("anyArgs()"))
            return ".primaryConstructor(${parts.joinToString(", ")})"
        }

    override fun matches(fact: DeclarationFact): Boolean {
        val constructor = fact.details.primaryConstructor ?: return false
        if (!modifiers.all { carries(constructor.modifiers, it) }) return false
        val expected = parameters ?: return true
        return expected.size == constructor.parameters.size &&
            expected.zip(constructor.parameters).all { (rule, written) ->
                parameterMatches(rule, written) && rule.modifiers.intersect(PROPERTY_WORDS) == written.modifiers.intersect(PROPERTY_WORDS)
            }
    }

    override fun difference(fact: DeclarationFact): String {
        val constructor = fact.details.primaryConstructor
        val actual = if (constructor == null) "none" else "is " + renderConstructor(constructor.modifiers, renderParameters(constructor.parameters))
        val expected = renderConstructor(modifiers, parameters?.joinToString(", ", "(", ")") { it.written } ?: "(...)")
        return "primary constructor ($actual, expected $expected)"
    }

    override fun toString(): String = "PrimaryConstructorRule($rendered)"
}

internal object KDocRule : DetailRule {
    override val call: String get() = "kdoc"

    override val rendered: String get() = ".kdoc()"

    override fun matches(fact: DeclarationFact): Boolean = fact.details.hasKDoc

    override fun difference(fact: DeclarationFact): String = "KDoc (none, expected one)"

    override fun toString(): String = "KDocRule"
}

internal class BodyRule(val kind: BodyKind) : DetailRule {
    override val call: String get() = "body"

    override val rendered: String get() = ".${kind.call}()"

    override fun matches(fact: DeclarationFact): Boolean = fact.details.body == kind

    override fun difference(fact: DeclarationFact): String =
        "body (${fact.details.body?.let { "is ${it.label}" } ?: "none"}, expected ${kind.label})"

    override fun toString(): String = "BodyRule($rendered)"
}

private val PROPERTY_WORDS: Set<String> = setOf("val", "var")

private fun renderConstructor(modifiers: Set<ModifierName>, parameters: String): String =
    (modifiers.sortedBy { it.ordinal }.joinToString(" ") { it.keyword } + " constructor").trim() + parameters

internal fun renderTypeParameter(fact: TypeParameterFact): String =
    (fact.modifiers.toList() + fact.name).joinToString(" ") + if (fact.bounds.isEmpty()) "" else " : " + fact.bounds.joinToString(" & ") { it.written }

private val TYPE_PARAMETER_MODIFIERS: Set<String> = setOf("reified", "in", "out")

// `reified T : Any`: modifiers in front, the name, then a bound after `:`.
internal fun PatternCache.typeParameterRule(written: String, problem: (KtFileContentLineProblem) -> Throwable): TypeParameterRule {
    var rest = written.trim()
    val modifiers = linkedSetOf<String>()
    while (true) {
        val word = rest.substringBefore(' ')
        if (word !in TYPE_PARAMETER_MODIFIERS || word == rest) break
        modifiers += word
        rest = rest.substringAfter(' ').trimStart()
    }
    val name = rest.substringBefore(':').trim()
    val bound = if (':' in rest) rest.substringAfter(':').trim() else null
    if (name.isEmpty()) throw problem(KtFileContentLineProblem.ParameterWithoutName)
    if (bound != null && bound.isEmpty()) throw problem(KtFileContentLineProblem.ParameterWithoutType)
    return TypeParameterRule(
        written = written.trim(),
        name = nameRule(name, KtFileContentPatternKind.TypeParameter),
        modifiers = modifiers,
        bound = bound?.let { typeRule(it, KtFileContentPatternKind.TypeParameter) },
    )
}

private fun carries(modifiers: Set<ModifierName>, modifier: ModifierName): Boolean =
    modifier in modifiers || (modifier == ModifierName.Public && modifiers.none { it in ModifierName.VISIBILITIES })
