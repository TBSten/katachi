
@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.test.report.reportForTest
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konture.KatachiKontureDefaultGraphException
import me.tbsten.katachi.konture.KatachiKontureDirectAssertionException
import me.tbsten.katachi.konture.KatachiKontureEmptySelectionException
import me.tbsten.katachi.konture.KatachiKontureGraphIncompleteException
import me.tbsten.katachi.konture.KatachiKontureNoExpectationException
import me.tbsten.katachi.konture.KatachiKontureNoKotlinFilesException
import me.tbsten.katachi.konture.KatachiKontureParseException
import me.tbsten.katachi.konture.KatachiKontureRuleRefusedException
import me.tbsten.katachi.konture.KatachiKontureUnlocatableViolationException
import me.tbsten.katachi.konture.konture

/**
 * What every way a `konture { }` constraint can fail to answer at all comes out as, seen through
 * the real report — the counterpart of `:katachi`'s `FileConstraintFailureSpec`, one module over.
 *
 * Nine exceptions end at `[UncheckedFileConstraint] reason=Failed`, each pinned once here or in
 * [KontureShadowSpec]:
 * 1. graph construction lost a file ([KatachiKontureGraphIncompleteException])
 * 2. the block declared no rule ([KatachiKontureNoExpectationException])
 * 3. the covered files hold no `.kt` Konture can parse ([KatachiKontureNoKotlinFilesException])
 * 4. a rule has no `should()` ([KatachiKontureRuleRefusedException]) — and only that; an
 *    `AssertionError` a predicate threw while the rule ran is (6), not this
 * 5. a rule selected nothing and does not say `allowEmpty()` ([KatachiKontureEmptySelectionException])
 * 6. an `AssertionError` came out of the block itself, or out of a predicate while a rule was
 *    being evaluated ([KatachiKontureDirectAssertionException], told apart by `suite`)
 * 7. the block reached Konture's default graph ([KatachiKontureDefaultGraphException]) — the
 *    shadowed spelling is pinned by [KontureShadowSpec], the unshadowed one here; a `require`
 *    of the reader's own is not dressed up as this
 * 8. a violation pointed outside the covered files ([KatachiKontureUnlocatableViolationException])
 * 9. Konture's parser threw on a file that exists ([KatachiKontureParseException])
 *
 * **Why (1) is triggered by deleting a file rather than by a filesystem quirk.** This backend
 * asks Konture to parse the same absolute paths katachi's own walk already found. If the files
 * on disk never change between that walk and Konture's read, the two counts always agree —
 * `KontureAssumptionsSpec` pins what Konture returns, and nothing there produces a mismatch on
 * its own. The only way to provoke one without editing production code is to change the disk
 * between the two reads, which one constraint's side effect can do to a second constraint's
 * parse in the same run.
 */
class KontureFailureSpec : FreeSpec({
    "graph の生成が落ちる" - {
        "reason=Failed になり、KatachiKontureGraphIncompleteException が cause になる" {
            fixtureProject(
                "gradlew" to "#!/bin/sh\n",
                "src/A.kt" to PUBLIC_THING_KT,
                "src/B.kt" to INTERNAL_THING_KT,
            ) { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "domain".group {
                        "UseCase".role {
                            layout {
                                "gradlew".file()
                                "src" {
                                    "*.kt".file()
                                    // Declared before the konture { } constraint below so that it
                                    // runs first (FileConstraintFailureSpec pins declaration order as
                                    // evaluation order). It deletes B.kt, which katachi's own walk
                                    // already counted into `subject.files` for both constraints —
                                    // Konture, reading the files afterwards, sees one fewer than
                                    // katachi asked for.
                                    fileConstraint(
                                        "B.kt を消す",
                                        check = FileConstraint { subject ->
                                            File("${subject.projectRoot}/src/B.kt").delete()
                                            emptyList()
                                        },
                                    )
                                    "規約".konture { classes { should().beInternal() } }
                                }
                            }
                        }
                    }
                }

                val violations = projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())

                val unchecked = violations.filterIsInstance<UncheckedFileConstraint>()
                    .single { it.constraintName == "規約" }
                unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
                val cause = unchecked.cause.shouldBeInstanceOf<KatachiKontureGraphIncompleteException>()
                cause.given shouldBe 2
                cause.visible shouldBe 1

                val report = violations.reportForTest()
                report shouldContain "[UncheckedFileConstraint] src"
                report shouldContain "Cause: me.tbsten.katachi.konture.KatachiKontureGraphIncompleteException: " +
                    "Katachi asked Konture for 2 files and got 1 back."
                report shouldContain "${STEP}${STEP}- Read the cause above: it says what stopped the constraint"
                report shouldContain "${STEP}${STEP}- If the cause is a KatachiInternalException, report it at " +
                    "https://github.com/TBSten/katachi/issues"
            }
        }
    }

    "規則を 1 つも書かないブロック" - {
        "reason=Failed になり、KatachiKontureNoExpectationException が cause になる" {
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
            }

            val unchecked = violations.filterIsInstance<UncheckedFileConstraint>().single()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            unchecked.cause.shouldBeInstanceOf<KatachiKontureNoExpectationException>()

            val report = violations.reportForTest()
            report shouldContain "Cause: me.tbsten.katachi.konture.KatachiKontureNoExpectationException"
            report shouldContain "declares no rule"
            report shouldContain "${STEP}${STEP}- Read the cause above: it says what stopped the constraint"
        }
    }

    "覆ったファイルに .kt が1つも無い" - {
        "reason=Failed になり、KatachiKontureNoKotlinFilesException が cause になる" {
            val violations = kontureRun(
                "src/notes.md" to "# notes\n",
                declarations = listOf("notes.md"),
            ) {
                classes { should().beInternal() }
            }

            val unchecked = violations.filterIsInstance<UncheckedFileConstraint>().single()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            unchecked.cause.shouldBeInstanceOf<KatachiKontureNoKotlinFilesException>().given shouldBe 1

            val report = violations.reportForTest()
            report shouldContain "Cause: me.tbsten.katachi.konture.KatachiKontureNoKotlinFilesException"
            report shouldContain "none of them a .kt file Konture can parse"
        }
    }
})
