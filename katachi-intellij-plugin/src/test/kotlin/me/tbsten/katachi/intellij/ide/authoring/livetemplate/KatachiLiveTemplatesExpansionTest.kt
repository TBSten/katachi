package me.tbsten.katachi.intellij.ide.authoring.livetemplate

import com.intellij.codeInsight.template.impl.TemplateManagerImpl
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.command.CommandProcessor

/** What each live template expands to, with and without a Role in the open file. */
internal class KatachiLiveTemplatesExpansionTest : KatachiLiveTemplatesTestBase() {
    fun `test Role がファイルを持たなければ 固定の文面のまま展開する`() {
        openRoleHolding("repo/*Service.kt", emptyList(), emptyMap())

        val expansion = expandHere("katachifilecontent")

        assertEquals(
            """
            @OptIn(ExperimentalKatachiApi::class)
            private fun RoleScope.serviceFileContent() = ktFileContent {
                `package`("**")
                required(`class`, fileName) {
                }
            }
            """.trimIndent(),
            expansion.body,
        )
    }

    fun `test 開いたファイルに Role が無ければ 定義があっても固定の文面のまま展開する`() {
        openRoleHolding("repo/*Service.kt", emptyList(), mapOf("repo/UserService.kt" to "package a\n\nclass UserService\n"))
        myFixture.configureByText("OtherRole.kt", "package com.example\n\n<caret>\n")

        val expansion = expandHere("katachifilecontent")

        assertTrue(expansion.body, expansion.body.contains("`package`(\"**\")"))
    }

    fun `test katachitemplate は Role の名前の xxxTemplate にテンプレートの中身を切り出す`() {
        val expansion = expand("ServiceRole.kt", "katachitemplate")

        assertEquals(setOf("me.tbsten.katachi.ExperimentalKatachiApi", "me.tbsten.katachi.dsl.TemplateScope"), expansion.imports)
        assertEquals(
            "@OptIn(ExperimentalKatachiApi::class)\n" +
                "private fun TemplateScope.serviceTemplate(): String {\n" +
                "    val name = captureValue(\"name\")\n" +
                "    return \"\"\"\n" +
                "    \"\"\".trimIndent() + \"\\n\"\n" +
                "}",
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test katachitest は FileConstraintCheck で検査するテストを出し assert を import する`() {
        val expansion = expand("ProjectArchitectureTest.kt", "katachitest")

        assertEquals(
            setOf(
                "me.tbsten.katachi.ExperimentalKatachiApi",
                "me.tbsten.katachi.check.FileConstraintCheck",
                "me.tbsten.katachi.check.assert",
                "org.junit.jupiter.api.Test",
            ),
            expansion.imports,
        )
        assertEquals(
            """
            @OptIn(ExperimentalKatachiApi::class)
            class ProjectArchitectureTest {
                @Test
                fun `the project matches the definition`() {
                    projectArchitecture.assert(FileConstraintCheck())
                }
            }
            """.trimIndent(),
            expansion.body,
        )
    }

    fun `test katachitemplateset は templateSet を xxxTemplateSet に切り出す`() {
        val expansion = expand("ApiGroup.kt", "katachitemplateset")

        assertEquals(setOf("me.tbsten.katachi.ExperimentalKatachiApi", "me.tbsten.katachi.dsl.DeclarationContainerScope"), expansion.imports)
        assertEquals(
            """
            @OptIn(ExperimentalKatachiApi::class)
            fun DeclarationContainerScope.nameTemplateSet() = "Name".templateSet {
                title = "Name"
                summary = ""
                val name by stringParameter()
                template("group.Role") {
                    arg("name", name)
                }
            }
            """.trimIndent(),
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test katachikonsist は Role の中で 名前付きの konsist を出し konsist を import する`() {
        myFixture.configureByText("ServiceRole.kt", "package com.example\n\nfun f() {\n    <caret>\n}\n")
        myFixture.type("katachikonsist")
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)
        val expansion = Expansion.of(myFixture.editor.document.text)

        assertEquals(setOf("me.tbsten.katachi.konsist.konsist"), expansion.imports)
        assertEquals(
            squeezed(
                """
                fun f() {
                    "what the files must be".konsist {
                        classes().must { }
                    }
                }
                """.trimIndent(),
            ),
            squeezed(expansion.body),
        )
    }

    fun `test 既に import してあれば 同じ import を足さない`() {
        myFixture.configureByText("ProjectArchitectureTest.kt", "package com.example\n\nimport me.tbsten.katachi.check.assert\n\n<caret>\n")
        myFixture.type("katachitest")
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)

        assertEquals(1, Regex("import me\\.tbsten\\.katachi\\.check\\.assert\\b").findAll(myFixture.editor.document.text).count())
    }

    fun `test 打ち直した Role 名が 関数名に入る`() {
        TemplateManagerImpl.setTemplateTesting(testRootDisposable)
        myFixture.configureByText("ServiceRole.kt", "package com.example\n\n<caret>\n")
        myFixture.type("katachirole")
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)
        val state = checkNotNull(TemplateManagerImpl.getTemplateState(myFixture.editor)) { "katachirole did not start" }

        myFixture.type("UseCase")
        // Finishing the template shortens the qualified names, a PSI change that needs a command (the Tab of a real editor runs in one).
        CommandProcessor.getInstance().executeCommand(project, { state.gotoEnd(false) }, null, null)

        assertTrue(myFixture.editor.document.text, myFixture.editor.document.text.contains("fun DeclarationContainerScope.useCase() = \"UseCase\".role {"))
    }
}
