package me.tbsten.katachi.test.kotlin

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import me.tbsten.katachi.kotlin.engine.internal.KatachiKotlinEngineUnloadableException
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineLoader
import me.tbsten.katachi.kotlin.engine.internal.KotlinFileFacts
import java.nio.file.Files

/**
 * That the engine runs apart from this classpath: it brings its own `kotlin-stdlib` and its own compiler
 * classes, and only the model both sides pass each other is shared.
 */
class KotlinEngineLoaderSpec : FreeSpec({
    "エンジンの読み込み" - {
        "system property の classpath から、Analysis API のエンジンが作られる" {
            engine().description shouldStartWith "kotlin-analysis-api 2.5.0 (kotlin-stdlib "
        }

        "エンジンの Analysis API はこのテストの classpath に無い" {
            shouldThrow<ClassNotFoundException> {
                Class.forName("org.jetbrains.kotlin.analysis.api.KaSession")
            }
        }

        "エンジンは自分の kotlin-stdlib を持ち、やり取りする型だけを共有する" {
            val facts = engine().readSyntax("User.kt", "class User")
            // An empty list the engine made with its own `emptyList()`.
            val fromEngine = facts.declarations.single().contextParameters.javaClass
            val fromHere = emptyList<Any>().javaClass

            fromEngine.name shouldBe fromHere.name
            fromEngine shouldNotBe fromHere
            fromEngine.classLoader.name shouldBe "katachi-kotlin-engine"
            facts.javaClass shouldBe KotlinFileFacts::class.java
        }

        "エンジンの無い classpath は、直し方つきの例外になる" {
            val empty = Files.createTempDirectory("katachi-kotlin-no-engine").toString()

            val failure = shouldThrow<KatachiKotlinEngineUnloadableException> { KotlinEngineLoader.load(listOf(empty)) }

            failure.classpath shouldBe listOf(empty)
            failure.message shouldContain "could not be created from the 1 entry of the system property \"katachi.kotlin.engine.classpath\""
            failure.message shouldContain "ClassNotFoundException"
        }
    }
})
