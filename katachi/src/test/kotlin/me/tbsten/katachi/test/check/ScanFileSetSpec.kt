package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.internal.GitTrackedFileSystem
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

/** The set of files the scan checks, and where it starts. */
class ScanFileSetSpec : FreeSpec({
    "検査対象のファイル集合" - {
        val tree = fakeFileSystem(workingDirectory = "/repo") {
            "/repo" {
                "gradlew"()
                "local.properties"()
                "build" { "output.jar"() }
            }
        }
        val definition = layoutArchitecture { "gradlew".file() }

        "git が見せないファイルは宣言が無くても違反にならない" {
            val tracked = GitTrackedFileSystem(tree, FsPath.of("/repo"), listOf("gradlew"))

            definition.validate(tracked).labels() shouldBe emptyList()
        }

        "ファイルツリーをそのまま走査すると同じファイルが Unexpected になる" {
            definition.validate(tree).labels() shouldBe listOf(
                "[UnexpectedDirectory] build",
                "[UnexpectedFile] local.properties",
            )
        }

        "ignore 対象の中で追跡しているファイル" - {
            // `.idea/*` with `!.idea/codeStyles/`: git reports the tracked `Project.xml` and
            // nothing else below `.idea`, while `workspace.xml` sits on disk next to it.
            val ideTree = fakeFileSystem(workingDirectory = "/repo") {
                "/repo" {
                    "gradlew"()
                    ".gradle" { "cache.bin"() }
                    ".idea" {
                        "workspace.xml"()
                        "codeStyles" { "Project.xml"() }
                    }
                }
            }
            val tracked = GitTrackedFileSystem(
                ideTree,
                FsPath.of("/repo"),
                listOf("gradlew", ".idea/codeStyles/Project.xml"),
            )

            "宣言どおりに見える" {
                val declared = layoutArchitecture {
                    "gradlew".file()
                    ".idea" / "codeStyles" / "Project.xml".file()
                }

                declared.validate(tracked).labels() shouldBe emptyList()
                declared.process(tracked) { context -> context.filesOf(context.roles.single()) } shouldBe
                    listOf(".idea/codeStyles/Project.xml", "gradlew")
            }

            "ワイルドカードで宣言しても追跡しているファイルだけが役割に入る" {
                // A wildcard never becomes a required file, so `labels()` alone would stay
                // empty even if the walk skipped `.idea` altogether. The files the role
                // holds are what proves the walk went in.
                val declared = layoutArchitecture {
                    "gradlew".file()
                    ".idea" / "codeStyles" / "*.xml".file()
                }

                declared.validate(tracked).labels() shouldBe emptyList()
                declared.process(tracked) { context -> context.filesOf(context.roles.single()) } shouldBe
                    listOf(".idea/codeStyles/Project.xml", "gradlew")
            }

            "宣言が無ければ .idea が Unexpected になる" {
                layoutArchitecture { "gradlew".file() }
                    .validate(tracked)
                    .labels() shouldBe listOf("[UnexpectedDirectory] .idea")
            }

            "追跡していないファイルは宣言があっても Missing になる" {
                layoutArchitecture {
                    "gradlew".file()
                    ".idea" / "codeStyles" / "Project.xml".file()
                    ".idea" / "workspace.xml".file()
                }
                    .validate(tracked)
                    .labels() shouldBe listOf("[MissingFile] .idea/workspace.xml")
            }

            "git が何も報告しない .gradle は宣言が無くても見えない" {
                layoutArchitecture {
                    "gradlew".file()
                    ".idea" / "codeStyles" / "Project.xml".file()
                }
                    .validate(tracked)
                    .labels() shouldBe emptyList()
            }
        }
    }

    "走査の起点" - {
        "作業ディレクトリがサブモジュールでもリポジトリルートから走査する" {
            val tree = repositoryOf(workingDirectory = "/repo/app/src") {
                ".gitignore"()
                "app" { "src" { "App.kt"() } }
            }

            layoutArchitecture {
                ".gitignore".file()
                "app" / "src" / "App".ktFile()
            }.validate(tree).labels() shouldBe emptyList()
        }
    }
})
