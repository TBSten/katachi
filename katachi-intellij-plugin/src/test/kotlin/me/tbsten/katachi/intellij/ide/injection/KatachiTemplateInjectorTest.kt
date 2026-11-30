package me.tbsten.katachi.intellij.ide.injection

import org.jetbrains.kotlin.idea.KotlinLanguage

/**
 * The content of a katachi template is highlighted as the language of the file it writes: which
 * strings get Kotlin injected, which do not, and that it holds in dumb mode and while typing.
 *
 * The definitions below are only parsed, never resolved (katachi is not on the test's classpath),
 * which is also all the injector itself looks at.
 */
internal class KatachiTemplateInjectorTest : KatachiTemplateInjectorTestBase() {
    fun `test ktFile の template が返す文字列は Kotlin として注入される`() {
        configure(
            """
            "*UseCase".ktFile().template {
                "interface SampleUseCase"
            }
            """,
        )

        val injected = injectedInto("SampleUseCase")

        assertEquals(KotlinLanguage.INSTANCE, injected?.language)
        assertEquals("kt", injected?.virtualFile?.extension)
        assertEquals("interface SampleUseCase", injected?.text)
    }

    fun `test ktsFile の template が返す文字列は Kotlin Script として注入される`() {
        configure(
            """
            "build.gradle".ktsFile().template {
                ${"\"\"\""}
                    plugins { id("scriptMarker") }
                    dependencies { implementation(libs.katachi) }
                ${"\"\"\""}.trimIndent()
            }
            """,
        )

        val injected = injectedInto("scriptMarker")

        assertEquals(KotlinLanguage.INSTANCE, injected?.language)
        assertEquals("kts", injected?.virtualFile?.extension)
        assertEquals(emptyList<String>(), errorsIn(hostContaining("scriptMarker")))
    }

    fun `test package と import を持つ ktFile の中身にもエラーを出さない`() {
        configure(
            """
            "*Repository".ktFile().template {
                ${"\"\"\""}
                    package com.example.data

                    import kotlinx.coroutines.flow.Flow

                    interface PlainRepository {
                        fun load(): Flow<String>
                    }
                ${"\"\"\""}.trimIndent()
            }
            """,
        )

        assertEquals(KotlinLanguage.INSTANCE, injectedInto("PlainRepository")?.language)
        assertEquals(emptyList<String>(), errorsIn(hostContaining("PlainRepository")))
    }

    fun `test 名前が kt と kts で終わる file の template も注入され、ほかの拡張子は注入されない`() {
        configure(
            """
            "*Repository.kt".file().template { "interface KtByName" }
            "${'$'}{capture("name")}Settings.kts".file().template { "val ktsByName = 1" }
            "README.md".file().template { "# NotKotlin" }
            "${'$'}{capture("name")}".file().template { "EndsWithInterpolation" }
            """,
        )

        assertEquals("kt", injectedInto("KtByName")?.virtualFile?.extension)
        assertEquals("kts", injectedInto("ktsByName")?.virtualFile?.extension)
        assertNull(injectedInto("NotKotlin"))
        assertNull(injectedInto("EndsWithInterpolation"))
    }

    fun `test trimIndent と改行の連結は両方の文字列に注入され、補間は名前の仮の識別子になる`() {
        configure(
            """
            "*Service".ktFile()
                .template {
                    val name = captureValue("name")
                    val kdoc by stringParameter(default = "unusedDefault")
                    ${"\"\"\""}
                        /** ${'$'}kdoc */
                        class ${'$'}{name}Service {
                            fun execute(): String = ${'$'}{name.length}
                        }
                    ${"\"\"\""}.trimIndent() + "\n"
                }
            """,
        )

        val body = injectedInto("Service {")
        assertEquals(KotlinLanguage.INSTANCE, body?.language)
        val text = body!!.text
        assertTrue(text, text.contains("/** kdoc */"))
        assertTrue(text, text.contains("class nameService {"))
        assertTrue(text, text.contains("fun execute(): String = katachiValue"))
        assertEquals("the trailing newline literal is injected too", KotlinLanguage.INSTANCE, injectedIntoExactly("\"\\n\"")?.language)
        assertNull("a default of a parameter is not the content", injectedInto("unusedDefault"))
    }

    fun `test template の中でも戻り値でない文字列には注入しない`() {
        configure(
            """
            "*Controller".ktFile().template {
                val resource = captureValue("resourceKey")
                require(resource.isNotEmpty()) { "requireMessage" }
                val unused = "localValue"
                "class Controller"
            }
            """,
        )

        assertNull(injectedInto("resourceKey"))
        assertNull(injectedInto("requireMessage"))
        assertNull(injectedInto("localValue"))
        assertNotNull(injectedInto("class Controller"))
    }

    fun `test return@template と if や when の分岐の値にも注入する`() {
        configure(
            """
            "*A".ktFile().template {
                if (isPreview) return@template "class ReturnedEarly"
                if (flag) "class ThenBranch" else { log(); "class ElseBranch" }
            }
            "*B".ktFile().template {
                when (kind) {
                    "whenSubject" -> "class WhenBranch"
                    else -> ("class ParenthesizedBranch")
                }
            }
            """,
        )

        listOf("ReturnedEarly", "ThenBranch", "ElseBranch", "WhenBranch", "ParenthesizedBranch").forEach { marker ->
            assertEquals(marker, KotlinLanguage.INSTANCE, injectedInto(marker)?.language)
        }
        assertNull("a when condition is not the content", injectedInto("whenSubject"))
    }
}
