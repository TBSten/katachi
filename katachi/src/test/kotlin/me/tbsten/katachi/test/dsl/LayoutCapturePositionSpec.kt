package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.KatachiAdjacentCaptureException
import me.tbsten.katachi.dsl.KatachiStrayCaptureTokenException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.internal.LayoutCaptures
import me.tbsten.katachi.dsl.internal.PathCapture
import me.tbsten.katachi.dsl.internal.captureToken
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.template.generated

/** The entry at [path], which the spec expects to exist exactly once. */
private fun List<LayoutEntry>.at(path: String): LayoutEntry = single { it.path == path }

/** Adjacent captures, captures embedded outside layout keys, and the positions flattening carries. */
class LayoutCapturePositionSpec : FreeSpec({
    "隣り合う capture" - {
        "capture 同士が間に文字を挟まず並ぶと KatachiAdjacentCaptureException" {
            val failure = shouldThrow<KatachiAdjacentCaptureException> {
                layoutOf { "${capture("a")}${capture("b")}".file() }
            }

            failure.names shouldBe listOf("a", "b")
        }

        "capture の直前が名前の無い * だと KatachiAdjacentCaptureException" {
            val failure = shouldThrow<KatachiAdjacentCaptureException> {
                layoutOf { "*${capture("a")}".file() }
            }

            failure.names shouldBe listOf("a")
        }

        "capture の直後が名前の無い * だと KatachiAdjacentCaptureException" {
            val failure = shouldThrow<KatachiAdjacentCaptureException> {
                layoutOf { "${capture("a")}*".file() }
            }

            failure.names shouldBe listOf("a")
        }

        "間に文字を1つでも挟めば通る" {
            layoutOf { "${capture("a")}-${capture("b")}".file() }.at("*-*").captureVariants
                .single().names shouldBe listOf("a", "b")
        }
    }

    "layout のキー以外に埋め込んだ capture" - {
        "description に埋め込むと KatachiStrayCaptureTokenException" {
            val failure = shouldThrow<KatachiStrayCaptureTokenException> {
                layoutOf { "dir" { description = capture("x") } }
            }

            failure.name shouldBe "x"
            failure.where shouldBe "a description"
        }

        "fileConstraint の名前に埋め込んでも KatachiStrayCaptureTokenException" {
            val failure = shouldThrow<KatachiStrayCaptureTokenException> {
                layoutOf { fileConstraint(capture("x"), check = silent()) }
            }

            failure.name shouldBe "x"
        }

        "テンプレートの戻り値に紛れ込んでも KatachiStrayCaptureTokenException" {
            // capture(...) のトークンは layout のキーだけが読み戻す。この token が、たとえば
            // 外側の capture() を明示的な receiver 経由で呼ぶなどしてファイルの中身に紛れ込んでも、
            // layout のキーには戻らないので同じ例外になる。
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout { "UseCase.kt".file().template { captureToken("leak") } }
                    }
                }
            }

            val failure = shouldThrow<KatachiStrayCaptureTokenException> { arch.generated("UseCase") }
            failure.name shouldBe "leak"
        }
    }

    "平坦化が capture の位置を運ぶ" - {
        "パスの capture はセグメントの位置と名前で記録される" {
            val entries = layoutOf {
                "feature" / capture("feature") / "src" / capture("layer") / "*ViewModel".ktFile()
            }

            entries.at("feature/*/src/*/*ViewModel.kt").captureVariants shouldBe listOf(
                LayoutCaptures(listOf(PathCapture(1, 0, "feature", null), PathCapture(3, 0, "layer", null))),
            )
            entries.at("feature/*").captureVariants shouldBe listOf(
                LayoutCaptures(listOf(PathCapture(1, 0, "feature", null))),
            )
            entries.at("feature").captureVariants shouldBe emptyList()
        }

        "名前の無い * は記録されない" {
            layoutOf { "feature" / "*" / "*ViewModel".ktFile() }
                .forEach { it.captureVariants shouldBe emptyList() }
        }

        "同じパスを名前付きと名前なしで宣言すると variants が2つになり、path は1エントリのまま" {
            val entries = layoutOf {
                "feature" / capture("feature") / "a.kt".file()
                "feature" / "*" / "a.kt".file()
            }

            entries.count { it.path == "feature/*/a.kt" } shouldBe 1
            entries.at("feature/*/a.kt").captureVariants shouldBe listOf(
                LayoutCaptures(listOf(PathCapture(1, 0, "feature", null))),
                LayoutCaptures.NONE,
            )
        }
    }
})
