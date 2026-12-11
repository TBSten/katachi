@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentLineException
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentPatternException
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem
import me.tbsten.katachi.konsist.declarations.KtFileContentPatternKind
import me.tbsten.katachi.konsist.declarations.internal.renderRule
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Parameter lines: mistakes found when the definition is read, and the report. */
class KtFileContentParameterReportSpec : FreeSpec({
    "定義を読んだ時点の誤り" - {
        ": の無い文字列は ParameterWithoutName で、名前としても型としても直し方を出す" {
            ktFileContentParameterLineErrorOf { allow(`fun`, "save")("String", "count: Int") }.let {
                it.problem shouldBe KtFileContentLineProblem.ParameterWithoutName
                it.parameter shouldBe "String"
                it.line shouldBe "fun save(String, count: Int)"
                it.message shouldBe """
                    Parameter "String" of line "fun save(String, count: Int)" at ${it.declaredAt} is not written as "name: Type".
                    A parameter is written the way Kotlin writes it, "name: Type": a name pattern and a type pattern, split at the first ':'.
                    Write "String: Type" if "String" is the name, or "name: String" if it is the type; "*: String" accepts any name.
                """.trimIndent()
            }
            ktFileContentParameterLineErrorOf { allow(`fun`, "find")("id") }.message.orEmpty().lines().last() shouldBe
                "Write \"id: Type\" if \"id\" is the name, or \"name: id\" if it is the type; \"*: id\" accepts any name."
        }

        "名前が空なら ParameterWithoutName" {
            ktFileContentParameterLineErrorOf { required(`fun`, "save")(": Int") }.let {
                it.problem shouldBe KtFileContentLineProblem.ParameterWithoutName
                it.parameter shouldBe ": Int"
                it.message.orEmpty().lines().first() shouldBe
                    "Parameter \": Int\" of line \"fun save(: Int)\" at ${it.declaredAt} has no name before its ':'."
                it.message.orEmpty().lines().last() shouldBe
                    "Write \"name: Int\" with the parameter's name, or \"*: Int\" to accept any name."
            }
        }

        "型が空なら ParameterWithoutType" {
            listOf("id:", "id: ", " id :").forEach { written ->
                ktFileContentParameterLineErrorOf { required(`fun`, "save")(written) }.let {
                    it.problem shouldBe KtFileContentLineProblem.ParameterWithoutType
                    it.parameter shouldBe written.trim()
                    it.message.orEmpty().lines().last() shouldBe
                        "Write \"id: String\" with the parameter's type, or \"id: *\" to accept any type."
                }
            }
        }

        "空・空白だけの文字列は ParameterWithoutName で、空の引数と言う" {
            listOf("", "   ").forEach { written ->
                ktFileContentParameterLineErrorOf { allow(`fun`, "on")(written) }.let {
                    it.problem shouldBe KtFileContentLineProblem.ParameterWithoutName
                    it.message.orEmpty().lines().first() shouldBe "Line \"fun on()\" at ${it.declaredAt} has a blank parameter."
                    it.message.orEmpty().lines().last() shouldBe "Write it as \"name: Type\", such as \"name: String\", or remove it."
                }
            }
        }

        "禁止の行でも同じに断る" {
            ktFileContentParameterLineErrorOf { not.allow(`fun`, "*")("Context") }.let {
                it.problem shouldBe KtFileContentLineProblem.ParameterWithoutName
                it.line shouldBe "not fun *(Context)"
            }
        }

        "文面は ASCII だけ" {
            listOf(
                ktFileContentParameterLineErrorOf { allow(`fun`, "save")("String") },
                ktFileContentParameterLineErrorOf { allow(`fun`, "save")("id:") },
                ktFileContentParameterLineErrorOf { allow(`fun`, "save")(": Int") },
                ktFileContentParameterLineErrorOf { allow(`fun`, "save")(" ") },
            ).forEach { error -> error.message.orEmpty().filter { it.code > 127 } shouldBe "" }
        }

        "architecture { } を読んだ時点で落ちる" {
            shouldThrow<KatachiKtFileContentLineException> {
                architecture {
                    "Controller".role {
                        layout { "src" / "*Controller".ktFile() }
                        ktFileContent {
                            `package`("**")
                            required(`fun`, "register")("Route")
                        }
                    }
                }
            }.problem shouldBe KtFileContentLineProblem.ParameterWithoutName
        }

        "名前のパターンが読めなければ ParameterName の誤りで、名前の部分だけを出す" {
            shouldThrow<KatachiKtFileContentPatternException> { rulesOf { required(`fun`, "x")("[z-a]: String") } }.let {
                it.what shouldBe KtFileContentPatternKind.ParameterName
                it.pattern shouldBe "[z-a]"
            }
        }

        "型のパターンが読めなければ Type の誤りで、型の部分だけを出す" {
            shouldThrow<KatachiKtFileContentPatternException> { rulesOf { required(`fun`, "x")("id: Map<{K, V>") } }.let {
                it.what shouldBe KtFileContentPatternKind.Type
                it.pattern shouldBe "Map<{K, V>"
            }
        }
    }

    "出力" - {
        "規則の描画は書いたとおりの name: Type" {
            rulesOf {
                required(`fun`, "save")("name: String", "*: Int")
                required(`fun`, "load")("name:String")
                not.allow(`fun`, "*")("*: Context")
            }.declarations?.lines.orEmpty().map(::renderRule) shouldBe listOf(
                "fun save(name: String, *: Int)",
                "fun load(name:String)",
                "not fun *(*: Context)",
            )
        }

        "役割ページの表も書いたとおり" {
            val page = rolePageOf {
                "Controller".role {
                    example("HealthController")
                    layout { "web" / "*Controller".ktFile() }
                    ktFileContent {
                        `package`("**")
                        required(`class`, fileName) {
                            required(`fun`, "register")("route: Route")
                            not.allow(`fun`, "*")("*: Context")
                        }
                    }
                }
            }.getValue("Controller.md")

            page shouldContain """
                | Member | |
                |---|---|
                | `fun register(route: Route)` | required |
                | `fun *(*: Context)` | not allowed |
            """.trimIndent()
        }

        "違反の出力は実際の引数を (route: Route) の形で出す" {
            val violations = ktFileContentRun(
                "src/HealthController.kt" to ktFileContentParameterKt("class HealthController {\n    fun register(path: Route) {}\n}"),
                paths = { "src" / "*Controller".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    required(`class`, fileName) { required(`fun`, "register")("route: Route") }
                }
            }

            violations.unsatisfiedLines() shouldBe listOf(
                "src/HealthController.kt: HealthController.register (line 4) | " +
                    "Not allowed: fun register(path: Route) in class HealthController | Expected: fun register(route: Route) | " +
                    "Differs in: parameters (are (path: Route), expected (route: Route))",
            )
        }
    }
})
