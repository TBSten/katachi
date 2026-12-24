// (9), (12), (18), (21) and (23) reach Konture's `internal` parser the same way `KontureParsing.kt`
// does, so that the assumptions are measured against the very members the backend calls.
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FileDeclaration
import io.github.baole.konture.Konture
import io.github.baole.konture.impl.KontureRuntimeStateProvider
import io.github.baole.konture.impl.PsiParser
import io.github.baole.konture.impl.cache.IncrementalAstCache
import io.github.baole.konture.impl.psi.MapSymbolLookup
import io.github.baole.konture.impl.report.ReportAccumulator
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.konture.internal.KontureSymbols
import me.tbsten.katachi.konture.internal.audited
import me.tbsten.katachi.test.fixture.fixtureProject

/** Continues [KontureAssumptionsSpec]: Konture's parse cache and the declared names it reads, file by file. */
class KontureCacheAssumptionsSpec : FreeSpec({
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

    "(12) getDeclaredClassFqNames は .kt だけを読む" {
        fixtureProject(
            "src/PublicThing.kt" to PUBLIC_THING_KT,
            "src/Task.kts" to "class FromScript\n",
        ) { root ->
            val names = PsiParser.getDeclaredClassFqNames(listOf(File(root, "src/PublicThing.kt"), File(root, "src/Task.kts")))

            names shouldContainExactly setOf("com.example.PublicThing")
        }
    }

    "(18) parse cache のキーは canonical path で、別の綴りで 2 回目に頼むと 1 回目の綴りの filePath が返る" {
        fixtureProject("src/Spelled.kt" to PUBLIC_THING_KT) { root ->
            val first = PsiParser.parseFile(File(root, "src/../src/Spelled.kt"), null).shouldBeInstanceOf<FileDeclaration>()
            val second = PsiParser.parseFile(File(root, "src/Spelled.kt"), null).shouldBeInstanceOf<FileDeclaration>()

            first.filePath shouldBe File(root, "src/../src/Spelled.kt").absolutePath
            second.filePath shouldBe first.filePath
            second.filePath shouldNotBe File(root, "src/Spelled.kt").absolutePath
        }
    }

    "(21) check() のたびに ReportAccumulator と evaluatedViolations が増え、parse cache は増えない" {
        // Konture's JVM wide bookkeeping, which `audited { }` leaves alone: one RuleEvaluation per
        // check(), one entry per distinct normalised violation, and nothing parsed again for a
        // graph already built. The design (2.5) accepts the growth; this is its measure. The
        // violation is keyed by its message and the test location Konture finds on the stack,
        // which here is this file's `audit` helper for every spec, so the class name has to be one
        // no other spec rejects for the entry to be new.
        fixtureProject("src/OnlyHere.kt" to ONLY_HERE_KT) { root ->
            val graph = graphOf(root, "src/OnlyHere.kt")
            val evaluationsBefore = ReportAccumulator.getAllEvaluations().size
            val evaluatedBefore = KontureRuntimeStateProvider.currentState.baselineManager.evaluatedViolations.size
            val parsedBefore = IncrementalAstCache.size

            repeat(3) {
                audit { ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }
            }

            ReportAccumulator.getAllEvaluations().size shouldBe evaluationsBefore + 3
            KontureRuntimeStateProvider.currentState.baselineManager.evaluatedViolations.size shouldBe evaluatedBefore + 1
            IncrementalAstCache.size shouldBe parsedBefore
        }
    }

    "(23) getDeclaredClassFqNames と getDeclaredTypeAliases は 1 ファイルずつの和で、2 回に分けて読んで足しても同じ" {
        // `KontureSymbols.tablesOf` reads the production files and the test files once each and adds the two up.
        fixtureProject(
            "src/main/kotlin/PublicThing.kt" to PUBLIC_THING_KT,
            "src/main/kotlin/Aliases.kt" to "package com.example\n\ntypealias Things = List<PublicThing>\n",
            "src/test/kotlin/Helper.kt" to HELPER_KT,
            "src/test/kotlin/TestAliases.kt" to "package com.example.test\n\nclass Fake\n\ntypealias Fakes = List<Fake>\n",
        ) { root ->
            val production = listOf(File(root, "src/main/kotlin/PublicThing.kt"), File(root, "src/main/kotlin/Aliases.kt"))
            val test = listOf(File(root, "src/test/kotlin/Helper.kt"), File(root, "src/test/kotlin/TestAliases.kt"))

            val classes = PsiParser.getDeclaredClassFqNames(production + test)
            val typeAliases = PsiParser.getDeclaredTypeAliases(production + test)

            classes shouldBe PsiParser.getDeclaredClassFqNames(production) + PsiParser.getDeclaredClassFqNames(test)
            typeAliases shouldBe PsiParser.getDeclaredTypeAliases(production) + PsiParser.getDeclaredTypeAliases(test)
            // Not vacuous: each side brings a class and an alias of its own.
            classes shouldContain "com.example.test.Fake"
            typeAliases.keys shouldContainExactly setOf("com.example.Things", "com.example.test.Fakes")
        }
    }
})
