@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FilesRuleBuilder
import io.github.baole.konture.FunctionsRuleBuilder
import io.github.baole.konture.Konture
import io.github.baole.konture.PropertiesRuleBuilder
import io.github.baole.konture.core.model.ViolationReport
import io.github.baole.konture.impl.KontureRuntimeStateProvider
import io.github.baole.konture.impl.PsiParser
import io.github.baole.konture.impl.cache.IncrementalAstCache
import io.github.baole.konture.impl.report.ReportAccumulator
import io.github.baole.konture.scope
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import java.io.File

/** Continues [KontureAssumptionsSpec]. */
class KontureAssumptionsPart5Spec : FreeSpec({
    "(20) 既定の graph に触った例外のスタックには Konture.getProjectGraph があり、利用者の require には無い" {
        // What `KontureFileConstraint` reads off the stack to tell Konture reaching for its default
        // graph from an IllegalArgumentException of the reader's own.
        val fromDefaultGraph = silently { shouldThrow<IllegalArgumentException> { Konture.scope } }
        fromDefaultGraph.stackTrace.any {
            it.className == "io.github.baole.konture.Konture" && it.methodName == "getProjectGraph"
        } shouldBe true

        val mine = shouldThrow<IllegalArgumentException> { require(false) { "mine" } }
        mine.stackTrace.none { it.className == "io.github.baole.konture.Konture" } shouldBe true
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

    "(22) 4 つの *RuleBuilder.check は空の選択でも自分で AssertionError を投げ、allowEmpty() を足して聞き直すと should() があれば空の report、無ければまた投げる" {
        // What `KontureFileConstraint` relies on to tell an empty selection from a rule with no
        // `should()` without reading Konture's message, which is translated by the default locale.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")
            val emptyRules: List<Pair<String, (Boolean, Boolean) -> ViolationReport>> = listOf(
                "io.github.baole.konture.FilesRuleBuilder" to { allow, withShould ->
                    FilesRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().inPackage("com.nowhere..")
                        if (withShould) should() nameEndsWith ".kt"
                    }.check(graph)
                },
                "io.github.baole.konture.ClassesRuleBuilder" to { allow, withShould ->
                    ClassesRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().inPackage("com.nowhere..")
                        if (withShould) should().bePublic()
                    }.check(graph)
                },
                "io.github.baole.konture.FunctionsRuleBuilder" to { allow, withShould ->
                    FunctionsRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().haveName("nothing")
                        if (withShould) should().bePublic()
                    }.check(graph)
                },
                "io.github.baole.konture.PropertiesRuleBuilder" to { allow, withShould ->
                    PropertiesRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().haveName("nothing")
                        if (withShould) should().beVal()
                    }.check(graph)
                },
            )
            for ((builder, rule) in emptyRules) {
                withClue(builder) {
                    val empty = audit { shouldThrow<AssertionError> { rule(false, true) } }
                    empty.stackTrace.first().className shouldBe builder
                    empty.stackTrace.first().methodName shouldBe "check"
                    // The empty selection is asserted before the missing `should()`.
                    audit { shouldThrow<AssertionError> { rule(false, false) } }.message shouldBe empty.message
                    audit { rule(true, true) }.violations.shouldBeEmpty()
                    val noShould = audit { shouldThrow<AssertionError> { rule(true, false) } }
                    noShould.message shouldNotBe empty.message
                    noShould.stackTrace.first().className shouldBe builder
                }
            }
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
