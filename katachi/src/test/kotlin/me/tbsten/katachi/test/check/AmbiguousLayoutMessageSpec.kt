package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.check.AmbiguousLayout
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.kotlin.ktFile

/** The text of the block an ambiguous layout reports. */
class AmbiguousLayoutMessageSpec : FreeSpec({
    "ブロックの文面" - {
        "2つの役割 — Declared by の各行と How to fix の単数形" {
            val definition = architectureOf {
                "group".group {
                    "RoleA".role { layout { "gradle" / "libs.versions.toml".file() } }
                    "RoleB".role { layout { "gradle" / "libs.versions.toml".file() } }
                }
            }
            val violations = definition.validate(repositoryOf { "gradle" { "libs.versions.toml"() } })
            val claims = violations.filterIsInstance<AmbiguousLayout>().single().claims
            val (siteA, siteB) = claims.map { it.declaredAt }

            violations.report() shouldBe
                """
                Katachi check found 1 warning. Warnings never fail the check.

                [AmbiguousLayout] gradle/libs.versions.toml
                  2 roles declare this path, so a file here belongs to all of them.

                  Declared by:
                    group.RoleA $siteA
                    group.RoleB $siteB

                  How to fix:
                    - Keep the path in the role its files belong to, and remove it from the other
                    - Narrow one of them if they are about different files
                """.trimIndent()
        }

        "3つ以上の役割 — 件数と How to fix が複数形になる" {
            val definition = architectureOf {
                "group".group {
                    "RoleA".role { layout { "docs" / "README.md".file() } }
                    "RoleB".role { layout { "docs" / "README.md".file() } }
                    "RoleC".role { layout { "docs" / "README.md".file() } }
                }
            }

            val report = definition.validate(repositoryOf { "docs" { "README.md"() } }).report()

            report shouldContain "3 roles declare this path, so a file here belongs to all of them."
            report shouldContain "- Keep the path in the role its files belong to, and remove it from the others"
            report shouldContain "- Narrow the ones that are about different files"
        }

        "実ファイル単位 — 制約への注意書きと、ファイル向けの How to fix" {
            val definition = architectureOf {
                // Two role names of the same length, so the `Declared by:` column needs no
                // padding and this spec can pin the block as one string.
                "ui".group {
                    "Component".role { layout { "home" { "*".ktFile() } } }
                    "ViewModel".role { layout { "home" { "*ViewModel".ktFile() } } }
                }
            }
            val violations = definition.validate(
                repositoryOf { "home" { "HomeScreen.kt"(); "HomeViewModel.kt"() } },
            )
            val claims = violations.filterIsInstance<AmbiguousLayout>().single().claims
            val (siteA, siteB) = claims.map { it.declaredAt }

            violations.report() shouldBe
                """
                Katachi check found 1 warning. Warnings never fail the check.

                [AmbiguousLayout] home/HomeViewModel.kt
                  2 roles claim this file, so it belongs to all of them.
                  Every constraint those roles declare is checked against it.

                  Declared by:
                    ui.Component $siteA
                    ui.ViewModel $siteB

                  How to fix:
                    - Narrow one of the two declarations so that each of these files is claimed by one role
                    - Or keep the overlap, and make every constraint of both roles hold for these files
                """.trimIndent()
        }

        "実ファイル単位 — 残りのファイルは3件まで並べて、あとは数える" {
            val definition = architectureOf {
                "ui".group {
                    "Component".role { layout { "*" { "*".ktFile() } } }
                    "ViewModel".role { layout { "*" { "*ViewModel".ktFile() } } }
                }
            }
            val tree = repositoryOf {
                "a" { "AViewModel.kt"() }
                "b" { "BViewModel.kt"() }
                "c" { "CViewModel.kt"() }
                "d" { "DViewModel.kt"() }
                "e" { "EViewModel.kt"() }
            }

            val report = definition.validate(tree).report()

            report shouldContain "[AmbiguousLayout] a/AViewModel.kt"
            report shouldContain "Other files: b/BViewModel.kt, c/CViewModel.kt, d/DViewModel.kt, and 1 more"

            val rooted = definition.validate(tree).report(projectRoot = FsPath.of("/repo"))
            rooted shouldContain "[AmbiguousLayout] file:///repo/a/AViewModel.kt"
            rooted shouldContain "Other files: file:///repo/b/BViewModel.kt, file:///repo/c/CViewModel.kt, " +
                "file:///repo/d/DViewModel.kt, and 1 more"
        }

        "実ファイル単位 — 3つ以上の役割で件数と How to fix が複数形になる" {
            val definition = architectureOf {
                "ui".group {
                    "Component".role { layout { "home" { "*".ktFile() } } }
                    "ViewModel".role { layout { "home" { "*ViewModel".ktFile() } } }
                    "Home".role { layout { "home" { "Home*".ktFile() } } }
                }
            }

            val report = definition.validate(repositoryOf { "home" { "HomeViewModel.kt"() } }).report()

            report shouldContain "3 roles claim this file, so it belongs to all of them."
            report shouldContain "- Narrow the declarations so that each of these files is claimed by one role"
            report shouldContain "- Or keep the overlap, and make every constraint of all of them hold for these files"
        }
    }
})
