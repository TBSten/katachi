package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import kotlin.random.Random
import me.tbsten.katachi.check.internal.PrefixGlobIndex
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.dsl.internal.Glob
import me.tbsten.katachi.test.pbt.checkTrials
import me.tbsten.katachi.test.pbt.pbtSeed
import me.tbsten.katachi.test.pbt.pbtTrials
import me.tbsten.katachi.test.pbt.pick
import me.tbsten.katachi.test.pbt.without

// endregion

// region generation

private val LITERAL_LEVELS = listOf("a", "b", "src", "Foo.kt", "x.y", "a\\*b", "a\\{b\\}", "a\\,b", "日本", "a+b(c)", "\$x^")

/** Levels whose only wildcard is a capturing `*`, so what each `*` took can be put back. */
private val STAR_LEVELS = listOf("*", "*.kt", "Foo*", "*Impl.kt", "a*", "*a*", "*.*", "a*\\*")

private val PATH_LEVELS = listOf(
    "a", "b", "src", "Foo.kt", "x.y", "a*b", "a{b}", "a,b", "日本", "FooImpl.kt", "aa", "ba", "Foo", "Fooa", "Foo.kts", "bx", "x", "-",
    "ab", "a+b(c)", "\$x^", "Impl.kt", ".kt", "a.b", "a*",
)

/** One level in twelve is empty (`src//Foo.kt`, `/Foo.kt`, `src/`), which no pattern may match. */
private fun Random.path(): String =
    List(nextInt(1, 6)) { if (nextInt(12) == 0) "" else pick(PATH_LEVELS) }.joinToString("/")

/** Every pattern one level shorter than [pattern], keeping it valid. */
private fun shorterPatterns(globReferencePropertyPattern: String): List<String> {
    val levels = globReferencePropertyPattern.split('/')
    if (levels.size == 1) return emptyList()
    return levels.indices.map { levels.without(it).joinToString("/") }.filter { "**/**" !in it }
}

private fun shorterPaths(path: String): List<String> {
    val levels = path.split('/')
    if (levels.size == 1) return emptyList()
    return levels.indices.map { levels.without(it).joinToString("/") }
}

private fun GlobCase.smaller(): List<GlobCase> = shorterPatterns(globReferencePropertyPattern).map { copy(globReferencePropertyPattern = it) } + shorterPaths(path).map { copy(path = it) }

private inline fun globClue(globReferencePropertyPattern: String, path: String, block: () -> Unit) =
    io.kotest.assertions.withClue("pattern `$globReferencePropertyPattern` against `$path`", block)

class GlobReferencePropertySpec : FreeSpec({
    "どんな有効なパターンとパスでも、Glob の答えは階層ごとに読んだ文法と同じ" {
        checkTrials(
            "Glob.matches against the reference",
            trials = pbtTrials(3000),
            seed = pbtSeed(20261121L),
            generate = { random -> GlobCase(random.globReferencePropertyPattern(), random.path()) },
            shrinks = { it.smaller() },
        ) { (globReferencePropertyPattern, path) ->
            globClue(globReferencePropertyPattern, path) { Glob.compile(globReferencePropertyPattern).matches(path) shouldBe referenceMatches(globReferencePropertyPattern, path) }
        }
    }

    "パターンに当たるパスは literalPrefix の階層で始まる" {
        checkTrials(
            "literalPrefix",
            trials = pbtTrials(3000),
            seed = pbtSeed(20261122L),
            generate = { random ->
                val globReferencePropertyPattern = random.globReferencePropertyPattern()
                // Half the paths are cut from the pattern's own literal levels, so that matches are common.
                val path = if (random.nextBoolean()) {
                    globReferencePropertyPattern.split('/').joinToString("/") { level -> if (level in LITERAL_LEVELS) level.replace("\\", "") else random.pick(PATH_LEVELS) }
                } else {
                    random.path()
                }
                GlobCase(globReferencePropertyPattern, path)
            },
            shrinks = { it.smaller() },
        ) { (globReferencePropertyPattern, path) ->
            val glob = Glob.compile(globReferencePropertyPattern)
            if (glob.matches(path)) {
                globClue(globReferencePropertyPattern, path) { path.split('/').take(glob.literalPrefix.size) shouldBe glob.literalPrefix }
            }
        }
    }

    "* と ** だけのパターンは、各ワイルドカードが取った値を戻すと元のパスになる" {
        checkTrials(
            "what each wildcard took",
            trials = pbtTrials(3000),
            seed = pbtSeed(20261123L),
            generate = { random -> GlobCase(random.globReferencePropertyPattern(wildcards = STAR_LEVELS), random.path()) },
            shrinks = { it.smaller() },
        ) { (globReferencePropertyPattern, path) ->
            val groups = Glob.compile(globReferencePropertyPattern).matchGroups(path)
            globClue(globReferencePropertyPattern, path) {
                (groups != null) shouldBe referenceMatches(globReferencePropertyPattern, path)
                if (groups != null) refill(globReferencePropertyPattern, groups) shouldBe path
            }
        }
    }

    "PrefixGlobIndex が返すのは、全パターンを宣言順に試した答えと同じ" {
        checkTrials(
            "PrefixGlobIndex against every pattern in turn",
            trials = pbtTrials(800),
            seed = pbtSeed(20261124L),
            generate = { random -> List(random.nextInt(1, 13)) { random.globReferencePropertyPattern() } to List(random.nextInt(1, 7)) { random.path() } },
            shrinks = { (patterns, paths) ->
                patterns.indices.map { patterns.without(it) to paths }.filter { it.first.isNotEmpty() } +
                    paths.indices.map { patterns to paths.without(it) }.filter { it.second.isNotEmpty() }
            },
        ) { (patterns, paths) ->
            val index = PrefixGlobIndex(patterns) { Glob.compile(it) }
            for (path in paths) {
                val expected = patterns.filter { Glob.compile(it).matches(path) }
                globClue(patterns.toString(), path) {
                    index.matching(path) shouldBe expected
                    index.anyMatches(path) shouldBe expected.isNotEmpty()
                }
            }
        }
    }

    "記号が混ざったでたらめな文字列でも、投げる例外は KatachiGlobSyntaxException だけ" {
        val alphabet = "ab*/\\{}?[],.:!^-".toList()
        checkTrials(
            "only KatachiGlobSyntaxException",
            trials = pbtTrials(5000),
            seed = pbtSeed(20261125L),
            generate = { random -> List(random.nextInt(0, 9)) { random.pick(alphabet) }.joinToString("") },
            shrinks = { text -> text.indices.map { text.removeRange(it, it + 1) } },
        ) { globReferencePropertyPattern ->
            for (separator in listOf(Glob.PATH_SEPARATOR, Glob.MODULE_SEPARATOR)) {
                try {
                    val glob = Glob.compile(globReferencePropertyPattern, separator)
                    // A pattern that compiles has to answer for any path, without throwing either.
                    glob.matches("a/b")
                    glob.match("a:b")
                } catch (expected: KatachiGlobSyntaxException) {
                    expected.pattern shouldBe globReferencePropertyPattern
                }
            }
        }
    }
})
