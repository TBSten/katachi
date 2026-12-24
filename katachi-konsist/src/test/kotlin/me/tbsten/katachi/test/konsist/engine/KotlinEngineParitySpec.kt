@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.konsist.engine

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.internal.KtFileFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngine
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineLoader
import me.tbsten.katachi.test.konsist.declarations.ReadCase
import me.tbsten.katachi.test.konsist.declarations.factsOf
import me.tbsten.katachi.test.konsist.declarations.readCase
import me.tbsten.katachi.test.konsist.declarations.readFileOf
import me.tbsten.katachi.test.pbt.PBT_SEED
import me.tbsten.katachi.test.pbt.checkTrials
import me.tbsten.katachi.test.pbt.pbtTrials

/**
 * The Analysis API engine (KATACHI-570) next to Konsist, in the JVM Konsist is loaded in: the two read one file into
 * the facts `ktFileContent` is judged on, and where they disagree, the reading rule behind it is a known one.
 *
 * `./gradlew :katachi-konsist:measureKotlinEngine` runs the same comparison over real files.
 */
class KotlinEngineParitySpec : FreeSpec({
    "Konsist の持つコンパイラと同じ名前のクラスがあっても、同じ JVM でエンジンが読める" {
        val compilerOfKonsist = Class.forName("org.jetbrains.kotlin.fir.FirSession").protectionDomain.codeSource.location.toString()
        compilerOfKonsist shouldContain "kotlin-compiler"
        engine().description shouldContain "kotlin-analysis-api"

        differences(
            """
            package app

            class UserRepository(private val api: Api) : Repository<User>, Closeable by api {
                suspend fun load(id: Int): User? = api.load(id)
            }
            """.trimIndent(),
        ).shouldBeEmpty()
    }

    "書き方を変えた生成ファイルでも、説明のつかない読み取りの差が無い" {
        checkTrials(
            property = "engine parity",
            trials = pbtTrials(DEFAULT_TRIALS),
            seed = PBT_SEED + 570,
            generate = { random -> random.readCase() },
            shrinks = ReadCase::shrinks,
            describe = { case -> readFileOf(case).text },
        ) { case ->
            val source = readFileOf(case).text
            withClue("the source:\n$source") {
                differences(source).filter { it.knownCause == null }.map { it.toString() }.shouldBeEmpty()
            }
        }
    }

    "constructor の val は、Konsist が class の KDoc の有無を答え、エンジンはその val 自身の KDoc の有無を答える" {
        val documentedClass = differences(
            """
            /** A user. */
            class User(val name: String)
            """.trimIndent(),
        ).single()
        documentedClass.key shouldBe "/class User#0/val name#0|kdoc"
        (documentedClass.konsist to documentedClass.engine) shouldBe ("true" to "false")
        documentedClass.knownCause shouldBe CONSTRUCTOR_PROPERTY_KDOC

        val documentedProperty = differences(
            """
            class User(
                /** The name shown. */
                val name: String,
            )
            """.trimIndent(),
        ).single()
        (documentedProperty.konsist to documentedProperty.engine) shouldBe ("false" to "true")
        documentedProperty.knownCause shouldBe CONSTRUCTOR_PROPERTY_KDOC
    }

    "アノテーションと修飾子の間に書いた KDoc は、Konsist は宣言の KDoc と見ず、エンジンは Kotlin と同じく宣言の KDoc と見る" {
        val difference = differences(
            """
            @Deprecated("Use load2.")
            /** Loads a user. */
            internal fun load(): String = "user"
            """.trimIndent(),
        ).single()
        difference.key shouldBe "/fun load#0|kdoc"
        (difference.konsist to difference.engine) shouldBe ("false" to "true")
        difference.knownCause shouldBe KDOC_INSIDE_MODIFIERS
    }

    "KDoc の中にコメントの閉じ記号があると、Konsist 側の行は KDoc の中を指し、エンジンは宣言の行を指す" {
        val difference = differences(
            """
            /**
             * Matches `src/**/*.kt`.
             *
             * More lines.
             */
            fun matcher(): String = "src"
            """.trimIndent(),
        ).single()
        difference.key shouldBe "/fun matcher#0|line"
        (difference.konsist to difference.engine) shouldBe ("2" to "6")
        difference.knownCause shouldBe COMMENT_INSIDE_KDOC
    }
})

/** Trials unless `-Pkatachi.pbt.scale` says otherwise: each parses one file twice. */
private const val DEFAULT_TRIALS: Int = 200

private const val PATH: String = "src/main/kotlin/app/Sample.kt"

private fun engine(): KotlinEngine =
    KotlinEngineLoader.shared().shouldNotBeNull()

private fun differences(source: String): List<FactDifference> {
    val konsist: KtFileFacts = factsOf(source, PATH)
    return differencesOf(konsist, engine().readSyntax(PATH, source).asKtFileFacts(), source)
}
