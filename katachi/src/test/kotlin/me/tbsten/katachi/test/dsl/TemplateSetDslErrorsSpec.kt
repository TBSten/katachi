@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException.Problem
import me.tbsten.katachi.dsl.architecture

/** Mistakes in declaring a template set. */
class TemplateSetDslErrorsSpec : FreeSpec({
    "宣言の誤り" - {
        "外側で値を読むと行番号つきの ValueReadOutsideMember になる" {
            var line = 0
            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture {
                    "feature".group {
                        "NewFeature".templateSet {
                            // Kotlin attributes a read of a local delegated property to the line of its
                            // declaration, so that is the line the exception can point at.
                            val withTest by booleanParameter(default = true); line = Throwable().stackTrace.first().lineNumber
                            if (withTest) template("a.Test")
                            template("a.Screen")
                        }
                    }
                }
            }

            thrown.problem shouldBe Problem.ValueReadOutsideMember
            thrown.templateSet shouldBe "feature.NewFeature"
            thrown.name shouldBe "withTest"
            thrown.declaredAt.fileName shouldBe "TemplateSetDslErrorsSpec.kt"
            thrown.declaredAt.lineNumber shouldBe line
        }

        "パラメータの既定値に別のパラメータの値を使っても ValueReadOutsideMember になる" {
            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture {
                    "Set".templateSet {
                        val name by stringParameter()
                        val alias by stringParameter(default = "${name}Alias")
                        template("a.B") { arg("alias", alias) }
                    }
                }
            }

            thrown.problem shouldBe Problem.ValueReadOutsideMember
            thrown.name shouldBe "name"
        }

        "メンバが 0 個だと Empty になり、組の宣言の行を指す" {
            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture { "Set".templateSet { title = "none" } }
            }

            thrown.problem shouldBe Problem.Empty
            thrown.declaredAt.fileName shouldBe "TemplateSetDslErrorsSpec.kt"
        }

        "入れ子のスコープで同じ名前のパラメータを宣言すると 2 つの行を持つ DuplicateParameter になる" {
            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture {
                    "Set".templateSet {
                        run {
                            val name by stringParameter()
                            template("a.B") { arg("name", name) }
                        }
                        run {
                            val name by stringParameter()
                            template("a.C") { arg("name", name) }
                        }
                    }
                }
            }

            thrown.problem shouldBe Problem.DuplicateParameter
            thrown.name shouldBe "name"
            (thrown.firstDeclaredAt?.lineNumber ?: 0) shouldBe (thrown.declaredAt.lineNumber - 4)
        }

        "by を書き忘れたパラメータは UnboundParameter になる" {
            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture {
                    "Set".templateSet {
                        @Suppress("UNUSED_VARIABLE")
                        val name = stringParameter()
                        template("a.B")
                    }
                }
            }

            thrown.problem shouldBe Problem.UnboundParameter
        }

        "template と onExisting という名前のパラメータは ReservedParameterName になる" {
            val byTemplate = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture {
                    "Set".templateSet {
                        val template by stringParameter()
                        template("a.B") { arg("x", template) }
                    }
                }
            }
            val byOnExisting = shouldThrow<KatachiInvalidTemplateSetException> {
                architecture {
                    "Set".templateSet {
                        val onExisting by stringParameter()
                        template("a.B") { arg("x", onExisting) }
                    }
                }
            }

            byTemplate.problem shouldBe Problem.ReservedParameterName
            byTemplate.name shouldBe "template"
            byOnExisting.problem shouldBe Problem.ReservedParameterName
            byOnExisting.name shouldBe "onExisting"
        }
    }
})
