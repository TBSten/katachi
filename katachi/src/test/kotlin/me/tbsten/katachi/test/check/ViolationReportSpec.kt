package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.UnexpectedDirectory
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.kotlin.ktsFile

class ViolationReportSpec : FreeSpec({
    "Unexpected なファイル" - {
        val definition = architectureOf {
            "domain".group {
                "UseCase".role { layout { "core/domain/useCase" / "*UseCase".ktFile() } }
                "Repository".role { layout { "core/domain/repository" / "*Repository".ktFile() } }
            }
        }
        val tree = repositoryOf {
            "core/domain" {
                "TokenRefresher.kt"()
                "useCase" { "GetUserUseCase.kt"() }
                "repository" { "UserRepository.kt"() }
            }
        }

        "移動先の候補にファイル名のパターンが添えられ貼り付けられる DSL 断片が出る" {
            definition.validate(tree).report() shouldBe
                """
                Katachi check failed: 1 violation (Unexpected: 1)

                [UnexpectedFile] core/domain/TokenRefresher.kt
                  No role is defined for this file.

                  Nearby locations:
                    domain.UseCase    core/domain/useCase/ (*UseCase.kt)
                    domain.Repository core/domain/repository/ (*Repository.kt)

                  How to fix:
                    - Move it to one of the locations above, with a name matching the pattern in parentheses
                    - Delete it if it is not needed
                    - Add a new role for it:
                        "TokenRefresher".role {
                          layout {
                            "core/domain" / "TokenRefresher".ktFile()
                          }
                        }
                """.trimIndent()
        }

        "ルートを渡すとパスと移動先は file URI になり、DSL 断片は相対のまま" {
            definition.validate(tree).report(projectRoot = FsPath.of("/repo")) shouldBe
                """
                Katachi check failed: 1 violation (Unexpected: 1)

                [UnexpectedFile] file:///repo/core/domain/TokenRefresher.kt
                  No role is defined for this file.

                  Nearby locations:
                    domain.UseCase    file:///repo/core/domain/useCase/ (*UseCase.kt)
                    domain.Repository file:///repo/core/domain/repository/ (*Repository.kt)

                  How to fix:
                    - Move it to one of the locations above, with a name matching the pattern in parentheses
                    - Delete it if it is not needed
                    - Add a new role for it:
                        "TokenRefresher".role {
                          layout {
                            "core/domain" / "TokenRefresher".ktFile()
                          }
                        }
                """.trimIndent()
        }

        "グロブの文字を名前に含む実在ファイルも file URI になる" {
            val bracketed = repositoryOf {
                "core/domain" {
                    "[id].kt"()
                    "useCase" { "GetUserUseCase.kt"() }
                    "repository" { "UserRepository.kt"() }
                }
            }
            val firstViolationLine = definition.validate(bracketed).report(projectRoot = FsPath.of("/repo"))
                .lines().first { it.startsWith("[UnexpectedFile]") }
            firstViolationLine shouldBe "[UnexpectedFile] file:///repo/core/domain/%5Bid%5D.kt"
        }

        "出力に ANSI エスケープと非 ASCII の記号が含まれない" {
            definition.validate(tree).report().all { it.code in 0x20..0x7E || it == '\n' } shouldBe true
            definition.validate(tree).report(projectRoot = FsPath.of("/repo/日本 語"))
                .all { it.code in 0x20..0x7E || it == '\n' } shouldBe true
        }

        "anyFile の置き場所にはパターンが添えられず Move の行は今までの文のまま" {
            val open = architectureOf {
                "domain".group {
                    "UseCase".role { layout { "core/domain/useCase" { anyFile() } } }
                }
            }
            val report = open.validate(repositoryOf { "core/domain" { "TokenRefresher.kt"(); "useCase" { "A.kt"() } } }).report()

            report.lines().filter { it.contains("domain.UseCase") || it.startsWith("    - Move") } shouldBe listOf(
                "    domain.UseCase core/domain/useCase/",
                "    - Move it to one of the locations above",
            )
        }
    }

    "Unexpected なディレクトリ" - {
        "打ち切ったことと対処が出る" {
            layoutArchitecture { ".gitignore".file() }
                .validate(repositoryOf { ".gitignore"(); "tmp-experiment" { "a.kt"(); "b.kt"() } })
                .report() shouldBe
                """
                Katachi check failed: 1 violation (Unexpected: 1)

                [UnexpectedDirectory] tmp-experiment
                  No role is defined for this directory. Nothing below it was checked.

                  How to fix:
                    - Delete it if it is not needed
                    - Declare what belongs in it in the layout of an existing role
                    - Add a new role for it:
                        "TmpExperiment".role {
                          layout {
                            "tmp-experiment".ignore()
                          }
                        }
                """.trimIndent()
        }
    }

    "DSL 断片" - {
        "近い配置場所が無ければ移動の案内を出さず拡張子ごとの記法で断片を出す" {
            layoutArchitecture { ".gitignore".file() }
                .validate(repositoryOf { ".gitignore"(); "build.gradle.kts"(); "libs.versions.toml"() })
                .report() shouldBe
                """
                Katachi check failed: 2 violations (Unexpected: 2)

                [UnexpectedFile] build.gradle.kts
                  No role is defined for this file.

                  How to fix:
                    - Delete it if it is not needed
                    - Add a new role for it:
                        "BuildGradle".role {
                          layout {
                            "build.gradle".ktsFile()
                          }
                        }

                [UnexpectedFile] libs.versions.toml
                  No role is defined for this file.

                  How to fix:
                    - Delete it if it is not needed
                    - Add a new role for it:
                        "LibsVersionsToml".role {
                          layout {
                            "libs.versions.toml".file()
                          }
                        }
                """.trimIndent()
        }
    }
})
