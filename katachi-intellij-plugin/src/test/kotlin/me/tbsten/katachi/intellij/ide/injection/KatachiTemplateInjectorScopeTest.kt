package me.tbsten.katachi.intellij.ide.injection

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.lang.injection.MultiHostInjector
import com.intellij.testFramework.DumbModeTestUtils
import org.jetbrains.kotlin.idea.KotlinLanguage

/** Where template injection does not happen, and how it behaves while typing and in dumb mode. */
internal class KatachiTemplateInjectorScopeTest : KatachiTemplateInjectorTestBase() {
    fun `test katachi のファイル宣言でない template や宣言の名前には注入しない`() {
        configure(
            """
            something.template { "NotOnDeclaration" }
            "*X".ktFile().render { "OtherFunction" }
            "NameOfDeclaration".ktFile().template { "class Real" }
            "*Y".ktFile("argument").template { "WithArguments" }
            template { "BareTemplate" }
            """,
        )

        assertNull(injectedInto("NotOnDeclaration"))
        assertNull(injectedInto("OtherFunction"))
        assertNull(injectedInto("NameOfDeclaration"))
        assertNull(injectedInto("WithArguments"))
        assertNull(injectedInto("BareTemplate"))
        assertNotNull(injectedInto("class Real"))
    }

    fun `test 補間だけの文字列や空文字には注入しない`() {
        configure(
            """
            "*A".ktFile().template { "${'$'}onlyInterpolation" }
            "*B".ktFile().template { "" }
            """,
        )

        assertNull(injectedIntoExactly("\"${'$'}onlyInterpolation\""))
        assertNull(injectedIntoExactly("\"\""))
    }

    fun `test dumb mode 中も注入する`() {
        DumbModeTestUtils.runInDumbModeSynchronously(project) {
            configure(
                """
                "*UseCase".ktFile().template { "interface DumbUseCase" }
                """,
            )

            assertEquals(KotlinLanguage.INSTANCE, injectedInto("DumbUseCase")?.language)
        }
    }

    fun `test 文字列に打ち込んでも注入が続き、宣言を ktFile から外すと注入が消える`() {
        configure(
            """
            "*UseCase".ktFile().template { "interface Typed<caret>UseCase" }
            """,
        )

        // The caret is in the fragment, so this types through the injected editor, as the user would.
        myFixture.type("More")
        assertEquals("interface TypedMoreUseCase", injectedInto("TypedMoreUseCase")?.text)

        // "ktFile" -> "txtFile": no longer a Kotlin file declaration.
        val document = hostFile.viewProvider.document!!
        WriteCommandAction.runWriteCommandAction(project) {
            val at = document.text.indexOf("ktFile")
            document.replaceString(at, at + "kt".length, "txt")
        }
        assertTrue(document.text, document.text.contains("\"*UseCase\".txtFile()"))
        assertNull(injectedInto("TypedMoreUseCase"))
    }

    fun `test 補間で構文が崩れても注入した中身にエラーを出さず、補間の無い中身の構文エラーは出す`() {
        configure(
            """
            "*Screen".ktFile().template {
                val imports = "import a.B"
                ${"\"\"\""}
                    package sample
                    ${'$'}imports
                    ${'$'}{if (true) "@Composable " else ""}fun HighlightedScreen() {}
                ${"\"\"\""}.trimIndent()
            }
            "*Broken".ktFile().template { "class BrokenWithoutValues {{{ fun (" }
            """,
        )
        val host = hostContaining("HighlightedScreen")

        assertEquals(KotlinLanguage.INSTANCE, injectedInto("HighlightedScreen")?.language)
        // `katachiValuefun HighlightedScreen()` does not parse; the value would have made it `@Composable fun`.
        assertEquals(emptyList<String>(), errorsIn(host))
        // Without a value in it, what does not parse is the template's own mistake, and is shown.
        assertFalse(errorsIn(hostContaining("BrokenWithoutValues")).isEmpty())
    }

    fun `test injector は1つだけ登録され dumb aware である`() {
        val registered = MultiHostInjector.MULTIHOST_INJECTOR_EP_NAME.getExtensions(project).filterIsInstance<KatachiTemplateInjector>()

        assertEquals(1, registered.size)
        assertTrue(registered.single().isDumbAware)
    }
}
