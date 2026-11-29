package me.tbsten.katachi.konsist.katachi.internal

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionConfig

internal fun DeclarationContainerScope.architectureDefinitionEntry(config: KatachiDefinitionConfig) {
    val entry = config.entry
    if (!entry.enabled) return
    entry.name.role {
        title = "Architecture definition entry"
        summary = "The one file whose architecture { } gathers every group, so the definition is read from here"
        description = """
            `ProjectArchitecture.kt` holds `val projectArchitecture` and nothing else. It calls the
            group functions, so it declares no group or role itself: those are written in
            `<Name>Group.kt` and `<Name>Role.kt`, in the directory named after each group.
        """.trimIndent()
        // A change to the definition changes what every check and page says, so katachiDiff puts it at the top of the heat.
        diffWeight = 10.0
        layout {
            val source = config.moduleDir / testSourceSet / kotlin / config.rootPackage.replace('.', '/')
            source / entry.fileName.ktFile().template {
                """
                    @file:OptIn(ExperimentalKatachiApi::class)

                    package ${config.rootPackage}

                    import me.tbsten.katachi.ExperimentalKatachiApi
                    import me.tbsten.katachi.dsl.Architecture
                    import me.tbsten.katachi.dsl.architecture
                    import me.tbsten.katachi.konsist.katachi.katachiDefinition

                    val ${entry.fileName.lowerFirst()}: Architecture = architecture {
                      katachiDefinition(rootPackage = "${config.rootPackage}", moduleDir = "${config.moduleDir}")
                      // TODO: call the group functions here, one per group.
                    }
                """.trimIndent() + "\n"
            }
        }
        if (entry.recommendedContent || entry.content != null) {
            ktFileContent {
                if (entry.recommendedContent) {
                    // The entry holds one `val`: a role written anywhere else is one no `<Name>Role.kt` reader finds.
                    fileAnnotation("OptIn")
                    fileAnnotation("Suppress")
                    `package`(config.rootPackage)
                    `import`("**")
                    required(`val`, fileName.lowerFirst()).type("Architecture")
                }
                entry.content?.invoke(this)
            }
        }
        entry.additional(this)
    }
}
