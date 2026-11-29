@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.FunctionsRuleBuilder
import io.github.baole.konture.Konture
import io.github.baole.konture.PropertiesRuleBuilder
import io.github.baole.konture.core.KontureLogger
import io.github.baole.konture.core.LogLevel
import io.github.baole.konture.core.model.Severity
import io.github.baole.konture.core.model.Subject
import io.github.baole.konture.impl.PsiParser
import io.github.baole.konture.impl.cache.IncrementalAstCache
import io.github.baole.konture.impl.psi.MapSymbolLookup
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Continues [KontureAssumptionsSpec]. */
class KontureAssumptionsPart2Spec : FreeSpec({
    "(7) functions / properties の subject の名前は pkg[.Class].name の形" {
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT, "src/TopLevel.kt" to TOP_LEVEL_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt", "src/TopLevel.kt")

            val functions = audit { FunctionsRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }
            functions.violations.map { it.subject.name }.sorted() shouldBe
                listOf("com.example.PublicThing.run", "com.example.topLevel")
            functions.violations.single { it.subject.name == "com.example.PublicThing.run" }
                .subject.shouldBeInstanceOf<Subject.FunctionSubject>().location?.line shouldBe 4

            val properties = audit { PropertiesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }
            properties.violations.map { it.subject.name }.sorted() shouldBe
                listOf("com.example.PublicThing.count", "com.example.topLevelValue")
            properties.violations.single { it.subject.name == "com.example.PublicThing.count" }
                .subject.shouldBeInstanceOf<Subject.CustomSubject>().location?.line shouldBe 5
        }
    }

    "(8) Konture.projectGraph は layout_v2.json 無しで IllegalArgumentException。parseFile を呼んでも既定の graph は set されない" {
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            PsiParser.parseFile(File(root, "src/PublicThing.kt"), null)

            val missing = silently { shouldThrow<IllegalArgumentException> { Konture.projectGraph } }

            missing.message.orEmpty() shouldContain "layout_v2.json"
        }
    }

    "(9) IncrementalAstCache: 同じ内容・同じ lookup の 2 回目は parseHits が 1 増える" {
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val file = File(root, "src/PublicThing.kt")
            val lookup = MapSymbolLookup(PsiParser.getDeclaredClassFqNames(listOf(file)), PsiParser.getDeclaredTypeAliases(listOf(file)))
            Konture.incremental shouldBe true

            PsiParser.parseFile(file, lookup)
            val hitsBefore = IncrementalAstCache.parseHits
            PsiParser.parseFile(file, lookup)

            IncrementalAstCache.parseHits shouldBe hitsBefore + 1
        }
    }

    "(10) KontureLogger.logger と Konture.failOnSeverity は ThreadLocal で、別スレッドに漏れない" {
        val mine: (LogLevel, String, Throwable?) -> Unit = { _, _, _ -> }
        val seenLogger = AtomicReference<((LogLevel, String, Throwable?) -> Unit)?>(null)
        val seenSeverity = AtomicReference<Severity?>(Severity.WARNING)

        val setter = Thread {
            KontureLogger.logger = mine
            Konture.failOnSeverity = null
            val observer = Thread {
                seenLogger.set(KontureLogger.logger)
                seenSeverity.set(Konture.failOnSeverity)
            }
            observer.start()
            observer.join()
        }
        setter.start()
        setter.join()

        seenLogger.get() shouldNotBe mine
        seenSeverity.get() shouldBe Severity.ERROR
        // And this thread's own logger is still Konture's default, not `mine`.
        KontureLogger.logger shouldNotBe mine
    }
})
