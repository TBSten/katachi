@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.github.baole.konture.core.model.SourceLocation
import io.github.baole.konture.core.model.Subject
import io.github.baole.konture.core.model.Violation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.konture.KatachiKontureParseException
import me.tbsten.katachi.konture.KatachiKontureUnlocatableViolationException
import me.tbsten.katachi.konture.internal.KontureCoveredFiles
import me.tbsten.katachi.konture.internal.SuiteKind
import me.tbsten.katachi.konture.internal.siteOf

/** Continues [KontureFailureSpec]. */
class KontureFailurePart5Spec : FreeSpec({
    "覆っていないファイルを指す Violation" - {
        "KatachiKontureUnlocatableViolationException になる" {
            // Konture never produces one of these from a graph katachi built -- the graph holds
            // the covered files and nothing else -- so the mapping is exercised directly.
            val violation = Violation(
                ruleId = "classes.rule",
                subject = Subject.ClassSubject(
                    fqName = "com.example.Stray",
                    simpleName = "Stray",
                    location = SourceLocation("/repo/src/Stray.kt", line = 3),
                ),
                message = "stray",
            )

            val outside = shouldThrow<KatachiKontureUnlocatableViolationException> {
                siteOf(SuiteKind.Classes, violation, KontureCoveredFiles("/repo", setOf("src/Covered.kt")), NO_GRAPH_NAMES)
            }
            outside.ruleId shouldBe "classes.rule"
            outside.subject shouldBe "com.example.Stray"
            outside.filePath shouldBe "/repo/src/Stray.kt"
            outside.message.orEmpty() shouldContain "not a file this constraint covers"
            outside.message.orEmpty() shouldContain "https://github.com/TBSten/katachi/issues"

            // A different project root is the same mistake from the other side.
            shouldThrow<KatachiKontureUnlocatableViolationException> {
                siteOf(SuiteKind.Classes, violation, KontureCoveredFiles("/elsewhere", setOf("src/Stray.kt")), NO_GRAPH_NAMES)
            }

            // No location at all.
            val unplaced = shouldThrow<KatachiKontureUnlocatableViolationException> {
                siteOf(
                    SuiteKind.Classes,
                    violation.copy(subject = Subject.CustomSubject("nowhere", location = null), sourceLocation = null),
                    KontureCoveredFiles("/repo", setOf("src/Stray.kt")),
                    NO_GRAPH_NAMES,
                )
            }
            unplaced.filePath shouldBe null
        }

        "覆ったファイルの別の綴りは、覆った綴りに戻して報告される" {
            // Konture reports the spelling its parse cache remembers, which can differ from the one
            // katachi asked for (`src/../src/`, `/tmp` against `/private/tmp`). Same file, same block.
            val violation = Violation(
                ruleId = "classes.rule",
                subject = Subject.ClassSubject(
                    fqName = "com.example.Covered",
                    simpleName = "Covered",
                    location = SourceLocation("/repo/src/../src/Covered.kt", line = 3),
                ),
                message = "spelled differently",
            )

            val site = siteOf(SuiteKind.Classes, violation, KontureCoveredFiles("/repo", setOf("src/Covered.kt")), NO_GRAPH_NAMES)

            site.file shouldBe "src/Covered.kt"
            site.declaration shouldBe "Covered"
            site.line shouldBe 3
        }
    }

    "Konture が読めないファイル" - {
        "reason=Failed になり、KatachiKontureParseException が cause になる" {
            fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
                val violations = withUnreadable(File(root, "src/PublicThing.kt")) {
                    kontureRunIn(root) { classes { should().beInternal() } }
                }

                val cause = violations.filterIsInstance<UncheckedFileConstraint>().single()
                    .cause.shouldBeInstanceOf<KatachiKontureParseException>()
                cause.file shouldBe root.fixturePath("src/PublicThing.kt")
                cause.message.orEmpty() shouldContain "Konture could not parse"
                cause.message.orEmpty() shouldContain "report it to Konture"
            }
        }
    }

    "握ってはいけない例外は規則の述語の中からも素通りする" {
        val fatals = listOf<() -> Throwable>(
            { StackOverflowError() },
            { InterruptedException("stop") },
            { NoClassDefFoundError("SomeClass") },
        )

        for (fatal in fatals) {
            val thrown = shouldThrow<Throwable> {
                kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                    classes { should() satisfy { throw fatal() } }
                }
            }
            thrown::class shouldBe fatal()::class
        }
    }
})
