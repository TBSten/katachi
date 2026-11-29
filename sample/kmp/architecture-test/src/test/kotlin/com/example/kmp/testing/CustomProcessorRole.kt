package com.example.kmp.testing

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.customProcessor() = "CustomProcessor".role {
    title = "Custom processor"
    summary = "Processors a user adds beside the check katachi ships, kept in the processors package of :architecture-test"
    description = """
        The processors of this sample: classes implementing `ArchitectureProcessorNoArg` that
        read the architecture and return a value or write files. They demonstrate that a user
        of katachi can add a processor of their own without touching katachi itself.

        Files named `*Processor.kt` in the `processors` package are this role. The metadata key
        the processors read is the ProcessorMetadata role, and their tests are ProcessorSpec.
    """.trimIndent()
    example("PlatformOwnedFilesProcessor.kt", "Lists the files of roles tagged with an owner")
    example("RoleSummaryReportProcessor.kt", "Writes one short page per role")
    layout {
        "architecture-test" {
            testSourceSet / kotlin / "com/example/kmp" / "processors" / "*Processor".ktFile()
        }
    }
}
