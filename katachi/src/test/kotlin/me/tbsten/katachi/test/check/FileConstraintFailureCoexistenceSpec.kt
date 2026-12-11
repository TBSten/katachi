package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.IOException
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.test.dsl.files.failingAt

/**
 * The sentences a report ends with: the unindented full stops, which is what tells them apart
 * from a block's own lines (indented) and from the summary and truncation lines (neither ends
 * in a full stop).
 */
private fun List<Violation>.tailSentences(): List<String> = report().lines()
    .filter { it.isNotBlank() && !it.startsWith(" ") && !it.startsWith("[") && it.endsWith('.') }

/** A failing file constraint next to the other failures of the same run. */
class FileConstraintFailureCoexistenceSpec : FreeSpec({
    "他の失敗との共存" - {
        "末尾の3文が並び、ファイルも検査も制約もそれぞれ数えられる" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            // `src` はモジュール探索が降りていかないディレクトリ。降りる場所で
                            // `isDirectory` を落とすと、走査より前のモジュール探索が素通しで
                            // 投げてしまい、このスペックの本題に届かない。
                            "src" {
                                fileConstraint("invoke", check = throwing { IllegalStateException("constraint boom") })
                                anyFile()
                            }
                        }
                    }
                }
            }
            val tree = repositoryOf { "src" { "A.kt"(); "Broken.kt"() } }
                .failingAt("/repo/src/Broken.kt") { IOException("cannot read it") }

            val violations = arch.validate(
                tree,
                FileConstraintCheck(),
                ThrowingProcessor { IllegalStateException("check boom") },
            )

            violations.labels() shouldBe listOf(
                "[UncheckedFile] src/Broken.kt",
                "[UncheckedFileConstraint] src",
                "[UncheckedCheck] .",
            )
            violations.tailSentences() shouldBe listOf(
                "1 file could not be checked.",
                "1 constraint could not be evaluated.",
                "1 check could not be run.",
            )
        }

        "打ち切っても末尾の件数行は消えない" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("invoke", check = throwing { IllegalStateException("boom") })
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                .report(maxViolations = 0)
                .lines().last() shouldBe "1 constraint could not be evaluated."
        }

        "複数落ちれば複数形になる" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("first", check = throwing { IllegalStateException("boom") })
                                fileConstraint("second", check = throwing { IllegalStateException("boom") })
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                .report().lines().last() shouldBe "2 constraints could not be evaluated."
        }
    }
})
