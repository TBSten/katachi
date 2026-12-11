@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.internal.EvaluationInput
import me.tbsten.katachi.konsist.declarations.internal.PatternCache
import me.tbsten.katachi.konsist.declarations.internal.evaluateWithStandIns
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/** Modifiers that do lead to a declaration are not an error. */
class KtFileContentAttachedModifiersSpec : FreeSpec({
    "宣言につながる修飾子は例外にならない" - {
        "allow(...) に渡した修飾子・種類・anythingElse と、or でつないだ値" {
            shouldNotThrowAny {
                rulesOf {
                    allow(annotated("HiltViewModel"), public, `class`, "A") {
                        allow(private, anythingElse)
                        allow(override, `fun`, "x")
                    }
                    allow(internal or private, data, `object`, "B")
                    allow(annotated("Serializable"), `object` or `class`, "C")
                    allow(const, `val` or `var`, "D")
                    allow(public, `typealias`, "E")
                    not.allow(private, `fun`, "*")
                    not.allow(annotated("Deprecated"), `class`, "F")
                }
            }
        }

        "required(...) に渡した修飾子・種類と、or でつないだ値も使われたと数える" {
            shouldNotThrowAny {
                rulesOf {
                    required(annotated("HiltViewModel"), public, `class`, "A") {
                        required(override, `fun`, "x")
                        required(public or internal, `val`, "y")
                    }
                    required(internal or private, data, `object`, "B")
                    required(`fun`, `interface`, "*Listener")
                    required(const, `val` or `var`, "D")
                    required(public, `typealias`, "E")
                }
            }
        }

        "required(...) の行があっても、どこにも渡さなかった値は DanglingModifiers" {
            danglingOf {
                required(public, `class`, "A")
                internal
            }.line shouldBe "internal"
        }

        "変数に取っておいた修飾子を複数の行に使っても例外にならない" {
            shouldNotThrowAny {
                rulesOf {
                    val priv = private
                    required(priv, `fun`, "a")
                    required(priv, `val`, "b")
                }
            }
        }

        "fileName を読むブロックの stand-in の実行では、条件が偽で使われなかった修飾子を見逃す" {
            val block: KtFileContentScope.() -> Unit = {
                val inject = annotated("Inject")
                if (fileName.endsWith("ViewModel")) required(inject, `class`, fileName)
            }
            shouldNotThrowAny {
                evaluateWithStandIns(block, EvaluationInput("Sample", { it }, PatternCache()), SPEC_SITE)
            }
            danglingOf(block).problem shouldBe KtFileContentLineProblem.DanglingModifiers
        }

        "fileName を読まないブロックの stand-in の実行では DanglingModifiers を投げる" {
            shouldThrow<KatachiKtFileContentLineException> {
                evaluateWithStandIns({ annotated("Inject") }, EvaluationInput("Sample", { it }, PatternCache()), SPEC_SITE)
            }.problem shouldBe KtFileContentLineProblem.DanglingModifiers
        }

        "何も書かないブロックは例外にならない" {
            shouldNotThrowAny { rulesOf { } }
        }
    }
})
