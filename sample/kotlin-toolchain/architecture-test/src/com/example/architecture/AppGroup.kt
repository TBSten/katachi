@file:OptIn(ExperimentalKatachiApi::class)

package com.example.architecture

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title

// A Kotlin Toolchain module keeps its sources directly in `src` and its tests in `test`; there
// is no `src/main/kotlin`.
private const val SOURCES = "app/src/com/example"
private const val TESTS = "app/test/com/example"

fun DeclarationContainerScope.appGroup() = "App".group {
    title = "App"
    summary = "The command line app: where it starts, what it decides, and where its data comes from"

    "Entrypoint".role {
        title = "Entry point"
        summary = "`main()`, which wires the Services together and prints the result"
        layout { SOURCES / "Main".ktFile() }
    }
    "Model".role {
        title = "Model"
        summary = "The values the app talks about, with no behavior of their own"
        layout { "$SOURCES/model" / "*".ktFile() }
    }
    "Repository".role {
        title = "Repository"
        summary = "Loads and saves models, hiding where they are kept"
        layout { "$SOURCES/repository" / "*Repository".ktFile() }
    }
    "Service".role {
        title = "Service"
        summary = "One decision of the app, made from what the Repositories return"
        description = """
            The file name is `<Name>Service.kt`, one class per file. A new one is written by

                KATACHI_ARGS="template=App.Service name=Report" ./kotlin do katachiTemplate
        """.trimIndent()
        layout {
            "$SOURCES/service" / "${capture("name")}Service".ktFile()
                .template {
                    val name = captureValue("name")
                    """
                        package com.example.service

                        class ${name}Service {
                            fun run(): Nothing = TODO("${name}Service")
                        }
                    """.trimIndent() + "\n"
                }
        }
    }
    "Test".role {
        title = "Test"
        summary = "Tests of the app, in the package of what they test"
        layout { TESTS / "**" / "*Test".ktFile() }
    }
}
