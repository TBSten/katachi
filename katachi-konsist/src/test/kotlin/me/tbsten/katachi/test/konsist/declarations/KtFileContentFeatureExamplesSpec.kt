package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** The design's examples, one feature at a time: modifiers, types, required lines, anythingElse and per-file branches. */
class KtFileContentFeatureExamplesSpec : FreeSpec({
    "修飾子・or・アノテーション" {
        val violations = ktFileContentRun(
            "src/HomeScreen.kt" to """
                package com.example

                @Composable
                fun HomeScreen() {}

                @Preview
                private fun HomeScreenPreview() {}

                @PreviewLightDark
                private fun HomeScreenDarkPreview() {}

                @Serializable
                data object HomeKey

                internal data object Saved

                fun interface ClickListener { fun onClick() }
            """.trimIndent() + "\n",
            "src/OtherScreen.kt" to """
                package com.example

                fun OtherScreen() {}

                @Preview
                fun OtherScreenPreview() {}
            """.trimIndent() + "\n",
            paths = { "src" / "*Screen".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                required(annotated("Composable"), public, `fun`, fileName)
                allow(annotated("Preview") or annotated("PreviewLightDark"), private, `fun`, "*Preview")
                allow(annotated("Serializable"), data.optional(), `object` or `class`, "*Key")
                allow(internal or private, data, `object`, "*")
                allow(`fun`, `interface`, "*Listener") { allow(`fun`, "on*")() }
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "src/OtherScreen.kt: OtherScreen (line 3) | Not allowed: fun OtherScreen() | Expected: @Composable public fun OtherScreen(...) | " +
                "Differs in: annotations (missing: @Composable)",
            "src/OtherScreen.kt: OtherScreenPreview (line 5) | Not allowed: @Preview fun OtherScreenPreview()",
        )
    }

    "型・引数・戻り値" {
        val violations = ktFileContentRun(
            "src/Loader.kt" to """
                package com.example

                class Loader {
                    val state: kotlinx.coroutines.flow.StateFlow<LoaderState> = TODO()
                    fun load(id: String, page: Int): Unit {}
                    fun reset() {}
                    fun onEvent(event: Event) {}
                }
            """.trimIndent() + "\n",
            "src/BrokenLoader.kt" to """
                package com.example

                class BrokenLoader {
                    val state = TODO()
                    fun load(id: Int) {}
                    fun reset(): Boolean = true
                    fun onEvent() {}
                }
            """.trimIndent() + "\n",
            paths = { "src" / "*Loader".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                required(`class`, fileName) {
                    required(`val`, "state").type("StateFlow<*>")
                    required(`fun`, "load")("id: String", "page: Int")
                    required(`fun`, "reset")().returns("Unit")
                    allow(`fun`, "on*")(anyArgs())
                }
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "src/BrokenLoader.kt: BrokenLoader.state (line 4) | Not allowed: val state in class BrokenLoader | " +
                "Expected: val state: StateFlow<*> | Differs in: type (not written, expected StateFlow<*>)",
            "src/BrokenLoader.kt: BrokenLoader.load (line 5) | Not allowed: fun load(id: Int) in class BrokenLoader | " +
                "Expected: fun load(id: String, page: Int) | Differs in: parameters (are (id: Int), expected (id: String, page: Int))",
            "src/BrokenLoader.kt: BrokenLoader.reset (line 6) | Not allowed: fun reset(): Boolean in class BrokenLoader | " +
                "Expected: fun reset(): Unit | Differs in: return type (is Boolean, expected Unit)",
        )
    }

    "必須と任意: required は無ければ違反、allow と import は無くてもよい" {
        val violations = ktFileContentRun(
            "src/Home.kt" to "package com.example\n\nimport com.example.App\nimport androidx.compose.ui.Modifier\n\nclass Home\nobject HomePreview\n",
            "src/Settings.kt" to "package com.example\n\nobject SettingsPreview\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                `import`("com.example.App")
                `import`("androidx.compose.**")
                required(`class`, fileName)
                allow(`object`, "*Preview")
            }
        }

        violations.unsatisfiedLines() shouldBe listOf("src/Settings.kt: Settings | Missing: class Settings")
    }

    "ほかは何でもよい: allow(private, anythingElse) はファイル直下でも効く" {
        val violations = ktFileContentRun(
            "src/Home.kt" to "package com.example\n\nclass Home\nprivate const val TAG = \"x\"\nprivate fun helper() {}\nfun leaked() {}\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                required(`class`, fileName)
                allow(private, anythingElse)
            }
        }

        violations.unsatisfiedLines() shouldBe listOf("src/Home.kt: leaked (line 6) | Not allowed: fun leaked()")
    }

    "ファイルごとの分岐: Default の実装と interface" {
        val violations = ktFileContentRun(
            "nav/HomeScreenNavigator.kt" to "package com.example\n\ninterface HomeScreenNavigator : Navigator\n",
            "nav/DefaultHomeScreenNavigator.kt" to "package com.example\n\nclass DefaultHomeScreenNavigator : HomeScreenNavigator\n",
            "nav/DefaultSettingsScreenNavigator.kt" to "package com.example\n\nclass DefaultSettingsScreenNavigator : Navigator\n",
            paths = { "nav" / "*ScreenNavigator".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                if (fileName.startsWith("Default")) {
                    required(`class`, fileName).superclass(fileName.removePrefix("Default"))
                } else {
                    required(`interface`, fileName).superclass("Navigator")
                }
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "nav/DefaultSettingsScreenNavigator.kt: DefaultSettingsScreenNavigator (line 3) | " +
                "Not allowed: class DefaultSettingsScreenNavigator : Navigator | " +
                "Expected: class DefaultSettingsScreenNavigator : SettingsScreenNavigator | " +
                "Differs in: superclass (missing: SettingsScreenNavigator)",
        )
    }

    "沿うファイルだけなら違反は無い" {
        ktFileContentRun(
            "src/main/kotlin/com/example/home/HomeRepository.kt" to """
                package com.example.home

                import kotlinx.coroutines.flow.Flow

                interface HomeRepository {
                    fun items(): Flow<List<String>>
                }
            """.trimIndent() + "\n",
            paths = { "src/main/kotlin" / "**" / "*Repository".ktFile() },
        ) {
            ktFileContent {
                `package`(matchingDirectory)
                `import`("kotlinx.**")
                required(`interface`, fileName) { allow(`fun`, "*")().returns("Flow<*>") }
            }
        }.shouldBeEmpty()
    }
})
