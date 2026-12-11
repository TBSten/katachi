package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.internal.assert
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.processor.process

/** The guard against constraints that were never evaluated, and constraints with no files. */
class FileConstraintUnevaluatedGuardSpec : FreeSpec({
    "未評価ガード" - {
        "FileConstraintCheck を渡さずに validate すると NotEvaluated になる" {
            val recording = RecordingFileConstraint()
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("invoke", check = recording); "*.kt".file() } }
                    }
                }
            }

            val violations = arch.validate(repositoryOf { "alpha" { "A.kt"() } })

            violations.labels() shouldBe listOf("[UncheckedFileConstraint] alpha")
            violations.unchecked().single().reason shouldBe UncheckedFileConstraintReason.NotEvaluated
            violations.unchecked().single().cause shouldBe null
            // 評価されていないのだから、ブロックは一度も走っていない。
            recording.subjects.shouldBeEmpty()
            violations.report().lines().last() shouldBe "1 constraint could not be evaluated."
        }

        "FileConstraintCheck を渡せば出ない" {
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "alpha" { fileConstraint("invoke", check = silentCheck()); "*.kt".file() } }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck()).shouldBeEmpty()
            // 利用者が実際に書くのは assert のほう。ガードが緑を保つのはこちらの綴りでもある。
            shouldNotThrowAny {
                arch.assert(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
            }
            shouldThrow<KatachiArchitectureAssertionError> {
                arch.assert(repositoryOf { "alpha" { "A.kt"() } })
            }.violations.unchecked().single().reason shouldBe UncheckedFileConstraintReason.NotEvaluated
        }

        "制約を1つも書いていない定義では偽陽性が出ない" {
            val arch = layoutArchitecture { "alpha" / "*.kt".file() }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }).shouldBeEmpty()
            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck()).shouldBeEmpty()
        }

        "process(FileConstraintCheck()) 単体では未評価違反が出ない" {
            // ガードは validateWith が足すもの。processor を直接走らせた結果に
            // 「自分が評価しなかった制約」が混ざったら、返り値の意味が変わってしまう。
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = silentCheck())
                        layout {
                            "alpha" { fileConstraint("alpha only", check = silentCheck()); "*.kt".file() }
                        }
                    }
                }
            }

            arch.process(FileConstraintCheck(), repositoryOf { "alpha" { "A.kt"() } }).found().shouldBeEmpty()
        }

        "ディレクトリしか宣言していない役割でも1行目がドットにならない" {
            val arch = architectureOf {
                "build".group {
                    "Generated".role {
                        fileConstraint("role wide", check = silentCheck())
                        layout { "generated" { } }
                    }
                }
            }

            arch.validate(repositoryOf { "generated" { } })
                .unchecked().single().path shouldBe "generated"
        }
    }

    "対象0件" - {
        "違反を1件も出さず、NotEvaluated にもならず、ブロックも呼ばれない" {
            val recording = RecordingFileConstraint()
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" { fileConstraint("nothing yet", check = recording); "*.kt".file() }
                        }
                    }
                }
            }

            // `alpha/` はあるが `.kt` が 1 つも無い。ワイルドカードの宣言が 0 件マッチなのは
            // layout 検査が既に「正常」と決めているので、制約側だけが赤くなってはいけない。
            arch.validate(repositoryOf { "alpha" { } }, FileConstraintCheck()).shouldBeEmpty()
            recording.subjects.shouldBeEmpty()
        }
    }
})
