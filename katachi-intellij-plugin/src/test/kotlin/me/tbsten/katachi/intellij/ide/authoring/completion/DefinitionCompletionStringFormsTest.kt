package me.tbsten.katachi.intellij.ide.authoring.completion

import com.intellij.codeInsight.lookup.Lookup

/** Completion in the less common string forms: operator chains, captureValue, unclosed strings. */
internal class DefinitionCompletionStringFormsTest : DefinitionCompletionTestBase() {
    fun `test 演算子 の連鎖と ktFile の形でも capture が出る`() {
        open(
            """
            "feature" / capture("feature") / "${'$'}{capture("name")}Screen".ktFile().template {
                captureValue("<caret>")
            }
            """,
        )

        assertEquals(listOf("feature", "name", "nameOf"), offered())
    }

    fun `test テンプレートの中身の文字列に埋めた captureValue でも補完できる`() {
        open(
            """
            "*Screen.kt".file().template {
                "// ${'$'}{captureValue("<caret>")}Screen"
            }
            """,
        )
        assertEquals(listOf("feature", "name", "nameOf"), offered())

        open(
            """
            "*Screen.kt".file().template {
                ${"\"\"\""}
                // ${'$'}{captureValue("<caret>")}Screen
                ${"\"\"\""}
            }
            """,
        )
        assertEquals(listOf("feature", "name", "nameOf"), offered())
    }

    fun `test arg の第 1 引数でない文字列では候補が出ない`() {
        open(
            """
            "NewFeature".templateSet {
                template("ui.Screen") { arg("title", "<caret>") }
            }
            """,
        )

        assertEquals(emptyList<String>(), offered().filter { it in ARG_NAMES })
    }

    fun `test 開き引用符の前で補完して Kotlin の候補を選んでも文字列は残る`() {
        open(
            """
            "*Screen.kt".file().template {
                val valueName = "v"
                val valueOther = "w"
                captureValue(<caret>"x")
            }
            """,
        )

        myFixture.completeBasic()
        myFixture.lookup.currentItem = myFixture.lookup.items.first { it.lookupString == "valueName" }
        myFixture.finishLookup(Lookup.REPLACE_SELECT_CHAR)

        myFixture.checkResult(
            AuthoringFixtures.inFunction(
                "\"*Screen.kt\".file().template {\n    val valueName = \"v\"\n    val valueOther = \"w\"\n    captureValue(valueName\"x\")\n}",
            ),
        )
    }

    fun `test 閉じていない文字列でも 選ぶと中身は切れずに名前に置き換わる`() {
        open(
            """
            "*Screen.kt".file().template {
                captureValue("na<caret>
            }
            """,
        )

        assertEquals(listOf("name", "nameOf"), offered())
        myFixture.finishLookup(Lookup.REPLACE_SELECT_CHAR)

        myFixture.checkResult(AuthoringFixtures.inFunction("\"*Screen.kt\".file().template {\n    captureValue(\"name\n}"))
    }
}
