package me.tbsten.katachi.test.template

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException.Problem
import me.tbsten.katachi.dsl.template

/** Generating a template set: its members together, each with only the values it was passed. */
class TemplateSetGenerationSpec : FreeSpec({
    "メンバと値" - {
        "1 回の生成で全メンバのパスと中身が、書いた順に出る" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                template("feature.FeatureScreen") { arg("name", name) }
                template("feature.FeatureViewModel") { arg("name", name) }
            }

            arch.generated(set, mapOf("name" to "Home")).entries.map { it.key to it.value } shouldContainExactly listOf(
                "feature/HomeScreen.kt" to "screen Home",
                "feature/HomeViewModel.kt" to "vm Home state=true size=1",
            )
        }

        "メンバごとに違う値を渡すと別のパスになる" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                template("feature.FeatureScreen") { arg("name", name) }
                template("feature.FeatureViewModel") { arg("name", "${name}Main") }
            }

            arch.generatedPaths(set, mapOf("name" to "Home")) shouldContainExactly
                listOf("feature/HomeMainViewModel.kt", "feature/HomeScreen.kt")
        }

        "Boolean と Int と enum の arg は --arg と同じ綴りで届く" {
            val arch = templateSetArchitecture {
                template("feature.FeatureViewModel") {
                    arg("name", "Home")
                    arg("withState", false)
                    arg("size", 3)
                }
                template("feature.Branchy") {
                    arg("name", "Home")
                    arg("mode", BranchMode.Extra)
                    arg("extra", "x")
                }
            }

            arch.generated(set) shouldContainExactly mapOf(
                "feature/HomeViewModel.kt" to "vm Home state=false size=3",
                "feature/HomeBranchy.kt" to "branchy Home Extra x",
            )
        }

        "メンバのブロックで組のパラメータの値を式に組み立てて渡せる" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                val withState by booleanParameter(default = false)
                template("feature.FeatureViewModel") {
                    arg("name", name)
                    arg("withState", withState)
                }
            }

            arch.generated(set, mapOf("name" to "Home", "withState" to "true")) shouldContainExactly
                mapOf("feature/HomeViewModel.kt" to "vm Home state=true size=1")
        }

        "arg を書かなかった同名の値はメンバに届かない" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                // name を渡さない: 組に同名のパラメータがあっても FeatureScreen には届かない。
                template("feature.FeatureScreen")
                template("feature.FeatureViewModel") { arg("name", name) }
            }

            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> {
                arch.generated(set, mapOf("name" to "Home"))
            }
            thrown.problem shouldBe Problem.Missing
            thrown.member shouldBe "feature.FeatureScreen"
            thrown.names shouldContainExactly listOf("name")
        }
    }

    "メンバの値の誤り" - {
        "必須のパラメータに arg が無いと Missing で、文面が arg の書き足しと template の行を案内する" {
            val arch = templateSetArchitecture {
                template("feature.FeatureTest") { arg("name", "Home") }
            }

            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { arch.generated(set) }

            thrown.problem shouldBe Problem.Missing
            thrown.names shouldContainExactly listOf("suffix")
            thrown.message!! shouldContain """arg("suffix", ...)"""
            thrown.message!! shouldContain """template("feature.FeatureTest") at ${thrown.declaredAt}"""
            thrown.message!! shouldNotContain "--arg suffix"
            thrown.declaredAt.fileName shouldBe "TemplateSetGenerationSpec.kt"
            thrown.templateSetDeclaredAt.fileName shouldBe "TemplateSetSpecSupport.kt"
        }

        "知らない arg の名前は UnknownName で、受け付ける名前が並ぶ" {
            val arch = templateSetArchitecture {
                template("feature.FeatureViewModel") {
                    arg("name", "Home")
                    arg("typo", "x")
                }
            }

            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { arch.generated(set) }

            thrown.problem shouldBe Problem.UnknownName
            thrown.names shouldContainExactly listOf("typo")
            thrown.accepted shouldContainExactly listOf("name", "size", "withState")
            thrown.message!! shouldContain "Accepted names: name, size, withState."
        }

        "メンバの別の分岐のパラメータ名は arg に書ける" {
            val arch = templateSetArchitecture {
                // extra は mode == Extra の分岐でだけ宣言される。arg に書いても、その分岐に入らなければ使われないだけ。
                template("feature.Branchy") {
                    arg("name", "Home")
                    arg("extra", "x")
                }
            }

            arch.generated(set) shouldContainExactly mapOf("feature/HomeBranchy.kt" to "branchy Home Plain")
        }

        "メンバが読めない値は InvalidValue で、元の例外を cause に持つ" {
            val arch = templateSetArchitecture {
                template("feature.FeatureViewModel") {
                    arg("name", "Home")
                    arg("withState", "maybe")
                }
            }

            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { arch.generated(set) }

            thrown.problem shouldBe Problem.InvalidValue
            thrown.names shouldContainExactly listOf("withState")
            thrown.cause!!.message!! shouldContain "withState"
        }
    }
})
