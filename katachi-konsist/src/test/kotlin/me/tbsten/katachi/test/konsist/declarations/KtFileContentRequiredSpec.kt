
@file:Suppress("DEPRECATION")
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi

/**
 * Which lines are required: the ones written with `required(...)`, whatever their name. A line
 * written with `allow(...)` only lets what it matches be, with or without `*` in its name, and an
 * import line always only allows.
 */
class KtFileContentRequiredSpec : FreeSpec({
    "宣言の行" - {
        "allow は名前に * が無くても任意" {
            dumpOf {
                allow(`class`, "Fixed")
                allow(`class`, "*Free")
                allow(`fun`, "main")
                allow(`val`, "TAG")
                allow(`typealias`, "Key")
            } shouldBe """
                optional class{} Fixed
                optional class{} *Free
                optional fun{} main
                optional val{} TAG
                optional typealias{} Key
            """.trimIndent()
        }

        "required は名前に * があってもなくても必須" {
            dumpOf {
                required(`class`, "Fixed")
                required(sealed, type, "*Action")
                required(`fun`, "on*")
                required(`val`, "uiState").type("StateFlow<*>")
                required(`typealias`, "Key")
                required(`fun`, `interface`, "*Listener")
            } shouldBe """
                required class{} Fixed
                required class{sealed}|interface{sealed} *Action
                required fun{} on*
                required val{} uiState type=StateFlow<*>
                required typealias{} Key
                required interface{fun} *Listener
            """.trimIndent()
        }

        "\\* は文字の * なので、allow では任意、required では必須のまま" {
            dumpOf {
                allow(`class`, """Star\*""")
                required(`object`, """Other\*""")
            } shouldBe """
                optional class{} Star\*
                required object{} Other\*
            """.trimIndent()
        }

        "fileName や captureValue を埋めた名前も、書いた語で決まる" {
            dumpOf(fileName = "HomeViewModel", captures = mapOf("feature" to "home")) {
                required(`class`, fileName)
                allow(`object`, "${captureValue("feature")}Module")
            } shouldBe """
                required class{} HomeViewModel
                optional object{} homeModule
            """.trimIndent()
        }

        "禁止の行は必須にならない" {
            dumpOf { not.allow(`class`, "Fixed") }.startsWith("prohibited") shouldBe true
            rulesOf { not.allow(`class`, "Fixed") }.firstDeclaration.required shouldBe false
        }

        "クラスの本体の中でも required と allow を並べて書ける" {
            dumpOf {
                required(`class`, "Host") {
                    required(`val`, "uiState")
                    required(`fun`, "on*")
                    allow(`fun`, "load")
                    allow(companion, `object`, "Companion")
                }
            } shouldBe """
                required class{} Host
                  members:
                    required val{} uiState
                    required fun{} on*
                    optional fun{} load
                    optional object{companion} Companion
            """.trimIndent()
        }
    }
})
