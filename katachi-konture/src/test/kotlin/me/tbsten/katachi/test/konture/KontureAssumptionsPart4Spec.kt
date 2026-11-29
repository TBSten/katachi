@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FileDeclaration
import io.github.baole.konture.Konture
import io.github.baole.konture.core.model.Severity
import io.github.baole.konture.core.model.ViolationReport
import io.github.baole.konture.impl.BaselineSerializer
import io.github.baole.konture.impl.KontureRuntimeStateProvider
import io.github.baole.konture.impl.PsiParser
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.konture.internal.audited

/** Continues [KontureAssumptionsSpec]. */
class KontureAssumptionsPart4Spec : FreeSpec({
    "(15) *RuleBuilder.check() は呼び出したスレッドで完結し、Konture.parallel を読まない" {
        // `audited { }` switches thread local state; that only works if the predicates run on the
        // thread that called `check()`. Konture reads `parallel` in `KontureContext.verifyAll` alone.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")
            val seen = mutableSetOf<Thread>()
            val parallelBefore = Konture.parallel
            Konture.parallel = true
            try {
                audit {
                    ClassesRuleBuilder(graph).apply {
                        allowEmpty()
                        should() satisfy { seen += Thread.currentThread(); true }
                    }.check(graph)
                }
            } finally {
                Konture.parallel = parallelBefore
            }
            seen shouldBe setOf(Thread.currentThread())
        }
    }

    "(16) Konture の baseline で抑えた違反も ViolationReport.violations には残る" {
        // katachi promises that only its own baseline applies. That holds because Konture builds
        // the report it returns before matching the violations against its baseline; the baseline
        // decides what is thrown and logged, not what is reported. Pinned by writing a baseline that
        // matches the violation -- in Konture's own format, from Konture's own normalised record of
        // it -- and reading the same rule back under it.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")
            val rule = { ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }
            audit(rule).violations.size shouldBe 1

            val baseline = File(root, "konture-baseline.json")
            val evaluated = KontureRuntimeStateProvider.currentState.baselineManager.evaluatedViolations.toList()
            evaluated.any { it.message.contains("com.example.PublicThing") } shouldBe true
            silently { BaselineSerializer.writeViolationsToFile(baseline, evaluated) }
            System.setProperty(Konture.PROPERTY_BASELINE_PATH, baseline.absolutePath)
            try {
                // The baseline is in effect: with failOnSeverity = ERROR the same rule no longer throws.
                withFailOnSeverity(Severity.ERROR) { silently(rule) }
                // And in audit mode the report still carries the violation the baseline suppressed.
                audit(rule).violations.map { it.subject.name } shouldBe listOf("com.example.PublicThing")
            } finally {
                System.clearProperty(Konture.PROPERTY_BASELINE_PATH)
            }
        }
    }

    "(17) Konture は既定で check() ごとに HTML レポートを書き、katachi の audited { } はそれを止める。cache と baseline は既定で書かれない" {
        // Konture's default `reportPath` ends in `.html`, and that alone enables its HTML writer
        // on every `check()` -- audit mode (failOnSeverity = null) does not stop it. `audited { }`
        // therefore also points `reportPath` away from a report suffix; this is what proves that
        // both halves are true for 1.0.1. The report lands under `user.dir`, the module directory
        // under Gradle, so it is deleted first and looked for afterwards.
        val userDir = File(System.getProperty("user.dir"))
        val reportDir = File(userDir, "build/reports/konture")
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")
            val rule = { ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }

            reportDir.deleteRecursively()
            audit(rule)
            File(reportDir, "konture-report.html").isFile shouldBe true

            reportDir.deleteRecursively()
            audited(rule)
            reportDir.exists() shouldBe false

            kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) { classes { should().beInternal() } }
            reportDir.exists() shouldBe false
        }

        Konture.cacheEnabled shouldBe false
        File(userDir, ".konture").exists() shouldBe false
        File(userDir, "konture-baseline.json").exists() shouldBe false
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

    "(19) should() 無しの AssertionError は *RuleBuilder.check が投げ、satisfy { } の中の AssertionError はそうでない" {
        // What `KontureFileConstraint` reads off the first stack frame to tell a refused rule from
        // a predicate that asserted.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")

            val refused = audit {
                shouldThrow<AssertionError> { ClassesRuleBuilder(graph).apply { allowEmpty() }.check(graph) }
            }
            refused.stackTrace.first().className shouldBe "io.github.baole.konture.ClassesRuleBuilder"
            refused.stackTrace.first().methodName shouldBe "check"

            val fromPredicate = audit {
                shouldThrow<AssertionError> {
                    ClassesRuleBuilder(graph).apply {
                        allowEmpty()
                        should() satisfy { throw AssertionError("mine") }
                    }.check(graph)
                }
            }
            fromPredicate.stackTrace.first().className shouldNotStartWith "io.github.baole.konture."
        }
    }
})
