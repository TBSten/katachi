package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/**
 * The `## Kotlin file content` section `ktFileContent { }` puts on its role's page (impl-spec 10):
 * the rules evaluated for the role's example file, as tables.
 */
class KtFileContentDocsSpec : FreeSpec({
    "要点の ViewModel を、役割の例のファイルで表にする" {
        val page = rolePageOf {
            "ViewModel".role {
                example("HomeViewModel")
                layout { "feature" / capture("feature") / "*ViewModel".ktFile() }
                ktFileContent {
                    `package`("com.example.feature.${captureValue("feature")}")
                    `import`("kotlin.**")
                    `import`("com.example.domain.**")
                    not.`import`("android.**").except("android.os.**")
                    required(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel") {
                            required(public, `val`, "uiState").type("StateFlow<${fileName.replace("ViewModel", "UiState")}>")
                            allow(public, `fun`, "on*")().returns("Unit")
                            allow(private, anythingElse)
                        }
                }
            }
        }.getValue("ViewModel.md")

        page shouldContain """
            ## Kotlin file content

            Example: `HomeViewModel.kt`

            | Package |
            |---|
            | `com.example.feature.<feature>` |

            | Import | |
            |---|---|
            | `kotlin.**` | optional |
            | `com.example.domain.**` | optional |
            | `android.**` except `android.os.**` | not allowed |

            | Declaration | |
            |---|---|
            | `@HiltViewModel public class HomeViewModel : ViewModel` | required |

            ### Members of `@HiltViewModel public class HomeViewModel`

            | Member | |
            |---|---|
            | `public val uiState: StateFlow<HomeUiState>` | required |
            | `public fun on*(): Unit` | optional |
            | `private` (anything) | optional |
        """.trimIndent()
    }

    "入れ子のクラス・空の { }・禁止の行・anythingElse・matchingDirectory" {
        val page = rolePageOf {
            "UseCase".role {
                example("GetUserUseCase")
                layout { "domain" / "*UseCase".ktFile() }
                ktFileContent {
                    `package`(matchingDirectory)
                    not.`package`("com.example.legacy.**")
                    required(`interface`, fileName) {
                        required(`class`, "Params") { }
                        required(operator, `fun`, "invoke")
                    }
                    not.allow(`class`, "*Impl").except("DefaultImpl")
                    allow(internal or private, anythingElse)
                    allow(private, anythingElse).count(0..10)
                    allow(anythingElse).count(max = 3)
                    allow(anythingElse)
                }
            }
        }.getValue("UseCase.md")

        page shouldContain """
            | Package |
            |---|
            | (the file's directory) |
            | `com.example.legacy.**` (not allowed) |

            No import line is written, so no import is allowed.

            | Declaration | |
            |---|---|
            | `interface GetUserUseCase` | required |
            | `class *Impl` except `DefaultImpl` | not allowed |
            | `(internal or private)` (anything) | optional |
            | `private` (anything) `.count(0..10)` | optional |
            | (anything) `.count(max = 3)` | optional |
            | (anything) | optional |

            ### Members of `interface GetUserUseCase`

            | Member | |
            |---|---|
            | `class Params` | required |
            | `operator fun invoke(...)` | required |

            ### Members of `class GetUserUseCase.Params`

            No members are allowed.
        """.trimIndent()
    }

    "書いていない種類は表の代わりに、何も許さないと 1 行で書く" {
        val page = rolePageOf {
            "Repository".role {
                example("UserRepository")
                layout { "data" / "*Repository".ktFile() }
                ktFileContent { `import`("kotlinx.**") }
            }
        }.getValue("Repository.md")

        page shouldContain "| Import | |"
        page shouldNotContain "| Package |"
        page shouldNotContain "| Declaration |"
        page shouldContain "No package line is written, so no package may be declared."
        page shouldContain "No declaration line is written, so nothing may be declared in the file."
    }

    "{ } の無いクラスの行は、メンバを何も許さないと書く。関数の行には書かない" {
        val page = rolePageOf {
            "Repository".role {
                example("UserRepository")
                layout { "data" / "*Repository".ktFile() }
                ktFileContent {
                    required(`interface`, fileName)
                    allow(private, `fun`, "helper")
                }
            }
        }.getValue("Repository.md")

        page shouldContain "### Members of `interface UserRepository`\n\nNo members are allowed."
        page shouldNotContain "Members of `fun"
    }

    "メンバの見出しは、行の修飾子と種類を書いたとおりに出す" {
        val page = rolePageOf {
            "Ui".role {
                example("AppButton")
                layout { "ui" / "*".ktFile() }
                ktFileContent {
                    allow(public, enum, `class`, "AppButton*") { allow(anythingElse) }
                    allow(data or enum or value, `class`, "Health")
                }
            }
        }.getValue("Ui.md")

        page shouldContain "### Members of `public enum class AppButton*`"
        page shouldContain "### Members of `(data or enum or value) class Health`"
    }

    "例のファイルで何も書かなくても節を出し、どの種類も何も許さないと書く" {
        val page = rolePageOf {
            "Repository".role {
                example("UserRepository")
                layout { "data" / "*Repository".ktFile() }
                ktFileContent { if (fileName != "UserRepository") required(`class`, fileName) }
            }
        }.getValue("Repository.md")

        page shouldContain """
            ## Kotlin file content

            Example: `UserRepository.kt`

            No package line is written, so no package may be declared.

            No import line is written, so no import is allowed.

            No declaration line is written, so nothing may be declared in the file.
        """.trimIndent()
    }
})
