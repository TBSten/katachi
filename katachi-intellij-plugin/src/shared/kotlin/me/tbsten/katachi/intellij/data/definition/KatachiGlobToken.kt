package me.tbsten.katachi.intellij.data.definition

internal sealed interface KatachiGlobToken {
    val start: Int
    val end: Int

    class Literal(val character: Char, override val start: Int, override val end: Int) : KatachiGlobToken

    class Star(val capturing: Boolean, override val start: Int, override val end: Int) : KatachiGlobToken

    class DoubleStar(override val start: Int, override val end: Int) : KatachiGlobToken

    class Question(override val start: Int, override val end: Int) : KatachiGlobToken

    class CharClass(
        val negated: Boolean,
        val members: List<KatachiGlobClassMember>,
        override val start: Int,
        override val end: Int,
    ) : KatachiGlobToken

    class Alternation(
        val alternatives: List<List<KatachiGlobToken>>,
        override val start: Int,
        override val end: Int,
    ) : KatachiGlobToken

    class Separator(override val start: Int, override val end: Int) : KatachiGlobToken
}

internal sealed interface KatachiGlobClassMember {
    class Single(val character: Char) : KatachiGlobClassMember
    class Range(val from: Char, val to: Char) : KatachiGlobClassMember
}
