package com.example.architecture

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

private const val MODULE = "architecture-test"

fun DeclarationContainerScope.architectureGroup() = "Architecture".group {
    title = "Architecture definition"
    summary = "The files that describe this project to katachi, and what katachi writes from them"

    "Definition".role {
        title = "Definition"
        summary = "`ProjectArchitecture.kt` and one file per group"
        description = """
            In `src`, not in `test`. The katachi plugin can read a module's runtime classpath but
            not its test classpath, so a definition in `test` would be invisible to
            `./kotlin do katachiDocs`.
        """.trimIndent()
        layout {
            "$MODULE/src/com/example/architecture" {
                "ProjectArchitecture".ktFile()
                "*Group".ktFile()
            }
        }
    }
    "ArchitectureTest".role {
        title = "Architecture test"
        summary = "The test that fails when a file does not match the definition"
        layout { "$MODULE/test/com/example/architecture" / "*Test".ktFile() }
    }
    "Baseline".role {
        title = "Baseline"
        summary = "The violations that were here before katachi, held back without failing the test"
        layout { "katachi-baseline.json".file().optional() }
    }
    "GeneratedDocumentation".role {
        title = "Generated documentation"
        summary = "Markdown that `./kotlin do katachiDocs` writes out of the definition"
        layout {
            "docs" {
                "README.md".file()
                "**" / "*.md".file()
            }
        }
    }
}
