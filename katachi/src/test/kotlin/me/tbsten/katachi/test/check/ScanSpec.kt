package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.kotlin.ktFile

class ScanSpec : FreeSpec({
    "ルート直下" - {
        "宣言したファイルは違反にならない" {
            layoutArchitecture { ".gitignore".file() }
                .validate(repositoryOf { ".gitignore"() })
                .labels() shouldBe emptyList()
        }

        "宣言のないファイルは Unexpected になる" {
            layoutArchitecture { ".gitignore".file() }
                .validate(repositoryOf { ".gitignore"(); "notes.md"() })
                .labels() shouldBe listOf("[UnexpectedFile] notes.md")
        }

        "宣言のないディレクトリは配下のファイル数によらず1件だけ報告される" {
            layoutArchitecture { ".gitignore".file() }
                .validate(
                    repositoryOf {
                        ".gitignore"()
                        "tmp-experiment" {
                            "a.kt"()
                            "b.kt"()
                            "deep" { "c.kt"() }
                        }
                    },
                )
                .labels() shouldBe listOf("[UnexpectedDirectory] tmp-experiment")
        }
    }

    "宣言済みディレクトリの中" - {
        "空のディレクトリブロックの配下にあるファイルは Unexpected になる" {
            layoutArchitecture { "di" { } }
                .validate(repositoryOf { "di" { "Module.kt"() } })
                .labels() shouldBe listOf("[UnexpectedFile] di/Module.kt")
        }

        "未知のディレクトリはルート直下でなくても打ち切られる" {
            layoutArchitecture { "src" { "App.kt".file() } }
                .validate(
                    repositoryOf {
                        "src" {
                            "App.kt"()
                            "generated" { "a.kt"(); "b.kt"() }
                        }
                    },
                )
                .labels() shouldBe listOf("[UnexpectedDirectory] src/generated")
        }

        "ワイルドカードにマッチするファイルは許可され同じディレクトリの別名は Unexpected になる" {
            layoutArchitecture { "useCase" / "*UseCase".ktFile() }
                .validate(
                    repositoryOf {
                        "useCase" {
                            "GetUserUseCase.kt"()
                            "TokenRefresher.kt"()
                        }
                    },
                )
                .labels() shouldBe listOf("[UnexpectedFile] useCase/TokenRefresher.kt")
        }
    }

    "anyFile" - {
        "直下の任意のファイルを許可する" {
            layoutArchitecture { "generated" { anyFile() } }
                .validate(repositoryOf { "generated" { "a.kt"(); "b.txt"() } })
                .labels() shouldBe emptyList()
        }

        "サブディレクトリは許可しない" {
            layoutArchitecture { "generated" { anyFile() } }
                .validate(repositoryOf { "generated" { "a.kt"(); "nested" { "b.kt"() } } })
                .labels() shouldBe listOf("[UnexpectedDirectory] generated/nested")
        }
    }

    "ignore" - {
        "配下は何階層下でも違反にならない" {
            layoutArchitecture { "build".ignore() }
                .validate(
                    repositoryOf {
                        "build" {
                            "output.jar"()
                            "classes" { "kotlin" { "main" { "App.class"() } } }
                        }
                    },
                )
                .labels() shouldBe emptyList()
        }

        "ブロック内の ignore でも同じ結果になる" {
            layoutArchitecture { "build" { ignore() } }
                .validate(repositoryOf { "build" { "nested" { "output.jar"() } } })
                .labels() shouldBe emptyList()
        }
    }

    "Missing" - {
        "ワイルドカードを含まない宣言に実体が無いと1件報告される" {
            layoutArchitecture { "gradle" / "libs.versions.toml".file() }
                .validate(repositoryOf { })
                .labels() shouldBe listOf("[MissingFile] gradle/libs.versions.toml")
        }

        "実体があれば報告されない" {
            layoutArchitecture { "gradle" / "libs.versions.toml".file() }
                .validate(repositoryOf { "gradle" { "libs.versions.toml"() } })
                .labels() shouldBe emptyList()
        }

        "ワイルドカードを含む宣言はマッチが0件でも報告されない" {
            layoutArchitecture { "repository" / "*Repository".ktFile() }
                .validate(repositoryOf { "repository" { } })
                .labels() shouldBe emptyList()
        }

        "optional を付けた宣言は報告されない" {
            layoutArchitecture { "CHANGELOG.md".file().optional() }
                .validate(repositoryOf { })
                .labels() shouldBe emptyList()
        }

        "ディレクトリは実体が無くても報告されない" {
            layoutArchitecture { "docs" { anyFile() } }
                .validate(repositoryOf { })
                .labels() shouldBe emptyList()
        }
    }
})
