package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.kotlin.ktsFile

class FileConstraintDirectOnlySpec : FreeSpec({
    "覆う範囲" - {
        "ネストしたディレクトリブロックのファイルは覆わない" {
            val arch = architecture {
                "util".group {
                    "Util".role {
                        layout {
                            "util" {
                                fileConstraint("stdlib only", scope = FileConstraintRange.DirectOnly, check = silent())
                                "*.kt".file()
                                "ksp" { "*.kt".file() }
                            }
                        }
                    }
                }
            }

            val coverage = arch.declaredFileConstraints().single().coverage
            coverage.covers("util/Strings.kt") shouldBe true
            coverage.covers("util/ksp/Symbols.kt") shouldBe false
        }

        "/ で1段下に宣言したファイルもネストしたブロックと同じく覆わない" {
            val arch = architecture {
                "util".group {
                    "Util".role {
                        layout {
                            "util" {
                                fileConstraint("stdlib only", scope = FileConstraintRange.DirectOnly, check = silent())
                                "*.kt".file()
                                "ksp" / "*.kt".file()
                            }
                        }
                    }
                }
            }

            val coverage = arch.declaredFileConstraints().single().coverage
            coverage.covers("util/Strings.kt") shouldBe true
            coverage.covers("util/ksp/Symbols.kt") shouldBe false
        }

        "scope を書かないか Subtree なら従来どおり部分木全体を覆う" {
            val arch = architecture {
                "util".group {
                    "Util".role {
                        layout {
                            "util" {
                                fileConstraint("subtree", check = silent())
                                fileConstraint("explicit subtree", scope = FileConstraintRange.Subtree, check = silent())
                                fileConstraint("direct", scope = FileConstraintRange.DirectOnly, check = silent())
                                "*.kt".file()
                                "ksp" { "*.kt".file() }
                            }
                        }
                    }
                }
            }

            val (subtree, explicitSubtree, direct) = arch.declaredFileConstraints()
            subtree.name shouldBe "subtree"
            subtree.coverage.covers("util/ksp/Symbols.kt") shouldBe true
            explicitSubtree.coverage.covers("util/ksp/Symbols.kt") shouldBe true
            direct.name shouldBe "direct"
            direct.coverage.covers("util/ksp/Symbols.kt") shouldBe false
        }

        "ブロック自身の anyFile() は覆い、子ディレクトリの anyFile() は覆わない" {
            val arch = architecture {
                "build".group {
                    "Generated".role {
                        layout {
                            "generated" {
                                fileConstraint("top level only", scope = FileConstraintRange.DirectOnly, check = silent())
                                anyFile()
                                "nested" { anyFile() }
                            }
                        }
                    }
                }
            }

            val coverage = arch.declaredFileConstraints().single().coverage
            coverage.covers("generated/Whatever.kt") shouldBe true
            coverage.covers("generated/nested/Whatever.kt") shouldBe false
        }

        "** を含む宣言は直下のファイル宣言として数えない" {
            val arch = architecture {
                "doc".group {
                    "Doc".role {
                        layout {
                            "doc" {
                                fileConstraint("index only", scope = FileConstraintRange.DirectOnly, check = silent())
                                "README.md".file()
                                "**/*.md".file()
                            }
                        }
                    }
                }
            }

            val coverage = arch.declaredFileConstraints().single().coverage
            coverage.covers("doc/README.md") shouldBe true
            coverage.covers("doc/guide/Intro.md") shouldBe false
        }

        "module ブロックでは直下のファイル宣言だけを覆い、build.gradle.kts は覆わない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "core/domain" {
                                fileConstraint("module root", scope = FileConstraintRange.DirectOnly, check = silent())
                                "README.md".file()
                                mainSourceSet / FILE_CONSTRAINT_DIRECT_ONLY_KOTLIN_DIRECTORY / "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }

            val coverage = arch.declaredFileConstraints().single().coverage
            coverage.covers("core/domain/README.md") shouldBe true
            coverage.covers("core/domain/src/main/kotlin/GetUserUseCase.kt") shouldBe false
            coverage.covers("core/domain/build.gradle.kts") shouldBe false
        }

        "自分で書いた build.gradle.kts は module ブロックの直下として覆う" {
            val arch = architecture {
                "build".group {
                    "Scripts".role {
                        layout {
                            "core/domain" {
                                fileConstraint("build script", scope = FileConstraintRange.DirectOnly, check = silent())
                                "build.gradle".ktsFile()
                            }
                        }
                    }
                }
            }

            arch.declaredFileConstraints().single().coverage
                .covers("core/domain/build.gradle.kts") shouldBe true
        }

        "layoutPath と paths は DirectOnly でも変わらない" {
            val arch = architecture {
                "util".group {
                    "Util".role {
                        layout {
                            "util" {
                                fileConstraint("stdlib only", scope = FileConstraintRange.DirectOnly, check = silent())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val declared = arch.declaredFileConstraints().single()
            declared.layoutPath shouldBe "util"
            declared.paths shouldBe listOf("util")
        }
    }
})
