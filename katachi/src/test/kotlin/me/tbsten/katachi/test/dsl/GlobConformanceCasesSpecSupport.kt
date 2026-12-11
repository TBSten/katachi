package me.tbsten.katachi.test.dsl

import kotlin.random.Random
import kotlinx.serialization.Serializable
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.dsl.internal.Glob

// Every row of the glob conformance fixture: the hand-written ones, then generated ones from a fixed seed.

/**
 * One row: `error` with no path for a pattern that does not compile, a path and its answer otherwise.
 * A row that compiles also carries the pattern's [literalPrefix] and [hasWildcard], which the port's
 * prefix index buckets candidates by: a wrong prefix drops candidates without any `matches` row failing.
 * A row that matches also carries what each capturing wildcard took, so the capture values are pinned
 * and not only the yes or no.
 */
@Serializable
internal class GlobCaseJson(
    val pattern: String,
    val path: String?,
    val matches: Boolean?,
    val error: Boolean,
    val literalPrefix: List<String>?,
    val hasWildcard: Boolean?,
    /** What each capturing wildcard matched (`matchGroups`), when [matches] is true. */
    val groups: List<String>?,
)

/** Literal levels the generated patterns and paths are made of. */
private val LITERALS: List<String> = listOf("src", "main", "kotlin", "core", "data", "Foo.kt", "x.kt", "useCase", "a", "b")

/** Levels of a generated pattern that hold an escape or a non-ASCII letter, with the path text each matches. */
private val SPECIAL_LEVELS: Map<String, String> = mapOf(
    "a\\*b" to "a*b",
    "x\\,y" to "x,y",
    "ドメイン" to "ドメイン",
    "Foo?.kt" to "FooA.kt",
    "[a-c]x" to "bx",
    "[!a]x" to "bx",
    "{a,b*}" to "bZ",
    "x.{kt,kts}" to "x.kts",
)

/**
 * One random pattern: up to four levels, each a literal, `*`, a `*` with a suffix or prefix, `**`, or
 * one of [SPECIAL_LEVELS] (which now include `?`, `[...]` and `{...}`).
 */
private fun Random.pattern(): String {
    val levels = (1..nextInt(1, 5)).map {
        when (nextInt(8)) {
            0 -> "*"
            1 -> "*" + LITERALS.random(this).takeLast(3)
            2 -> LITERALS.random(this).take(2) + "*"
            3 -> "**"
            4 -> SPECIAL_LEVELS.keys.random(this)
            else -> LITERALS.random(this)
        }
    }
    // `**/**` is legal but says nothing a single `**` does not.
    return levels.fold(mutableListOf<String>()) { kept, level ->
        if (!(level == "**" && kept.lastOrNull() == "**")) kept += level
        kept
    }.joinToString("/")
}

/**
 * A path [pattern] matches by construction: each wildcard filled in (a `*` among other letters may
 * match nothing), `**` with zero to two levels.
 */
private fun Random.pathMatching(pattern: String): String = pattern.split('/').flatMap { level ->
    when {
        level in SPECIAL_LEVELS -> listOf(SPECIAL_LEVELS.getValue(level))
        level == "**" -> List(nextInt(3)) { LITERALS.random(this) }
        level == "*" -> listOf(listOf("X", "Home", "a.b").random(this))
        '*' in level -> listOf(level.replace("*", listOf("X", "Home", "a.b", "").random(this)))
        else -> listOf(level)
    }
}.joinToString("/").ifEmpty { "a" }

/** [path] changed a little: a level dropped, added, or renamed. Matching or not is katachi's to say. */
private fun Random.mutated(path: String): String {
    val levels = path.split('/').toMutableList()
    when (nextInt(3)) {
        0 -> if (levels.size > 1) levels.removeAt(nextInt(levels.size)) else levels += "extra"
        1 -> levels.add(nextInt(levels.size + 1), LITERALS.random(this))
        else -> levels[nextInt(levels.size)] = LITERALS.random(this)
    }
    return levels.joinToString("/")
}

/** Every row, the hand-written ones first, then the generated ones from a fixed seed. */
internal fun globCases(): List<GlobCaseJson> {
    val rows = mutableListOf<GlobCaseJson>()
    fun answer(pattern: String, paths: List<String>) {
        val glob = Glob.compile(pattern)
        paths.distinct().forEach { path ->
            rows += GlobCaseJson(
                pattern, path, glob.matches(path), error = false, glob.literalPrefix, glob.hasWildcard,
                groups = glob.matchGroups(path),
            )
        }
    }
    HAND_WRITTEN_GLOB_CASES.forEach { (pattern, paths) -> answer(pattern, paths) }
    REFUSED_GLOBS.forEach { pattern ->
        val refused = runCatching { Glob.compile(pattern) }.exceptionOrNull() is KatachiGlobSyntaxException
        if (!refused) throw AssertionError("`$pattern` was expected not to compile")
        rows += GlobCaseJson(pattern, path = null, matches = null, error = true, literalPrefix = null, hasWildcard = null, groups = null)
    }
    val random = Random(20261005)
    val generated = LinkedHashSet<String>()
    while (generated.size < 30) generated += random.pattern()
    generated.forEach { pattern ->
        val matching = random.pathMatching(pattern)
        answer(pattern, listOf(matching, random.mutated(matching), random.mutated(matching), random.pathMatching(pattern)))
    }
    return rows
}
