package me.tbsten.katachi.test.dsl

import kotlin.random.Random
import me.tbsten.katachi.test.pbt.pick

/*
 * `Glob` over its whole grammar (`**`, `{}`, `[!...]`, escapes), against a second reading of the
 * grammar that goes level by level and character by character, with no regular expression.
 *
 * GlobPathMatcherPropertySpec covers only the part of the syntax the JDK's PathMatcher reads the
 * same way. The reference here is the same reading the IDE plugin's port is checked against
 * (katachi-intellij-plugin `GlobReference.kt`), so katachi and the port answering like it is what
 * keeps the two in step beyond the hand-written rows of glob-cases.json.
 */

// region reference

/**
 * Whether [pattern] matches [path], read level by level. Patterns stay inside what the generators write.
 * A path with an empty level matches nothing, whatever the pattern.
 */
internal fun referenceMatches(globReferencePropertyPattern: String, path: String): Boolean {
    val levels = path.split('/')
    return levels.none { it.isEmpty() } && matchLevels(globReferencePropertyPattern.split('/'), levels)
}

private fun matchLevels(globReferencePropertyPattern: List<String>, path: List<String>): Boolean {
    if (globReferencePropertyPattern.isEmpty()) return path.isEmpty()
    val head = globReferencePropertyPattern.first()
    if (head == "**") return (0..path.size).any { taken -> matchLevels(globReferencePropertyPattern.drop(1), path.drop(taken)) }
    if (path.isEmpty()) return false
    return sequencesOf(head).any { matchLevel(it, path.first()) } && matchLevels(globReferencePropertyPattern.drop(1), path.drop(1))
}

/** One position of a level: a character, `*`, `?`, or a character class. */
internal sealed interface Position {
    data class Character(val value: Char) : Position
    data object Star : Position
    data object Question : Position
    data class Class(val negated: Boolean, val members: List<Pair<Char, Char>>) : Position
}

/** Every way [level] reads once each `{a,b}` is written out. */
internal fun sequencesOf(level: String): List<List<Position>> {
    var sequences = listOf(emptyList<Position>())
    var index = 0
    while (index < level.length) {
        when (val character = level[index]) {
            '\\' -> {
                sequences = sequences.map { it + Position.Character(level[index + 1]) }
                index += 2
            }

            '*' -> {
                sequences = sequences.map { it + Position.Star }
                index++
            }

            '?' -> {
                sequences = sequences.map { it + Position.Question }
                index++
            }

            '[' -> {
                val close = level.indexOf(']', index + 2)
                val cls = classOf(level.substring(index + 1, close))
                sequences = sequences.map { it + cls }
                index = close + 1
            }

            '{' -> {
                val close = level.indexOf('}', index)
                val alternatives = level.substring(index + 1, close).split(',').flatMap { sequencesOf(it) }
                sequences = sequences.flatMap { prefix -> alternatives.map { prefix + it } }
                index = close + 1
            }

            else -> {
                sequences = sequences.map { it + Position.Character(character) }
                index++
            }
        }
    }
    return sequences
}

internal fun classOf(inside: String): Position.Class {
    val negated = inside.startsWith('!') || inside.startsWith('^')
    val body = if (negated) inside.drop(1) else inside
    val members = mutableListOf<Pair<Char, Char>>()
    var index = 0
    while (index < body.length) {
        if (index + 2 < body.length && body[index + 1] == '-') {
            members += body[index] to body[index + 2]
            index += 3
        } else {
            members += body[index] to body[index]
            index++
        }
    }
    return Position.Class(negated, members)
}

internal fun matchLevel(positions: List<Position>, text: String): Boolean {
    if (positions.isEmpty()) return text.isEmpty()
    return when (val head = positions.first()) {
        is Position.Character -> text.isNotEmpty() && text.first() == head.value && matchLevel(positions.drop(1), text.drop(1))
        Position.Question -> text.isNotEmpty() && matchLevel(positions.drop(1), text.drop(1))
        is Position.Class -> text.isNotEmpty() &&
            (head.members.any { (from, to) -> text.first() in from..to } != head.negated) &&
            matchLevel(positions.drop(1), text.drop(1))

        Position.Star -> (0..text.length).any { taken -> matchLevel(positions.drop(1), text.drop(taken)) }
    }
}

// endregion

// region generation

private val LITERAL_LEVELS = listOf("a", "b", "src", "Foo.kt", "x.y", "a\\*b", "a\\{b\\}", "a\\,b", "日本", "a+b(c)", "\$x^")

/** Levels whose only wildcard is a capturing `*`, so what each `*` took can be put back. */
private val STAR_LEVELS = listOf("*", "*.kt", "Foo*", "*Impl.kt", "a*", "*a*", "*.*", "a*\\*")

private val OTHER_WILDCARD_LEVELS = listOf(
    "Foo?", "?", "[a-c]*", "[!a]*", "[^b]?", "*[-x]", "*.{kt,kts}", "{a,b*}", "a{,b}", "{Foo,*Impl}.kt", "[ab]?", "[a-]",
)

private val PATH_LEVELS = listOf(
    "a", "b", "src", "Foo.kt", "x.y", "a*b", "a{b}", "a,b", "日本", "FooImpl.kt", "aa", "ba", "Foo", "Fooa", "Foo.kts", "bx", "x", "-",
    "ab", "a+b(c)", "\$x^", "Impl.kt", ".kt", "a.b", "a*",
)

/**
 * A valid pattern of 1 to 4 levels. Not two `**` in a row: `a` / `**` / `**` does not match `a` (the second
 * `**` keeps a separator in front of it), which glob-cases.json pins and this reference does not read.
 */
internal fun Random.globReferencePropertyPattern(wildcards: List<String> = STAR_LEVELS + OTHER_WILDCARD_LEVELS): String {
    val chosen = mutableListOf<String>()
    repeat(nextInt(1, 5)) {
        chosen += when (nextInt(10)) {
            in 0..4 -> pick(LITERAL_LEVELS)
            in 5..7 -> pick(wildcards)
            else -> if (chosen.lastOrNull() == "**") pick(LITERAL_LEVELS) else "**"
        }
    }
    return chosen.joinToString("/")
}

/** One level in twelve is empty (`src//Foo.kt`, `/Foo.kt`, `src/`), which no pattern may match. */
private fun Random.path(): String =
    List(nextInt(1, 6)) { if (nextInt(12) == 0) "" else pick(PATH_LEVELS) }.joinToString("/")

internal data class GlobCase(val globReferencePropertyPattern: String, val path: String)

// endregion

/**
 * [pattern] with each capturing wildcard replaced by what it took ([groups], in order) and the
 * escapes undone: the path it matched, when `*` and `**` are its only wildcards.
 */
internal fun refill(globReferencePropertyPattern: String, groups: List<String>): String {
    val values = groups.iterator()
    val levels = mutableListOf<String>()
    for (level in globReferencePropertyPattern.split('/')) {
        if (level == "**") {
            values.next().takeIf { it.isNotEmpty() }?.let { levels += it }
            continue
        }
        val text = StringBuilder()
        var index = 0
        while (index < level.length) {
            when (level[index]) {
                '\\' -> {
                    text.append(level[index + 1])
                    index += 2
                }

                '*' -> {
                    text.append(values.next())
                    index++
                }

                else -> text.append(level[index++])
            }
        }
        levels += text.toString()
    }
    return levels.joinToString("/")
}
