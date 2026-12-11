package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

/** Scanning with several Roles, equivalent notations, and git's directories. */
class ScanRolesAndGitSpec : FreeSpec({
    "複数の役割" - {
        "1つのファイルに2つの役割がマッチしてもエラーにはならず、重なりの Warning だけが出る" {
            // The two declarations overlap on `core/GetUser.kt` without being the same text
            // (`core/*.kt` vs `core/GetUser.kt`). The walk allows the file — a file is fine
            // as long as *some* role allows it — and reports the overlap itself as the
            // `AmbiguousLayout` warning no comparison of the pattern text could have found.
            val violations = architectureOf {
                "domain".group {
                    "UseCase".role { layout { "core" / "*.kt".file() } }
                    "Api".role { layout { "core" / "GetUser.kt".file() } }
                }
            }.validate(repositoryOf { "core" { "GetUser.kt"() } })

            violations.labels() shouldBe listOf("[AmbiguousLayout] core/GetUser.kt")
            violations.map { it.severity } shouldBe listOf(Severity.Warning)
        }

        "役割ごとの宣言は合わせて1つの allow list になる" {
            architectureOf {
                "domain".group {
                    "UseCase".role { layout { "core" / "*UseCase".ktFile() } }
                    "Repository".role { layout { "core" / "*Repository".ktFile() } }
                }
            }
                .validate(
                    repositoryOf {
                        "core" {
                            "GetUserUseCase.kt"()
                            "UserRepository.kt"()
                            "TokenRefresher.kt"()
                        }
                    },
                )
                .labels() shouldBe listOf("[UnexpectedFile] core/TokenRefresher.kt")
        }
    }

    "記法の等価性" - {
        "スラッシュ連結と入れ子ブロックで検査結果が同じになる" {
            val tree = repositoryOf { "src" { "main" { "App.kt"(); "notes.txt"() } } }
            val chained = layoutArchitecture { "src" / "main" / "App".ktFile() }
            val nested = layoutArchitecture { "src" { "main" { "App".ktFile() } } }

            chained.validate(tree).labels() shouldBe listOf("[UnexpectedFile] src/main/notes.txt")
            chained.validate(tree).labels() shouldBe nested.validate(tree).labels()
        }
    }

    "git のディレクトリ" - {
        ".git はどの階層にあっても files の指定によらず違反にならない" {
            // `repositoryOf` already puts `.git/HEAD` at the root; a nested one stands for a
            // submodule checked out as a directory.
            layoutArchitecture {
                ".gitignore".file()
                "module" { }
            }
                .validate(
                    repositoryOf {
                        ".gitignore"()
                        "module" { ".git" { "HEAD"() } }
                    },
                )
                .labels() shouldBe emptyList()
        }

        "worktree やサブモジュールの .git ファイルも違反にならない" {
            // In a worktree and in a submodule `.git` is a file that points at the real
            // repository. `gradlew` is the root marker here, so the walk reaches the file.
            val tree = fakeFileSystem(workingDirectory = "/repo") {
                "/repo" {
                    ".git"()
                    "gradlew"()
                    "module" { ".git"() }
                }
            }

            layoutArchitecture {
                "gradlew".file()
                "module" { }
            }.validate(tree).labels() shouldBe emptyList()
        }

        ".gradle と .idea は宣言が無ければほかのディレクトリと同じく Unexpected になる" {
            layoutArchitecture {
                ".gitignore".file()
                "module" { }
            }
                .validate(
                    repositoryOf {
                        ".gitignore"()
                        ".gradle" { "cache.bin"() }
                        ".idea" { "workspace.xml"() }
                        "module" { ".gradle" { "cache.bin"() } }
                    },
                )
                .labels() shouldBe listOf(
                    "[UnexpectedDirectory] .gradle",
                    "[UnexpectedDirectory] .idea",
                    "[UnexpectedDirectory] module/.gradle",
                )
        }

        ".idea を ignore すれば中は見ない" {
            layoutArchitecture {
                ".gitignore".file()
                ".idea".ignore()
            }
                .validate(
                    repositoryOf {
                        ".gitignore"()
                        ".idea" { "workspace.xml"(); "codeStyles" { "Project.xml"() } }
                    },
                )
                .labels() shouldBe emptyList()
        }

        ".idea の中に宣言したファイルは役割に入る" {
            val definition = layoutArchitecture { ".idea" / "codeStyles" / "Project.xml".file() }
            val tree = repositoryOf { ".idea" { "codeStyles" { "Project.xml"() } } }

            definition.validate(tree).labels() shouldBe emptyList()
            definition.process(tree) { context -> context.filesOf(context.roles.single()) } shouldBe
                listOf(".idea/codeStyles/Project.xml")
        }

        "gradle wrapper は役割を書かない限り Unexpected になる" {
            layoutArchitecture { "gradle" / "libs.versions.toml".file() }
                .validate(
                    repositoryOf {
                        "gradle" {
                            "libs.versions.toml"()
                            "wrapper" { "gradle-wrapper.properties"() }
                        }
                    },
                )
                .labels() shouldBe listOf("[UnexpectedDirectory] gradle/wrapper")
        }
    }
})
