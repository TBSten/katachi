package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Continues [KtFileContentDenyByDefaultSpec]. */
class KtFileContentDenyByDefaultPart2Spec : FreeSpec({
    "{ } の無いクラスの行は、空の { } と同じでメンバを持てない" - {
        "class の関数" {
            judged("package com.example\n\nclass Sample {\n    fun load() {}\n}\n") {
                `package`("**")
                required(`class`, fileName)
            } shouldBe listOf("Sample.load (line 4) | Not allowed: fun load() in class Sample")
        }

        "data class の主コンストラクタの val も数える" {
            judged("package com.example\n\ndata class Sample(val id: Int, var name: String)\n") {
                `package`("**")
                required(data, `class`, fileName)
            } shouldBe listOf(
                "Sample.id (line 3) | Not allowed: val id: Int in data class Sample",
                "Sample.name (line 3) | Not allowed: var name: String in data class Sample",
            )
        }

        "companion object も数える" {
            judged("package com.example\n\nclass Sample {\n    companion object\n}\n") {
                `package`("**")
                required(`class`, fileName)
            } shouldBe listOf("Sample.Companion (line 4) | Not allowed: companion object Companion in class Sample")
        }

        "object・interface・enum class も同じ" {
            val source = "package com.example\n\n" +
                "object Sample { val a = 1 }\n" +
                "interface Port { fun send() }\n" +
                "enum class Kind { A, B; fun label() = name }\n"
            judged(source) {
                `package`("**")
                required(`object`, fileName)
                required(`interface`, "Port")
                required(enum, `class`, "Kind")
            } shouldBe listOf(
                "Sample.a (line 3) | Not allowed: val a in object Sample",
                "Port.send (line 4) | Not allowed: fun send() in interface Port",
                "Kind.A (line 5) | Not allowed: entry A in enum class Kind",
                "Kind.B (line 5) | Not allowed: entry B in enum class Kind",
                "Kind.label (line 5) | Not allowed: fun label() in enum class Kind",
            )
        }

        "enum の項目もメンバに数え、allow(entry, ...) が許す" {
            judged("package com.example\n\nenum class Sample { A, B }\n") {
                `package`("**")
                required(enum, `class`, fileName)
            } shouldBe listOf(
                "Sample.A (line 3) | Not allowed: entry A in enum class Sample",
                "Sample.B (line 3) | Not allowed: entry B in enum class Sample",
            )
            judged("package com.example\n\nenum class Sample { A, B }\n") {
                `package`("**")
                required(enum, `class`, fileName) { allow(entry, "*") }
            }.shouldBeEmpty()
        }

        "メンバの無いクラスは通る" {
            judged("package com.example\n\nclass Sample\n\nclass Other()\n") {
                `package`("**")
                required(`class`, fileName)
                allow(`class`, "Other")
            }.shouldBeEmpty()
        }

        "入れ子のクラスの行に { } が無ければ、入れ子のメンバも持てない" {
            judged("package com.example\n\nclass Sample {\n    class Nested {\n        fun g() {}\n    }\n}\n") {
                `package`("**")
                required(`class`, fileName) {
                    allow(`class`, "Nested")
                }
            } shouldBe listOf("Sample.Nested.g (line 5) | Not allowed: fun g() in class Nested")
        }

        "{ } の無い行と allow(anythingElse) の両方に当たれば、行が先に当たるのでメンバを持てない" {
            judged("package com.example\n\nclass Sample {\n    fun load() {}\n}\n") {
                `package`("**")
                allow(`class`, "*")
                allow(anythingElse)
            } shouldBe listOf("Sample.load (line 4) | Not allowed: fun load() in class Sample")
        }

        "当たる行が複数あれば、{ } を持つ最初の行でメンバを判定する" {
            judged("package com.example\n\nclass Sample {\n    fun load() {}\n}\n") {
                `package`("**")
                allow(`class`, "*")
                required(`class`, fileName) { allow(`fun`, "load")() }
            }.shouldBeEmpty()
        }
    }

    "not.allow だけを書いた一覧は、今と同じく禁止に当たらないものも違反" {
        judged("package com.example\n\nclass Sample\nclass LegacyImpl\n") {
            `package`("**")
            not.allow(`class`, "*Impl")
        } shouldBe listOf(
            "Sample (line 3) | Not allowed: class Sample",
            "LegacyImpl (line 4) | Not allowed: class LegacyImpl | Prohibited by: not class *Impl",
        )
    }

    "行を書かなかった種類の違反は、開く書き方を最初の直し方に出す" - {
        "import" {
            fixLinesOf("package com.example\n\nimport a.B\n\nclass Sample\n") {
                `package`("**")
                required(`class`, fileName)
            }.first() shouldBe "import a.B: No import line is written, so every import is rejected. " +
                "To allow any import, add at $SPEC_SITE: / `import`(\"**\")"
        }

        "package" {
            fixLinesOf("package com.example\n\nclass Sample\n") { required(`class`, fileName) } shouldBe listOf(
                "package com.example: No package line is written, so no package may be declared. " +
                    "To allow any package, add at $SPEC_SITE: / `package`(\"**\")",
                "package com.example: Allow it in ktFileContent { } at $SPEC_SITE: / `package`(\"com.example\")",
                "package com.example: Or allow the package each file's directory names, at $SPEC_SITE: / `package`(matchingDirectory)",
            )
        }

        "ファイル直下の宣言" {
            fixLinesOf("package com.example\n\nclass Sample\n") { `package`("**") }.first() shouldBe
                "Sample: No declaration line is written, so every declaration is rejected. " +
                "To allow any, add at $SPEC_SITE: / allow(anythingElse)"
        }

        "{ } の無いクラスの行のメンバ" {
            var line: DeclarationSite? = null
            val fixes = fixLinesOf("package com.example\n\nclass Sample {\n    val count = 0\n}\n") {
                `package`("**")
                line = DeclarationSite.capture(); required(`class`, fileName)
            }
            fixes.first() shouldBe "Sample.count: The line at $line has no { }, so class Sample may have no members. " +
                "To allow any, give it: / { allow(anythingElse) }"
            fixes shouldContain "Sample.count: Allow it in the { } of the line at $line, giving the line one if it has none: / " +
                "allow(`val`, \"count\")"
        }

        "空の { } のメンバ" {
            var line: DeclarationSite? = null
            fixLinesOf("package com.example\n\nclass Sample {\n    val count = 0\n}\n") {
                `package`("**")
                line = DeclarationSite.capture(); required(`class`, fileName) {}
            }.first() shouldBe "Sample.count: No line is written in the { } at $line, so every member is rejected. " +
                "To allow any, add there: / allow(anythingElse)"
        }

        "行を書いた種類には出さない" {
            fixLinesOf("package com.example\n\nimport a.B\n\nclass Sample\nclass Extra\n") {
                `package`("com.other")
                `import`("kotlin.**")
                required(`class`, fileName)
            }.none { "No " in it && "line is written" in it } shouldBe true
        }
    }
})
