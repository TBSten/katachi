package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.kotlin.ktFile

/** How flattening maps Roles, the declaration site, and broken keys. */
class LayoutFlatteningRolesSpec : FreeSpec({
    "役割の対応づけ" - {
        "展開結果は宣言した役割を指す" {
            val entries = layoutOf { ".gitignore".file() }

            entries.single().role.qualifiedName shouldBe "group.Role"
        }

        "同じ役割が同じパスを2回宣言しても1件になる" {
            layoutOf {
                "src" / "main" / "A.kt".file()
                "src" / "main" / "B.kt".file()
            }.shape() shouldBe listOf(
                "src [Directory]",
                "src/main [Directory]",
                "src/main/A.kt [File] required",
                "src/main/B.kt [File] required",
            )
        }

        "別々の役割が同じパスを主張すると役割ごとに1件ずつ出る" {
            val entries = architecture {
                "domain".group {
                    "UseCase".role { layout { "core/domain" { "*UseCase".ktFile() } } }
                    "Repository".role { layout { "core/domain" { "*Repository".ktFile() } } }
                }
            }.flattenLayout()

            entries.filter { it.path == "core/domain" }.map { it.role.qualifiedName } shouldBe
                listOf("domain.UseCase", "domain.Repository")
        }

        "1つの役割が複数の layout ブロックを持てる" {
            val entries = architecture {
                "domain".group {
                    "UseCase".role {
                        layout { "core/domain" { "*UseCase".ktFile() } }
                        layout { "feature/*" { "*UseCase".ktFile() } }
                    }
                }
            }.flattenLayout()

            entries.map { it.path } shouldBe listOf(
                "core",
                "core/domain",
                "core/domain/*UseCase.kt",
                "feature",
                "feature/*",
                "feature/*/*UseCase.kt",
            )
        }

        "役割の展開結果は役割の宣言順に並ぶ" {
            val entries = architecture {
                "a".group { "First".role { layout { "one.txt".file() } } }
                "b".group { "Second".role { layout { "two.txt".file() } } }
            }.flattenLayout()

            entries.map { it.role.qualifiedName } shouldBe listOf("a.First", "b.Second")
        }
    }

    "宣言位置" - {
        "展開結果は利用者が書いた行を指す" {
            val entry = layoutOf { ".gitignore".file() }.single()

            entry.declaredAt.fileName shouldBe "LayoutFlatteningRolesSpec.kt"
            entry.declaredAt.lineNumber shouldBeGreaterThan 0
        }
    }

    "壊れたキー" - {
        "空の階層を含むキーは読めないものとして弾かれる" {
            val failure = shouldThrow<KatachiGlobSyntaxException> {
                layoutOf { "app//ios" { } }
            }

            failure.message!! shouldContain "empty level"
        }

        "先頭のスラッシュも弾かれる" {
            shouldThrow<KatachiGlobSyntaxException> { layoutOf { "/app".file() } }
        }

        "読めない glob 構文は役割と宣言位置つきで弾かれる" {
            val failure = shouldThrow<KatachiGlobSyntaxException> {
                layoutOf { "{a".file() }
            }

            failure.message!! shouldContain "group.Role"
            failure.message!! shouldContain "LayoutFlatteningRolesSpec.kt"
        }
    }
})
