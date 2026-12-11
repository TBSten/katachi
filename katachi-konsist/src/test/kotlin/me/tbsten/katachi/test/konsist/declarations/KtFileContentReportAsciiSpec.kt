@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.test.report.reportForTest
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** The text katachi writes into the report is ASCII only. */
class KtFileContentReportAsciiSpec : FreeSpec({
    "katachi が書く文面は ASCII だけ" {
        val violations = ktFileContentRun(
            "src/Foo.kt" to "package com.example\n\nimport a.B\n\nclass Foo { var x = 1 }\nclass FooImpl\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`(matchingDirectory)
                `import`("kotlin.**")
                required(`class`, fileName) { }
                required(data, `class`, "FooImpl")
                not.allow(`object`, "*")
                required(`interface`, "Missing")
            }
        }

        violations.reportForTest().filter { it.code > 127 } shouldBe ""
    }
})
