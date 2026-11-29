package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.DeclarationKind
import me.tbsten.katachi.dsl.KatachiInvalidIdentifierException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.internal.LayoutCaptures
import me.tbsten.katachi.dsl.internal.PathCapture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.test.template.generated

/** The entry at [path], which the spec expects to exist exactly once. */
private fun List<LayoutEntry>.at(path: String): LayoutEntry = single { it.path == path }

class LayoutCaptureSpec : FreeSpec({
    "平坦化の結果が * と同じ" - {
        "/ の途中に書いた capture は \"*\" と同じ shape になる" {
            val named = layoutOf { "feature" / capture("feature") / "src" / "*ViewModel".ktFile() }
            val plain = layoutOf { "feature" / "*" / "src" / "*ViewModel".ktFile() }

            named.shape() shouldBe plain.shape()
            named.shape() shouldBe listOf(
                "feature [Directory]",
                "feature/* [Directory]",
                "feature/*/src [Directory]",
                "feature/*/src/*ViewModel.kt [File]",
            )
        }

        "ブロックとして書いた capture は \"*\" のブロックと同じ shape になる" {
            val named = layoutOf {
                "feature" {
                    capture("feature") {
                        description = "1 feature"
                        "README.md".file()
                    }
                }
            }
            val plain = layoutOf {
                "feature" {
                    "*" {
                        description = "1 feature"
                        "README.md".file()
                    }
                }
            }

            named.shape() shouldBe plain.shape()
        }

        "先頭に書いた capture は \"*\" と同じ shape になる" {
            layoutOf { capture("x") / "a.kt".file() }.shape() shouldBe
                layoutOf { "*" / "a.kt".file() }.shape()
        }

        "capture の下の anyFile と ignore も \"*\" と同じ shape になる" {
            val named = layoutOf {
                "generated" / capture("x") { anyFile() }
                "build" / capture("y") { ignore() }
            }
            val plain = layoutOf {
                "generated" / "*" { anyFile() }
                "build" / "*" { ignore() }
            }

            named.shape() shouldBe plain.shape()
        }

        "ワイルドカードのディレクトリの中に書いた capture も \"*\" と同じ shape になる（プロジェクトを見ていないインデックス）" {
            layoutOf {
                "feature/*" { mainSourceSet / kotlin / capture("pkg") / "*.kt".file() }
            }.shape() shouldBe layoutOf {
                "feature/*" { mainSourceSet / kotlin / "*" / "*.kt".file() }
            }.shape()
        }

        "実プロジェクトの index で展開しても \"*\" と同じ shape になる" {
            val index = moduleIndexOf("feature/home", "feature/settings")

            layoutOf(index) {
                "feature/*" { mainSourceSet / kotlin / capture("pkg") / "*ViewModel".ktFile() }
            }.shape() shouldBe layoutOf(index) {
                "feature/*" { mainSourceSet / kotlin / "*" / "*ViewModel".ktFile() }
            }.shape()
        }

        "required と description も * と同じ" {
            val named = layoutOf {
                capture("x") {
                    description = "説明"
                    "build.gradle.kts".file()
                }
            }

            named.shape() shouldBe listOf(
                "* [Directory] \"説明\"",
                // パスにワイルドカードが残るので required にならない。* と同じ。
                "*/build.gradle.kts [File]",
            )
        }
    }

    "名前の規則" - {
        listOf("1feature", "feat ure", "", "a/b").forEach { name ->
            "識別子の規則に合わない名前 \"$name\" は KatachiInvalidIdentifierException" {
                val failure = shouldThrow<KatachiInvalidIdentifierException> {
                    layoutOf { "feature" / capture(name) / "a.kt".file() }
                }

                failure.kind shouldBe DeclarationKind.Capture
                failure.name shouldBe name
                failure.message!! shouldContain "capture"
                failure.message!! shouldContain "--arg"
            }
        }

        "ハイフンとアンダースコアを含む名前は通る" {
            layoutOf { capture("feature-name_2") / "a.kt".file() }.at("*").captureVariants shouldBe
                listOf(LayoutCaptures(listOf(PathCapture(0, 0, "feature-name_2", null))))
        }
    }
})
