package me.tbsten.katachi.intellij.ide.authoring.completion

import com.intellij.codeInsight.lookup.Lookup

/**
 * The names of the definition offered inside its strings, in a real editor over a fake definition: `captureValue("…")`,
 * a `templateSet`'s `template("…")` and `arg("…")`. The definition's answer is scripted (a screen template with the
 * captures `feature`, `name`, `nameOf`, a view model template), and the site of the `.template { }` of the open file
 * is the one the fake resolver says is in it.
 */
internal class DefinitionCompletionTest : DefinitionCompletionTestBase() {
    fun `test captureValue の引用符の中で補完すると capture の名前が出る`() {
        open(
            """
            "*Screen.kt".file().template {
                captureValue("<caret>")
            }
            """,
        )

        assertEquals(listOf("feature", "name", "nameOf"), offered())
    }

    fun `test 打った文字で候補が絞られ 1つなら確定する`() {
        open(
            """
            "*Screen.kt".file().template {
                captureValue("fe<caret>")
            }
            """,
        )

        assertEquals(emptyList<String>(), offered())
        myFixture.checkResult(AuthoringFixtures.inFunction("\"*Screen.kt\".file().template {\n    captureValue(\"feature\")\n}"))
    }

    fun `test Tab で選ぶと引用符の中身が全部置き換わる`() {
        open(
            """
            "*Screen.kt".file().template {
                captureValue("na<caret>me2")
            }
            """,
        )

        assertEquals(listOf("name", "nameOf"), offered())
        myFixture.finishLookup(Lookup.REPLACE_SELECT_CHAR)

        myFixture.checkResult(AuthoringFixtures.inFunction("\"*Screen.kt\".file().template {\n    captureValue(\"name\")\n}"))
    }

    fun `test capture の候補には種類とどのテンプレートかが付く`() {
        open(
            """
            "*Screen.kt".file().template {
                captureValue("<caret>")
            }
            """,
        )

        myFixture.completeBasic()
        val shown = myFixture.lookup.items.associate { item ->
            val presentation = com.intellij.codeInsight.lookup.LookupElementPresentation()
            item.renderElement(presentation)
            item.lookupString to (presentation.typeText to presentation.tailText)
        }

        assertEquals("path capture" to " (ui.Screen)", shown["feature"])
        assertEquals("module capture" to " (ui.Screen)", shown["name"])
    }

    fun `test 候補を出さない場所 capture 以外の関数 template の外 補間 raw string`() {
        open(
            """
            "*Screen.kt".file().template {
                stringParameter("<caret>")
            }
            """,
        )
        assertEquals(emptyList<String>(), offered().filter { it in CAPTURES })

        open("val a = captureValue(\"<caret>\")")
        assertEquals(emptyList<String>(), offered().filter { it in CAPTURES })

        // The id of a layout file's template is a string of its own, not a template's specifier.
        open(
            """
            "*Screen.kt".file().template("<caret>") { "" }
            """,
        )
        assertEquals(emptyList<String>(), offered().filter { it in CAPTURES || it == "ui.Screen" })

        open(
            """
            "*Screen.kt".file().template {
                captureValue("${'$'}x<caret>")
            }
            """,
        )
        assertEquals(emptyList<String>(), offered().filter { it in CAPTURES })

        open(
            """
            "*Screen.kt".file().template {
                captureValue(${"\"\"\""}<caret>${"\"\"\""})
            }
            """,
        )
        assertEquals(emptyList<String>(), offered().filter { it in CAPTURES })
    }

    fun `test templateSet の template では全テンプレートの指定が出て Role 名でも当たる`() {
        open(
            """
            "NewFeature".templateSet {
                template("<caret>")
            }
            """,
        )
        // The template set's row (feature.NewFeature) is in the list but is no member.
        assertEquals(listOf("data.Repository.a", "data.Repository.b", "feature.FeatureViewModel", "ui.Screen"), offered().sorted())

        open(
            """
            "NewFeature".templateSet {
                template("FeatureV<caret>")
            }
            """,
        )
        offered()
        myFixture.checkResult(AuthoringFixtures.inFunction("\"NewFeature\".templateSet {\n    template(\"feature.FeatureViewModel\")\n}"))
    }

    fun `test templateSet のメンバの arg ではそのテンプレートのパラメータと分岐のパラメータと capture が出る`() {
        open(
            """
            "NewFeature".templateSet {
                template("ui.Screen") { arg("<caret>", "x") }
            }
            """,
        )

        assertEquals(listOf("feature", "name", "nameOf", "title", "withState"), offered().sorted())
    }

    fun `test 定義の行がずれた後でも 一番近い template の capture を出す`() {
        // The definition says line 2; the file now has the call on line 4.
        open(
            """

            "*Screen.kt".file().template {
                captureValue("<caret>")
            }
            """,
        )

        assertEquals(listOf("feature", "name", "nameOf"), offered())
    }
}
