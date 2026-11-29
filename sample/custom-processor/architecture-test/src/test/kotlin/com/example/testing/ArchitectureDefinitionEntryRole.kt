@file:OptIn(ExperimentalKatachiApi::class)

package com.example.testing

import com.example.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.architectureDefinitionEntry() = "ArchitectureDefinitionEntry".role {
    title = "Architecture definition entry"
    summary = "The one file whose `architecture { }` gathers every group, so the definition can be read from here"
    description = """
        `ProjectArchitecture.kt` holds `projectArchitecture`, the value every test and processor of this
        project reads, and it only calls the group functions. The groups, the roles, the processors and
        the section definitions are other kinds of file with their own roles, so this role is the one
        file and nothing else.

        `layout { }` writes the package as `"com/example"` directly, because this module's sources
        are in `com/example`, not in `com/example/architectureTest`, which is what the module name
        would suggest.
    """.trimIndent()
    forbiddenContents = """
        - A group or a role. Those belong to the group definition and role definition roles, one
          declaration per file
        - The processors. `processors/` belongs to the "Processor" role
    """.trimIndent()
    example("ProjectArchitecture.kt", "The entry point of the definition")
    // A change to the definition changes what every check and page says, so katachiDiff
    // puts it at the top of the heat.
    diffWeight = 10.0
    layout {
        "architecture-test" / testSourceSet / kotlin / "com/example" / "ProjectArchitecture".ktFile()
    }
}
