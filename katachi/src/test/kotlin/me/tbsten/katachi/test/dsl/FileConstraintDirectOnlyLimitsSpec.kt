package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.KatachiFileConstraintDirectOnlyCoversNothingException
import me.tbsten.katachi.dsl.KatachiFileConstraintDirectOnlyWithoutDirectoryException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.kotlin.ktsFile

/** Where DirectOnly cannot be written, and a DirectOnly that covers nothing. */
class FileConstraintDirectOnlyLimitsSpec : FreeSpec({
    "ディレクトリを持たない場所では書けない" - {
        "役割直下に書くと architecture { } の評価中に落ちる" {
            val thrown = shouldThrow<KatachiFileConstraintDirectOnlyWithoutDirectoryException> {
                architecture {
                    "util".group {
                        "Util".role {
                            fileConstraint("stdlib only", scope = FileConstraintRange.DirectOnly, check = silent())
                            layout { "util" { "*.kt".file() } }
                        }
                    }
                }
            }

            thrown.name shouldBe "stdlib only"
            thrown.declaredAt.fileName shouldBe "FileConstraintDirectOnlyLimitsSpec.kt"
            thrown.message shouldContain "FileConstraintDirectOnlyLimitsSpec.kt:"
        }

        "layout { } 直下に書くと layout の評価時に落ちる" {
            val arch = architecture {
                "util".group {
                    "Util".role {
                        layout {
                            fileConstraint(scope = FileConstraintRange.DirectOnly, check = silent())
                            "*.kt".file()
                        }
                    }
                }
            }

            val thrown = shouldThrow<KatachiFileConstraintDirectOnlyWithoutDirectoryException> {
                arch.declaredFileConstraints()
            }
            thrown.name shouldBe null
        }

        "\"\" { } の中に書くと layout の評価時に落ちる" {
            val arch = architecture {
                "build".group {
                    "Settings".role {
                        layout {
                            fileConstraint("root project", scope = FileConstraintRange.DirectOnly, check = silent())
                            "settings.gradle".ktsFile()
                        }
                    }
                }
            }

            shouldThrow<KatachiFileConstraintDirectOnlyWithoutDirectoryException> {
                arch.declaredFileConstraints()
            }
        }
    }

    "覆うものが無い DirectOnly" - {
        "直下にファイル宣言が無いと layout の評価時に落ちる" {
            val arch = architecture {
                "util".group {
                    "Util".role {
                        layout {
                            "util" {
                                fileConstraint("stdlib only", scope = FileConstraintRange.DirectOnly, check = silent())
                                "ksp" { "*.kt".file() }
                            }
                        }
                    }
                }
            }

            val thrown = shouldThrow<KatachiFileConstraintDirectOnlyCoversNothingException> {
                arch.declaredFileConstraints()
            }
            thrown.name shouldBe "stdlib only"
            thrown.layoutPath shouldBe "util"
            thrown.declaredAt.fileName shouldBe "FileConstraintDirectOnlyLimitsSpec.kt"
        }

        "module が足す build.gradle.kts だけでは覆うものがあることにならない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "core/domain" {
                                fileConstraint("module root", scope = FileConstraintRange.DirectOnly, check = silent())
                                mainSourceSet / FILE_CONSTRAINT_DIRECT_ONLY_KOTLIN_DIRECTORY / "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }

            shouldThrow<KatachiFileConstraintDirectOnlyCoversNothingException> {
                arch.declaredFileConstraints()
            }.layoutPath shouldBe "core/domain"
        }

        "DirectOnly でない制約は覆うものが無くても従来どおり落ちない" {
            val arch = architecture {
                "build".group {
                    "Generated".role {
                        layout {
                            "generated" {
                                fileConstraint("nothing declared", check = silent())
                            }
                        }
                    }
                }
            }

            arch.declaredFileConstraints().single().name shouldBe "nothing declared"
        }
    }
})
