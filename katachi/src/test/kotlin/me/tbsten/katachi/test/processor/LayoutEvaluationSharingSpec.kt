package me.tbsten.katachi.test.processor

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.LayoutCheck
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.found
import me.tbsten.katachi.test.check.labels
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Sharing layout evaluations does not change the answer. */
class LayoutEvaluationSharingSpec : FreeSpec({
    "評価を分け合っても答えは変わらない" - {
        val definition = architectureOf {
            "feature".group {
                "Module".role {
                    layout {
                        "feature/*" { "src" / "*.kt".file() }
                    }
                }
            }
            "core".group {
                "Data".role {
                    layout {
                        "core/data" { "src" / "Repository.kt".file() }
                        "docs" / "README.md".file()
                    }
                }
            }
        }
        val tree = repositoryOf {
            "feature" {
                "home" { "src" { "Home.kt"() } }
                "settings" { }
            }
            "core" { "data" { "src" { "Repository.kt"(); "Extra.kt"() } } }
            "tmp" { "scratch.txt"() }
        }

        "走査のあとに読んだ declaredEntries は、宣言だけから読んだものと同じ" {
            val afterWalk = definition.process(tree) { context ->
                context.filesOf(context.roles.first())
                context.declaredEntries
            }

            afterWalk.everything() shouldBe definition.flattenLayout().everything()
        }

        "走査より先に読んだ declaredEntries も、宣言だけから読んだものと同じ" {
            val declaredOnly = definition.process(ForbiddenFileSystem) { context -> context.declaredEntries }

            declaredOnly.everything() shouldBe definition.flattenLayout().everything()
        }

        "declaredEntries を先に読んでも、LayoutCheck の違反は変わらない" {
            val fresh = definition.process(LayoutCheck(), tree).found().labels()
            val afterDeclared = definition.process(tree) { context ->
                context.declaredEntries
                LayoutCheck().process(context).found().labels()
            }

            fresh shouldBe listOf(
                "[UnexpectedFile] core/data/src/Extra.kt",
                "[UnexpectedDirectory] tmp",
                "[MissingFile] docs/README.md",
            )
            afterDeclared shouldBe fresh
        }

        "declaredEntries を先に読んでも、各役割のファイルは変わらない" {
            fun Architecture.filesOfEveryRole(readDeclaredFirst: Boolean): List<List<String>> =
                process(tree) { context ->
                    if (readDeclaredFirst) context.declaredEntries
                    context.roles.map { context.filesOf(it) }
                }

            val fresh = definition.filesOfEveryRole(readDeclaredFirst = false)

            fresh shouldBe listOf(
                listOf("feature/home/src/Home.kt"),
                listOf("core/data/src/Repository.kt"),
            )
            definition.filesOfEveryRole(readDeclaredFirst = true) shouldBe fresh
        }
    }
})
