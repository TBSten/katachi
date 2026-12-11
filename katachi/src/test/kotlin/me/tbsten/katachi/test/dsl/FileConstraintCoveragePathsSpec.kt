package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.reportPath

/** layoutPath and reportPath of a file constraint's coverage. */
class FileConstraintCoveragePathsSpec : FreeSpec({
    "layoutPath" - {
        "役割直下と layout { } 直下では null になる" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = silent())
                        layout {
                            fileConstraint("layout wide", check = silent())
                            "useCase" / "*.kt".file()
                        }
                    }
                }
            }

            arch.declaredFileConstraints().map { it.layoutPath } shouldBe listOf(null, null)
        }
    }

    "reportPath" - {
        "ワイルドカードを含まないパスを優先する" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = silent())
                        layout { "feature" / "*" / "useCase" / "*.kt".file() }
                        layout { "core/domain/useCase" / "*.kt".file() }
                    }
                }
            }

            val declared = arch.declaredFileConstraints().single()
            declared.paths shouldBe listOf("feature/*/useCase", "core/domain/useCase")
            declared.reportPath shouldBe "core/domain/useCase"
        }

        "候補が1つも無いときは定義ファイル名になり、ドットにならない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = silent())
                        layout { }
                    }
                }
            }

            val declared = arch.declaredFileConstraints().single()
            declared.paths.shouldBeEmpty()
            declared.reportPath shouldBe "FileConstraintCoveragePathsSpec.kt"
            declared.reportPath shouldNotBe "."
        }

        "ディレクトリしか宣言していない layout でもドットにならない" {
            val arch = architecture {
                "build".group {
                    "Generated".role {
                        fileConstraint("role wide", check = silent())
                        layout { "generated" { } }
                    }
                }
            }

            arch.declaredFileConstraints().single().reportPath shouldBe "generated"
        }
    }
})
