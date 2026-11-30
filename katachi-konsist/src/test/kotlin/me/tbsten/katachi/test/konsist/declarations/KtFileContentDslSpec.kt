package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class KtFileContentDslSpec : FreeSpec({
    "要点の例（ViewModel のファイル）" - {
        "package・import・アノテーション・親の型・メンバが Kotlin のファイルと同じ並びで模型になる" {
            val dump = dumpOf(fileName = "HomeViewModel") {
                `package`("com.example.feature.**")

                `import`("kotlin.**")
                `import`("kotlinx.coroutines.**")
                `import`("androidx.**")
                `import`("com.example.domain.**")

                required(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel") {
                        required(public, `val`, "uiState").type("StateFlow<${fileName.replace("ViewModel", "UiState")}>")
                        allow(public, `fun`, "on*")().returns("Unit")
                        allow(private, anythingElse)
                    }
            }

            dump shouldBe """
                package com.example.feature.**
                import kotlin.** optional
                import kotlinx.coroutines.** optional
                import androidx.** optional
                import com.example.domain.** optional
                required class{@HiltViewModel public} HomeViewModel supers=[ViewModel]
                  members:
                    required val{public} uiState type=StateFlow<HomeUiState>
                    optional fun{public} on* params=() returns=Unit
                    anythingElse {private}
            """.trimIndent()
        }
    }

    "行を書かなかった種類は、空の allow list として残る" - {
        "宣言だけを書けば、package と import の行は空" {
            val rules = rulesOf(fileName = "GetUserUseCase") { required(`interface`, fileName) }

            rules.dump() shouldBe "required interface{} GetUserUseCase"
            rules.packages.shouldBeEmpty()
            rules.imports.shouldBeEmpty()
        }

        "import だけを書けば、宣言の一覧は空のまま残る（deny by default で何も許さない）" {
            val rules = rulesOf {
                `import`("**")
                not.`import`("android.**")
            }

            rules.dump() shouldBe """
                import ** optional
                import android.** prohibited
            """.trimIndent()
            rules.declarations.entries.shouldBeEmpty()
        }

        "{ } を付けないクラスの行はメンバを見ない。空の { } はメンバを 1 つも置かない" {
            val dump = dumpOf {
                required(`class`, "Free")
                required(`class`, "Empty") { }
            }

            dump shouldBe """
                required class{} Free
                required class{} Empty
                  members: (none)
            """.trimIndent()
        }

        "何も書かなければ空の模型になる" {
            rulesOf { }.isEmpty shouldBe true
        }
    }

    "package" - {
        "パスのパターンと matchingDirectory" {
            val dump = dumpOf {
                `package`("com.example.feature.**")
                `package`(matchingDirectory)
                not.`package`("com.example.legacy.**").except("com.example.legacy.compat")
            }

            dump shouldBe """
                package com.example.feature.**
                package (matching directory)
                not package com.example.legacy.** except [com.example.legacy.compat]
            """.trimIndent()
        }
    }

    "import" - {
        "許可の ** と、後ろの層の禁止" {
            val dump = dumpOf {
                `import`("**")
                not.`import`("me.tbsten.katachi.docs.**")
                not.`import`("me.tbsten.katachi.template.**")
            }

            dump shouldBe """
                import ** optional
                import me.tbsten.katachi.docs.** prohibited
                import me.tbsten.katachi.template.** prohibited
            """.trimIndent()
        }
    }

    "宣言の種類" - {
        "種類ごとの行と type" {
            val dump = dumpOf {
                required(`class`, "A")
                required(`interface`, "B")
                required(`object`, "C")
                required(type, "D")
                required(`fun`, "e")
                required(`val`, "f")
                required(`var`, "g")
                required(`typealias`, "H")
            }

            dump shouldBe """
                required class{} A
                required interface{} B
                required object{} C
                required class{}|interface{}|object{} D
                required fun{} e
                required val{} f
                required var{} g
                required typealias{} H
            """.trimIndent()
        }

        "種類は値なので or で組める" {
            val dump = dumpOf(fileName = "HomeUiState") {
                required(`class` or `interface`, fileName)
                allow(internal or private, `class` or `object`, "*State")
                allow(`val` or `var`, "*")
            }

            dump shouldBe """
                required class{}|interface{} HomeUiState
                optional class{internal}|object{internal}|class{private}|object{private} *State
                optional val{}|var{} *
            """.trimIndent()
        }

        "利用者の拡張プロパティがファイル直下とクラスの中の両方で使える" {
            val dump = dumpOf(fileName = "HomeUiState") {
                required(classOrInterface, fileName) {
                    allow(classOrInterface, "*")
                }
            }

            dump shouldBe """
                required class{}|interface{} HomeUiState
                  members:
                    optional class{}|interface{} *
            """.trimIndent()
        }

        "fun interface は allow(`fun`, `interface`, …)" {
            dumpOf { allow(`fun`, `interface`, "*Listener") } shouldBe "optional interface{fun} *Listener"
        }
    }
})
