@file:Suppress("DEPRECATION")
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.test.report.reportForTest
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** The characters of the required lines' output. */
class KtFileContentRequiredOutputSpec : FreeSpec({
    "出力の文字" - {
        "足りない宣言の直し方は、required の行を allow にする案内" {
            var line: DeclarationSite? = null
            val violations = ktFileContentRun(
                "src/Home.kt" to "package com.example\n\nobject HomePreview\n",
                paths = { "src" / "*".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    line = DeclarationSite.capture(); required(`class`, fileName)
                    allow(`object`, "*Preview")
                }
            }
            val report = violations.reportForTest()
            report shouldContain "Missing: class Home"
            report shouldContain "- If some files do not need it, write allow(...) in place of required(...) at $line"
        }

        "余計な宣言を許す直し方は allow(...) だけで、.optional() を付けない" {
            val violations = ktFileContentRun(
                "src/Home.kt" to "package com.example\n\nclass Home\nclass Extra\n",
                paths = { "src" / "*".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    required(`class`, fileName)
                }
            }
            val report = violations.reportForTest()
            report.trimEnd().endsWith("allow(`class`, \"Extra\")") shouldBe true
            report.contains(".optional()") shouldBe false
        }

        "役割ページでは required の行が required、allow の行が optional" {
            val page = rolePageOf {
                "Screen".role {
                    example("HomeScreen")
                    layout { "src" / "*Screen".ktFile() }
                    ktFileContent {
                        `package`("**")
                        `import`("com.example.App")
                        required(`fun`, fileName)
                        allow(`fun`, "${fileName}Preview")
                    }
                }
            }.getValue("Screen.md")
            val rows = page.lines()
            rows shouldContain "| `com.example.App` | optional |"
            rows shouldContain "| `fun HomeScreen(...)` | required |"
            rows shouldContain "| `fun HomeScreenPreview(...)` | optional |"
            rows shouldNotContain "| `com.example.App` | required |"
        }
    }
})
