package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem

/** Writing modifiers and annotations in ktFileContent. */
class KtFileContentModifierDslSpec : FreeSpec({
    "修飾子とアノテーション" - {
        "修飾子は . でつなぎ、or でどれかになる" {
            val dump = dumpOf(fileName = "HomeNavKey") {
                required(public, data, `object`, fileName)
                allow(internal or private, data, `object`, "*")
                required(data, public, `class`, "Same")
            }

            dump shouldBe """
                required object{public data} HomeNavKey
                optional object{internal data}|object{private data} *
                required class{public data} Same
            """.trimIndent()
        }

        "annotated は前につなぎ、行頭の . で次の行に続けても同じ宣言に付く" {
            val dump = dumpOf(fileName = "HomeScreen") {
                required(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel")

                required(annotated("Composable"), public, `fun`, fileName)
                required(annotated("Serializable"), data, `object`, fileName)
                allow(annotated("Preview") or annotated("PreviewLightDark"), private, `fun`, "*Preview")
                required(annotated("Serializable"), `object` or `class`, fileName)
            }

            dump shouldBe """
                required class{@HiltViewModel public} HomeScreen supers=[ViewModel]
                required fun{@Composable public} HomeScreen
                required object{@Serializable data} HomeScreen
                optional fun{@Preview private}|fun{@PreviewLightDark private} *Preview
                required object{@Serializable}|class{@Serializable} HomeScreen
            """.trimIndent()
        }

        "annotated をいくつ書いても、すべて付いている必要がある" {
            val dump = dumpOf {
                required(annotated("A", "B"), `class`, "One")
                required(annotated("A"), annotated("B"), `class`, "Two")
                required(annotated("androidx.compose.runtime.Composable"), `fun`, "Three")
            }

            dump shouldBe """
                required class{@A @B} One
                required class{@A @B} Two
                required fun{@androidx.compose.runtime.Composable} Three
            """.trimIndent()
        }

        "単独の行の annotated は次の宣言に付かない（隠れた状態を持たないので、無視せず例外にする）" {
            shouldThrow<KatachiKtFileContentLineException> {
                dumpOf {
                    annotated("Orphan")
                    required(`class`, "A")
                }
            }.problem shouldBe KtFileContentLineProblem.DanglingModifiers
        }

        "修飾子は種類にも、or で組んだ種類にもかけられる" {
            val dump = dumpOf {
                allow(const, `val` or `var`, "*")
                allow(sealed, type, "*Action")
                required(public, data, `class`, "Wrapped")
            }

            dump shouldBe """
                optional val{const} *
                optional class{sealed}|interface{sealed} *Action
                required class{public data} Wrapped
            """.trimIndent()
        }
    }
})
