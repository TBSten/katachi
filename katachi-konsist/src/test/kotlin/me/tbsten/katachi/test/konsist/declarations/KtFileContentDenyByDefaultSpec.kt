package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.konsist.declarations.ktFileContent

/**
 * Deny by default (decided 2026-10-25): `ktFileContent { }` on its own rejects the file's package
 * declaration, every import and every declaration. A kind no line is written for is an empty
 * allow list, a class line without `{ }` allows no member, and what opens a kind up is a line
 * that already exists: `` `package`("**") ``, `` `import`("**") ``, `allow(anythingElse)`, and
 * `{ allow(anythingElse) }`.
 */
class KtFileContentDenyByDefaultSpec : FreeSpec({
    "空のブロックは package 宣言・import・宣言をすべて違反にする" {
        judged("package com.example\n\nimport a.B\n\nclass Sample\n\nfun helper() {}\n") {} shouldBe listOf(
            "package com.example (line 1) | Not allowed: package com.example | Note: $NOTHING_WRITTEN",
            "import a.B (line 3) | Not allowed: ktFileContent { } allows no import here",
            "Sample (line 5) | Not allowed: class Sample",
            "helper (line 7) | Not allowed: fun helper()",
        )
    }

    "行を書いた種類だけでなく、書かなかった種類も違反にする" - {
        "宣言の行だけなら、package と import が違反" {
            judged("package com.example\n\nimport a.B\n\nclass Sample\n") { required(`class`, fileName) } shouldBe listOf(
                "package com.example (line 1) | Not allowed: package com.example",
                "import a.B (line 3) | Not allowed: ktFileContent { } allows no import here",
            )
        }

        "import の行だけなら、package と宣言が違反" {
            judged("package com.example\n\nimport a.B\n\nclass Sample\n") { `import`("a.**") } shouldBe listOf(
                "package com.example (line 1) | Not allowed: package com.example",
                "Sample (line 5) | Not allowed: class Sample",
            )
        }

        "package の行だけなら、import と宣言が違反" {
            judged("package com.example\n\nimport a.B\n\nclass Sample\n") { `package`("com.example") } shouldBe listOf(
                "import a.B (line 3) | Not allowed: ktFileContent { } allows no import here",
                "Sample (line 5) | Not allowed: class Sample",
            )
        }
    }

    "package 宣言の無いファイルは、package の行が無くても通る（宣言していないので禁止するものが無い）" {
        judged("class Sample\n") { required(`class`, fileName) }.shouldBeEmpty()
    }

    "今ある書き方で開ける" - {
        "`package`(\"**\") はどの package にも当たる" {
            for (packageName in listOf("a", "com.example", "com.example.feature.home.ui")) {
                judged("package $packageName\n\nclass Sample\n") {
                    `package`("**")
                    required(`class`, fileName)
                }.shouldBeEmpty()
            }
        }

        "`package`(\"**\") は package 宣言の無いファイルにも当たる" {
            judged("class Sample\n") {
                `package`("**")
                required(`class`, fileName)
            }.shouldBeEmpty()
        }

        "`package`(\"*\") は 1 階層なので、package 宣言の無いファイルには当たらない" {
            judged("class Sample\n") {
                `package`("*")
                required(`class`, fileName)
            } shouldBe listOf("package (none) | Not allowed: the file declares no package")
        }

        "not.`package`(\"**\") は package 宣言の無いファイルにも当たる" {
            judged("class Sample\n") {
                `package`("**")
                not.`package`("**")
                required(`class`, fileName)
            } shouldBe listOf("package (none) | Not allowed: the file declares no package | Prohibited by: not package **")
        }

        "\"\" に当たらない package の行では、package 宣言の無いファイルは今と同じく違反" {
            judged("class Sample\n") {
                `package`("com.example.**")
                required(`class`, fileName)
            } shouldBe listOf("package (none) | Not allowed: the file declares no package")
        }

        "`import`(\"**\") はどの import にも当たる（star import・alias・1 階層を含む）" {
            val source = "package com.example\n\nimport Top\nimport a.B\nimport a.b.c.*\nimport x.y.Z as Alias\n\nclass Sample\n"
            judged(source) {
                `package`("**")
                `import`("**")
                required(`class`, fileName)
            }.shouldBeEmpty()
        }

        "allow(anythingElse) はどの宣言にも当たり、そのメンバは見ない" {
            val source = "package com.example\n\n" +
                "data class Sample(val id: Int) {\n    companion object { const val X = 1 }\n    fun f() {}\n}\n\n" +
                "private suspend fun helper() {}\ntypealias Id = Int\nobject Thing { val y = 2 }\n"
            judged(source) {
                `package`("**")
                allow(anythingElse)
            }.shouldBeEmpty()
        }

        "allow(`class`, \"*\") { allow(anythingElse) } はどのメンバにも当たる" {
            val source = "package com.example\n\n" +
                "class Sample(val id: Int) {\n    companion object { const val X = 1 }\n    class Nested { fun g() {} }\n    private fun f() {}\n}\n"
            judged(source) {
                `package`("**")
                allow(`class`, "*") { allow(anythingElse) }
            }.shouldBeEmpty()
        }
    }
})
