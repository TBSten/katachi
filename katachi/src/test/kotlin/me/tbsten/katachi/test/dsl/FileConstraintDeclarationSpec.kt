package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.ModuleResolver
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.internal.ModuleIndex
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.kotlin.ktFile

/** Records how often it was evaluated. Nothing in step 4 evaluates one, which is the point. */
private class CountingFileConstraint : FileConstraint {
    var invocations: Int = 0

    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> {
        invocations++
        return emptyList()
    }
}

/** The `kotlin` source directory, written out so that this spec needs no module package. */
private const val KOTLIN_DIRECTORY: String = "kotlin"

/**
 * Where a constraint was written, and that declaring one evaluates nothing.
 *
 * What a constraint ends up *covering* is [FileConstraintCoverageSpec]'s; what refuses to be written
 * at all is [FileConstraintRefusalSpec]'s.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.dsl` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class FileConstraintDeclarationSpec : FreeSpec({
    "宣言位置" - {
        "名前を省略しても利用者の行を指す" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint(check = silent())
                        layout { "useCase" / "*.kt".file() }
                    }
                }
            }

            // この行番号はファイル内の位置に依存する。上のブロックを動かしたら直すこと。
            arch.declaredFileConstraints().single().declaredAt shouldBe
                DeclarationSite("FileConstraintDeclarationSpec.kt", 45)
        }

        "名前を付けても利用者の行を指す" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" {
                                fileConstraint("invoke を持つこと", check = silent())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            // この行番号はファイル内の位置に依存する。
            val declared = arch.declaredFileConstraints().single()
            declared.name shouldBe "invoke を持つこと"
            declared.declaredAt shouldBe DeclarationSite("FileConstraintDeclarationSpec.kt", 62)
        }

        "declaredAt を明示で渡せる" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("x", DeclarationSite("DomainRules.kt", 12), check = silent())
                        layout { "useCase" / "*.kt".file() }
                    }
                }
            }

            arch.declaredFileConstraints().single().declaredAt shouldBe
                DeclarationSite("DomainRules.kt", 12)
        }
    }

    "宣言しただけでは走らない" - {
        "architecture { } の構築でも layout の評価でも FileConstraint は呼ばれない" {
            val counting = CountingFileConstraint()

            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = counting)
                        layout {
                            "useCase" {
                                fileConstraint("in a block", check = counting)
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            counting.invocations shouldBe 0
            arch.declaredFileConstraints().size shouldBe 2
            counting.invocations shouldBe 0
        }
    }

    "flattenLayout の出力は制約の有無で変わらない" - {
        "ディレクトリのブロックを含む layout のエントリが完全に一致する" {
            val withFileConstraints = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("role wide", check = silent())
                        layout {
                            "core/domain" {
                                fileConstraint("in core/domain", check = silent())
                                mainSourceSet / KOTLIN_DIRECTORY / "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }
            val withoutFileConstraints = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "core/domain" {
                                mainSourceSet / KOTLIN_DIRECTORY / "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }

            withFileConstraints.flattenLayout().shape() shouldBe withoutFileConstraints.flattenLayout().shape()
            withFileConstraints.flattenLayout().shape() shouldBe listOf(
                "core [Directory]",
                "core/domain [Directory]",
                "core/domain/src [Directory]",
                "core/domain/src/main [Directory]",
                "core/domain/src/main/kotlin [Directory]",
                "core/domain/src/main/kotlin/*UseCase.kt [File]",
            )
        }

        "Role.flattenLayout も一致する" {
            val withFileConstraint = architecture {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "useCase" {
                                fileConstraint("invoke を持つこと", check = silent())
                                "*UseCase".ktFile()
                            }
                        }
                    }
                }
            }
            val withoutFileConstraint = architecture {
                "domain".group {
                    "UseCase".role {
                        layout { "useCase" { "*UseCase".ktFile() } }
                    }
                }
            }

            val index = ModuleIndex.unresolved(ModuleResolver.Conventional)
            withFileConstraint.allRoles.single().flattenLayout(index).shape() shouldBe
                withoutFileConstraint.allRoles.single().flattenLayout(index).shape()
        }
    }
})
