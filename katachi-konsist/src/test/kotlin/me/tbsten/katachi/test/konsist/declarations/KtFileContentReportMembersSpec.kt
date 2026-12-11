@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.test.report.reportForTest
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Continues [KtFileContentReportSpec]: (4) members, (5) missing members, (6) declarations of the right name but the wrong shape, (7) the package. */
class KtFileContentReportMembersSpec : FreeSpec({
    "(4) メンバ" {
        var classLine: DeclarationSite? = null
        val violations = ktFileContentRun(
            "src/HomeViewModel.kt" to """
                package com.example

                class HomeViewModel : ViewModel() {
                    val uiState: StateFlow<HomeUiState> = TODO()
                    var isLoading = false
                    fun onRefresh() {}
                    private fun load() {}
                }
            """.trimIndent() + "\n",
            paths = { "src" / "*ViewModel".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                classLine = DeclarationSite.capture(); required(public, `class`, fileName).superclass("ViewModel") {
                    required(public, `val`, "uiState").type("StateFlow<${fileName.replace("ViewModel", "UiState")}>")
                    allow(public, `fun`, "on*")().returns("Unit")
                    allow(private, anythingElse)
                }
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 1 violation (FileConstraint: 1)

            [UnsatisfiedFileConstraint] src/HomeViewModel.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: HomeViewModel.isLoading (line 5)
              Not allowed: var isLoading in class HomeViewModel
              Allowed members of class HomeViewModel:
                public val uiState: StateFlow<HomeUiState>
                public fun on*(): Unit
                private (anything)
              Declared at: $classLine

              How to fix:
                - Make it private: private (anything) is allowed here
                - Move it out of class HomeViewModel
                - Allow it in the { } of the line at $classLine:
                    allow(`var`, "isLoading")
        """.trimIndent()
    }

    "(5) 足りないメンバと Found の行。* の無い import の行は許すだけで足りないにならない" {
        var uiState: DeclarationSite? = null
        val violations = ktFileContentRun(
            "src/HomeViewModel.kt" to """
                package com.example

                class HomeViewModel {
                    private val uiState = 1
                }
            """.trimIndent() + "\n",
            paths = { "src" / "*ViewModel".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                `import`("com.example.App")
                required(`class`, fileName) {
                    uiState = DeclarationSite.capture(); required(public, `val`, "uiState").type("StateFlow<*>")
                    allow(private, anythingElse)
                }
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 1 violation (FileConstraint: 1)

            [UnsatisfiedFileConstraint] src/HomeViewModel.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: HomeViewModel.uiState
              Missing: public val uiState: StateFlow<*> in class HomeViewModel
              Found: private val uiState (line 4)
              Declared at: $uiState

              How to fix:
                - Change the declaration at line 4 to: public val uiState: StateFlow<*>
                - Or change the line at $uiState if the declaration is right
                - If some files do not need it, write allow(...) in place of required(...) at $uiState
        """.trimIndent()
    }

    "(6) 名前は合うが形が違う宣言は 1 件" {
        var dataLine: DeclarationSite? = null
        val violations = ktFileContentRun(
            "src/HomeUiState.kt" to "package com.example\n\nclass HomeUiState(val items: List<String>)\n",
            paths = { "src" / "*UiState".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                dataLine = DeclarationSite.capture(); required(data, `class`, fileName) { allow(`val`, "*") }
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 1 violation (FileConstraint: 1)

            [UnsatisfiedFileConstraint] src/HomeUiState.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: HomeUiState (line 3)
              Not allowed: class HomeUiState
              Expected: data class HomeUiState
              Differs in: modifiers (missing: data)
              Declared at: $dataLine

              How to fix:
                - Change the declaration to: data class HomeUiState
                - Or change the line at $dataLine if the declaration is right
        """.trimIndent()
    }

    "(7) package" {
        var packageLine: DeclarationSite? = null
        val violations = ktFileContentRun(
            "feature/home/src/main/kotlin/com/example/feature/home/HomeViewModel.kt" to
                "package com.example.feature.homex\n\nclass HomeViewModel\n",
            "feature/home/src/main/kotlin/com/example/feature/home/NoPackageViewModel.kt" to "class NoPackageViewModel\n",
            paths = { "feature" / capture("feature") / "src/main/kotlin" / "**" / "*ViewModel".ktFile() },
        ) {
            ktFileContent {
                packageLine = DeclarationSite.capture(); `package`("com.example.feature.${captureValue("feature")}")
                `package`(matchingDirectory)
                allow(anythingElse)
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 2 violations (FileConstraint: 2)

            [UnsatisfiedFileConstraint] feature/home/src/main/kotlin/com/example/feature/home/HomeViewModel.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: package com.example.feature.homex (line 1)
              Not allowed: package com.example.feature.homex
              Allowed here:
                package com.example.feature.home
                package com.example.feature.home  (the file's directory)
              Declared at: $packageLine

              How to fix:
                - Change the package to one allowed above
                - Or move the file to the directory its package names

            [UnsatisfiedFileConstraint] feature/home/src/main/kotlin/com/example/feature/home/NoPackageViewModel.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: package (none)
              Not allowed: the file declares no package
              Allowed here:
                package com.example.feature.home
                package com.example.feature.home  (the file's directory)
              Declared at: $packageLine

              How to fix:
                - Declare a package allowed above
        """.trimIndent()
    }
})
