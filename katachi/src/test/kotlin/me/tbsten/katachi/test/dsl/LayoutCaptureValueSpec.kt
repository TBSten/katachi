package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiCaptureTransformOnMixedTextException
import me.tbsten.katachi.dsl.KatachiChainedCaptureTransformException
import me.tbsten.katachi.dsl.KatachiDerivedCaptureWithoutSourceException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.internal.CaptureTransform
import me.tbsten.katachi.dsl.internal.PathCapture
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.camelCase
import me.tbsten.katachi.dsl.kebabCase
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.pascalCase
import me.tbsten.katachi.dsl.snakeCase

/** The entry at [path], which the spec expects to exist exactly once. */
private fun List<LayoutEntry>.at(path: String): LayoutEntry = single { it.path == path }

/** The same name on the same path has the same value, and derived captures. */
class LayoutCaptureValueSpec : FreeSpec({
    "同じパスで同じ名前は同じ値" - {
        "1つのパスで同じ名前を2回使うと束縛になり、出現が2つ運ばれる" {
            val variant = layoutOf { capture("x") / "a" / capture("x") / "a.kt".file() }
                .at("*/a/*/a.kt").captureVariants.single()

            variant.pathCaptures shouldBe listOf(PathCapture(0, 0, "x", null), PathCapture(2, 0, "x", null))
            variant.names shouldBe listOf("x")
            variant.isBound shouldBe true
        }

        "同じ区切りの中の同名も束縛になる" {
            val variant = layoutOf { "${capture("a")}-${capture("a")}.kt".file() }.at("*-*.kt").captureVariants.single()

            variant.pathCaptures shouldBe listOf(PathCapture(0, 0, "a", null), PathCapture(0, 1, "a", null))
            variant.isBound shouldBe true
        }

        "ブロックをまたいだ入れ子でも同じパスなら束縛になる" {
            layoutOf { capture("x") { capture("x") / "a.kt".file() } }.at("*/*/a.kt").captureVariants.single()
                .isBound shouldBe true
        }

        "同じ役割の別パスで同じ名前を使うのは束縛にならない" {
            val entries = layoutOf {
                "feature" / capture("feature") / "a.kt".file()
                "test" / capture("feature") / "b.kt".file()
            }

            entries.at("feature/*/a.kt").captureVariants.single().names shouldBe listOf("feature")
            entries.at("feature/*/a.kt").captureVariants.single().isBound shouldBe false
            entries.at("test/*/b.kt").captureVariants.single().isBound shouldBe false
        }

        "別の layout ブロックで同じ名前を使うのは束縛にならない" {
            val entries = architecture {
                "group".group {
                    "Role".role {
                        layout { "feature" / capture("feature") / "a.kt".file() }
                        layout { "test" / capture("feature") / "b.kt".file() }
                    }
                }
            }.flattenLayout()

            entries.map { it.path } shouldContainExactlyInAnyOrder listOf(
                "feature",
                "feature/*",
                "feature/*/a.kt",
                "test",
                "test/*",
                "test/*/b.kt",
            )
            entries.flatMap { it.captureVariants }.none { it.isBound } shouldBe true
        }

        "同じ名前の兄弟ディレクトリは別パスなので束縛にならない" {
            val entries = layoutOf {
                capture("x") / "a.kt".file()
                capture("x") / "b.kt".file()
            }

            entries.at("*/a.kt").captureVariants.single().isBound shouldBe false
            entries.at("*/b.kt").captureVariants.single().isBound shouldBe false
        }

        "名前の無い * と同じ区切りの capture は何番目の * かを運ぶ" {
            layoutOf { "*-${capture("source")}.kt".file() }.at("*-*.kt").captureVariants.single()
                .pathCaptures shouldBe listOf(PathCapture(0, 1, "source", null))
        }
    }

    "派生" - {
        "派生は元の名前と変換を運び、平坦化の shape は * と同じ" {
            val named = layoutOf { "feature" / capture("f") / "${capture("f").pascalCase}Screen".ktFile() }
            val plain = layoutOf { "feature" / "*" / "*Screen".ktFile() }

            named.shape() shouldBe plain.shape()
            val variant = named.at("feature/*/*Screen.kt").captureVariants.single()
            variant.pathCaptures shouldBe listOf(
                PathCapture(1, 0, "f", null),
                PathCapture(2, 0, "f", CaptureTransform.PascalCase),
            )
            variant.names shouldBe listOf("f")
            variant.isBound shouldBe true
        }

        "派生が元より上の階層にあっても通る" {
            val variant = layoutOf { capture("m").kebabCase / capture("m") / "a.kt".file() }
                .at("*/*/a.kt").captureVariants.single()

            variant.pathCaptures shouldBe listOf(
                PathCapture(0, 0, "m", CaptureTransform.KebabCase),
                PathCapture(1, 0, "m", null),
            )
        }

        "元の capture が同じパスに無い派生は KatachiDerivedCaptureWithoutSourceException" {
            val failure = shouldThrow<KatachiDerivedCaptureWithoutSourceException> {
                layoutOf { "feature" / "${capture("m").camelCase}Screen".ktFile() }
            }

            failure.name shouldBe "m"
            failure.transform shouldBe "camelCase"
            failure.role shouldBe "group.Role"
            failure.path shouldBe "feature/*Screen.kt"
            failure.message!! shouldContain "capture(\"m\").camelCase"
            failure.message!! shouldContain "drop .camelCase"
        }

        "元が別パスにあっても KatachiDerivedCaptureWithoutSourceException" {
            shouldThrow<KatachiDerivedCaptureWithoutSourceException> {
                layoutOf {
                    "feature" / capture("m") / "a.kt".file()
                    "docs" / "${capture("m").camelCase}.md".file()
                }
            }.name shouldBe "m"
        }

        "変換を2回重ねると KatachiChainedCaptureTransformException" {
            val failure = shouldThrow<KatachiChainedCaptureTransformException> {
                layoutOf { capture("m") / "${capture("m").kebabCase.pascalCase}.kt".file() }
            }

            failure.name shouldBe "m"
            failure.first shouldBe "kebabCase"
            failure.second shouldBe "pascalCase"
            failure.message!! shouldContain "Keep one of .kebabCase and .pascalCase"
        }

        "トークンと文字が混ざった String に変換を掛けると KatachiCaptureTransformOnMixedTextException" {
            val failure = shouldThrow<KatachiCaptureTransformOnMixedTextException> {
                layoutOf { capture("x") / "${capture("x")}Screen".pascalCase.ktFile() }
            }

            failure.names shouldBe listOf("x")
            failure.transform shouldBe "pascalCase"
            failure.text shouldBe "\${capture(\"x\")}Screen"
            failure.message!! shouldContain "\"\${capture(\"x\").pascalCase}Screen\""
        }

        "トークンが2つある String に変換を掛けても KatachiCaptureTransformOnMixedTextException" {
            shouldThrow<KatachiCaptureTransformOnMixedTextException> {
                layoutOf { "${capture("a")}-${capture("b")}".snakeCase / "a.kt".file() }
            }.names shouldBe listOf("a", "b")
        }
    }
})
