package me.tbsten.katachi.toolchain

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProcessorRunTest {
    private val processors = builtInProcessors + ("layout" to "me.tbsten.katachi.check.LayoutCheck")

    @Test
    fun `a command runs its own processor with the arguments of the settings`() {
        val run = planProcessorRun(
            commandKeys = "docs",
            processors = processors,
            configuredArgs = mapOf("docs" to mapOf("outputDir" to "../docs"), "layout" to mapOf("x" to "1")),
            environment = emptyMap(),
        )

        assertEquals(
            listOf(
                "--entry-point=me.tbsten.katachi.generated.GeneratedKatachiEntryPoint",
                "--processor=docs",
                "--arg-for=docs:outputDir=../docs",
            ),
            run.programArguments,
        )
        assertEquals(emptyList(), run.jvmArguments)
    }

    @Test
    fun `an argument of the run wins over the settings`() {
        val run = planProcessorRun(
            commandKeys = "docs",
            processors = processors,
            configuredArgs = mapOf("docs" to mapOf("outputDir" to "../docs", "mode" to "write")),
            environment = mapOf("KATACHI_ARGS" to "mode=check  extra=1", "KATACHI_ARG_title" to "two words"),
        )

        assertEquals(
            listOf(
                "--entry-point=me.tbsten.katachi.generated.GeneratedKatachiEntryPoint",
                "--processor=docs",
                "--arg=mode=check",
                "--arg=extra=1",
                "--arg=title=two words",
                "--arg-for=docs:outputDir=../docs",
            ),
            run.programArguments,
        )
    }

    @Test
    fun `katachiProcessors reads its processors from the environment`() {
        val run = planProcessorRun(
            commandKeys = "",
            processors = processors,
            configuredArgs = emptyMap(),
            environment = mapOf("KATACHI_PROCESSORS" to "layout, internalDefinitionJson", "KATACHI_PROJECT_ROOT" to "/tmp/old"),
        )

        assertEquals(listOf("layout", "internalDefinitionJson"), run.keys)
        assertContains(run.programArguments, "--arg-for=internalDefinitionJson:output=build/katachi/internalDefinitionJson/definition.json")
        assertContains(run.programArguments, "--definition-errors=build/katachi/internalDefinitionJson/definition-errors.json")
        assertEquals(listOf("-Dkatachi.projectRoot=/tmp/old"), run.jvmArguments)
    }

    @Test
    fun `an unknown processor and a malformed argument are reported together`() {
        val exception = assertFailsWith<KatachiToolchainSettingsException> {
            planProcessorRun(
                commandKeys = "",
                processors = processors,
                configuredArgs = emptyMap(),
                environment = mapOf("KATACHI_PROCESSORS" to "nope", "KATACHI_ARGS" to "oops"),
            )
        }

        assertEquals(2, exception.problems.size)
    }

    @Test
    fun `no processor selected is an error that lists what is registered`() {
        val exception = assertFailsWith<KatachiToolchainSettingsException> {
            planProcessorRun(commandKeys = "", processors = processors, configuredArgs = emptyMap(), environment = emptyMap())
        }

        assertContains(exception.message.orEmpty(), "KATACHI_PROCESSORS=docs,templates")
        assertContains(exception.message.orEmpty(), "layout")
    }
}
