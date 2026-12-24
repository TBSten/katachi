@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FunctionsRuleBuilder
import io.github.baole.konture.Konture
import io.github.baole.konture.PropertiesRuleBuilder
import io.github.baole.konture.core.model.Severity
import io.github.baole.konture.core.model.Subject
import io.github.baole.konture.core.model.Violation
import io.github.baole.konture.core.model.ViolationReport
import io.github.baole.konture.impl.BaselineSerializer
import io.github.baole.konture.impl.KontureRuntimeStateProvider
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.konture.internal.audited
import me.tbsten.katachi.konture.konture
import me.tbsten.katachi.test.fixture.fixtureProject

/** Continues [KontureAssumptionsSpec]: what a violation carries (subject names, suppression), what the baseline leaves in the report, and the HTML report. */
class KontureReportAssumptionsSpec : FreeSpec({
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

    "(13) @Suppress(\"konture:classes.rule\") を付けたクラスの Violation は isSuppressed = true" {
        fixtureProject("src/Suppressed.kt" to SUPPRESSED_CLASS_KT) { root ->
            val graph = graphOf(root, "src/Suppressed.kt")

            val report = audit { ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }

            val violation = report.violations.single()
            violation.subject.name shouldBe "com.example.Suppressed"
            violation.isSuppressed shouldBe true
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
})
