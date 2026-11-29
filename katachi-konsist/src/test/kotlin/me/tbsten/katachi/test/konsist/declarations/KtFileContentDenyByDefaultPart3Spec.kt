package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/** Continues [KtFileContentDenyByDefaultSpec]. */
class KtFileContentDenyByDefaultPart3Spec : FreeSpec({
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
