package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** The fixes deny by default suggests: how to open a kind, once per list, on the first violation, and what to add for files no line was written for. */
class KtFileContentDenyByDefaultHintsSpec : FreeSpec({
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

    "違反の量: 開き方は一覧ごとに 1 回、最初の違反にだけ出す" - {
        "import の行が無ければ、2 つ目からの import には開き方を出さない" {
            val fixes = fixLinesOf("package com.example\n\nimport a.B\nimport c.D\n\nclass Sample\n") {
                `package`("**")
                required(`class`, fileName)
            }
            fixes.count { "No import line is written" in it } shouldBe 1
            fixes.filter { it.startsWith("import c.D: ") }.map { it.substringAfter(": ").substringBefore(" at ") } shouldBe listOf(
                "Remove the import and receive what it needs from outside",
                "Allow it in ktFileContent { }",
            )
        }

        "{ } の無い行のメンバは、開き方を 1 回だけ出し、どのメンバも同じ { } に貼れる 1 行を出す" {
            val fixes = fixLinesOf("package com.example\n\ndata class Sample(val a: Int, val b: Int)\n") {
                `package`("**")
                required(data, `class`, fileName)
            }
            fixes.count { "has no { }" in it } shouldBe 1
            fixes.filter { "giving the line one" in it }.map { it.substringAfterLast(" / ") } shouldBe listOf(
                "allow(`val`, \"a\")",
                "allow(`val`, \"b\")",
            )
        }

        "主コンストラクタのプロパティには「クラスの外へ動かす」を出さない" {
            fixLinesOf("package com.example\n\ndata class Sample(val a: Int) {\n    val b = 1\n}\n") {
                `package`("**")
                required(data, `class`, fileName)
            }.filter { "Move it out of" in it } shouldBe listOf("Sample.b: Move it out of data class Sample")
        }

        "override したメンバにも「クラスの外へ動かす」を出さない（外へ動かせない）。override でないメンバには出す" {
            fixLinesOf(
                "package com.example\n\ninterface Base {\n    fun a()\n}\n\nclass Sample : Base {\n    override fun a() {}\n    fun b() {}\n}\n",
            ) {
                `package`("**")
                required(`class`, fileName)
            }.filter { "Move it out of" in it } shouldBe listOf("Sample.b: Move it out of class Sample")
        }
    }

    "条件で行を 1 つも書かれなかったファイルは、最初の違反にそう添える" {
        val violations = ktFileContentRun(
            "src/Home.kt" to "package com.example\n\nclass Home\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent { if (fileName == "Other") required(`class`, fileName) }
        }
        val notes = violations.filterIsInstance<UnsatisfiedFileConstraint>().map { violation ->
            violation.reasons.filter { it.label == "Note" }.map { it.text }
        }
        notes shouldBe listOf(listOf(NOTHING_WRITTEN), emptyList())
    }

    "宣言した package がディレクトリと一致すれば、matchingDirectory も直し方に出す" - {
        "package の行が無いとき" {
            fixLinesOf("package com.example\n\nclass Sample\n") { required(`class`, fileName) } shouldContain
                "package com.example: Or allow the package each file's directory names, at $SPEC_SITE: / `package`(matchingDirectory)"
        }

        "package の行が当たらないとき" {
            fixLinesOf("package com.example\n\nclass Sample\n") {
                `package`("org.other")
                required(`class`, fileName)
            }.filter { "matchingDirectory" in it }.size shouldBe 1
        }

        "ディレクトリと違う package には出さない" {
            fixLinesOf("package com.other\n\nclass Sample\n") { required(`class`, fileName) }
                .none { "matchingDirectory" in it } shouldBe true
        }
    }
})
