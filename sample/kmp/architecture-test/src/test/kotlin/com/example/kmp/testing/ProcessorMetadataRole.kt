package com.example.kmp.testing

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.processorMetadata() = "ProcessorMetadata".role {
    title = "Processor metadata"
    summary = "Owner.kt, the metadata key and property a custom processor reads, kept in the processors package"
    description = """
        The custom metadata of this sample: a `MetadataKey` and the property that writes it
        (`owner`), which a custom processor then reads. `owner` is not a word katachi ships, so
        it lives with the processors package rather than in the definition.

        Only `Owner.kt` is declared, by name. A new key would get its own role, or be added
        here once there is a second one to justify a pattern.
    """.trimIndent()
    example("Owner.kt", "The metadata key `owner` and the property that writes it")
    layout {
        "architecture-test" {
            testSourceSet / kotlin / "com/example/kmp" / "processors" / "Owner".ktFile()
        }
    }
}
