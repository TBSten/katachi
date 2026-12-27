package me.tbsten.katachi.toolchain

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EntryPointSourceTest {
    @Test
    fun `imports the architecture and lists the processors sorted by key`() {
        val source = renderEntryPoint(
            architecture = "com.example.projectArchitecture",
            processors = mapOf("layout" to "a.Layout", "docs" to "a.Docs"),
        )

        assertContains(source, "package me.tbsten.katachi.generated\n\nimport com.example.projectArchitecture\n")
        assertContains(source, "public override val architecture: me.tbsten.katachi.dsl.Architecture = projectArchitecture\n")
        assertContains(
            source,
            "        \"docs\" to a.Docs::class.java,\n        \"layout\" to a.Layout::class.java,\n",
        )
        assertTrue(source.endsWith("}\n"))
    }

    @Test
    fun `the built-in processors come with every module, and a registered key replaces one`() {
        val processors = resolveProcessors(
            architecture = "com.example.projectArchitecture",
            registered = mapOf("layout" to "me.tbsten.katachi.check.LayoutCheck", "docs" to "com.example.MyDocs"),
        )

        assertEquals("me.tbsten.katachi.check.LayoutCheck", processors["layout"])
        assertEquals("com.example.MyDocs", processors["docs"])
        assertEquals("me.tbsten.katachi.template.GenerateCodeFromTemplate", processors["template"])
    }

    @Test
    fun `names that cannot be written into Kotlin source are all reported at once`() {
        val exception = assertFailsWith<KatachiToolchainSettingsException> {
            resolveProcessors(
                architecture = "projectArchitecture",
                registered = mapOf("my key" to "com.example.A", "ok" to "NoPackage"),
            )
        }

        assertEquals(3, exception.problems.size)
        assertContains(exception.message.orEmpty(), "architecture: \"projectArchitecture\"")
    }
}
