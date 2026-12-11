package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe

/** Writing members in ktFileContent, and the example with the template's skeleton. */
class KtFileContentMemberDslSpec : FreeSpec({
    "メンバ" - {
        "UseCase の interface と Default の実装" {
            val dump = dumpOf(fileName = "GetUserUseCase") {
                required(`interface`, fileName) {
                    required(operator, `fun`, "invoke")
                }
                required(`class`, "Default$fileName").superclass(fileName) {
                    required(override, `fun`, "invoke")
                    allow(private, anythingElse)
                }
            }

            dump shouldBe """
                required interface{} GetUserUseCase
                  members:
                    required fun{operator} invoke
                required class{} DefaultGetUserUseCase supers=[GetUserUseCase]
                  members:
                    required fun{override} invoke
                    anythingElse {private}
            """.trimIndent()
        }

        "UiState は val だけ" {
            dumpOf(fileName = "HomeUiState") {
                required(data, `class`, fileName) {
                    allow(`val`, "*")
                }
            } shouldBe """
                required class{data} HomeUiState
                  members:
                    optional val{} *
            """.trimIndent()
        }

        "入れ子のクラスにも { } を付けられ、クラスの中だけの修飾子が使える" {
            val dump = dumpOf {
                required(`class`, fileName) {
                    required(`class`, "Mode") { allow(`val`, "*") }
                    allow(enum, `class`, "*Kind")
                    required(inner, `class`, "Inner")
                    allow(companion, `object`, "Companion")
                    required(protected, abstract, `fun`, "render")
                    allow(lateinit, `var`, "*")
                }
            }

            dump shouldBe """
                required class{} Sample
                  members:
                    required class{} Mode
                      members:
                        optional val{} *
                    optional class{enum} *Kind
                    required class{inner} Inner
                    optional object{companion} Companion
                    required fun{protected abstract} render
                    optional var{lateinit} *
            """.trimIndent()
        }
    }

    "テンプレートと同じ骨組みの例" - {
        "capture の値を埋めた親の型" {
            dumpOf(fileName = "UserRepositoryImpl", captures = mapOf("name" to "User")) {
                required(`class`, fileName).superclass("${captureValue("name")}Repository") {
                    allow(override, `fun`, "*")
                }
            } shouldBe """
                required class{} UserRepositoryImpl supers=[UserRepository]
                  members:
                    optional fun{override} *
            """.trimIndent()
        }
    }
})
