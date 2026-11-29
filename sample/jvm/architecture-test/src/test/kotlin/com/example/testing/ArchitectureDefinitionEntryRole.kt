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
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.architectureDefinitionEntry() = "ArchitectureDefinitionEntry".role {
    title = "Architecture definition entry"
    summary = "The one file whose `architecture { }` gathers every group, so the definition can be read from here"
    description = """
        The starting point of the definition. `ProjectArchitecture.kt` holds the `architecture { }`
        block, as `val projectArchitecture`, and it only calls the group functions. The groups, the
        roles, the processors and the headings every role file shares (`DocumentSections.kt`) are
        other kinds of file with their own roles, so this role is the one file and nothing else.

        The definition lives in a dedicated module, `:architecture-test`, because it belongs to no
        layer of the application. The application is the root project (`:`), so moving the
        definition out keeps the application's main source set at one.

        The one constraint, written with `ktFileContent { }`, keeps the entry a table of
        contents: the file holds `val projectArchitecture` and nothing else, so it declares no
        group or role itself (an extension function on `DeclarationContainerScope`), because
        those are declared in `<Name>Group.kt` and `<Name>Role.kt`, in the directory named after
        each group.
    """.trimIndent()
    forbiddenContents = """
        - A group or a role declared in this file. Those go in `<Name>Group.kt` and `<Name>Role.kt`
        - Application code. Creating `src/main/kotlin` in `:architecture-test` fails as files that
          no role covers
    """.trimIndent()
    example("ProjectArchitecture.kt", "The entry point of the definition")
    // A change to the definition changes what every check and page says, so katachiDiff
    // puts it at the top of the heat.
    diffWeight = 10.0
    layout {
        // The price of the recommended setup: `:architecture-test` checks itself, so the
        // definition has to give itself a role like everything else. The module path
        // resolves to `architecture-test/`, which is where the files actually are.
        "architecture-test" {
            testSourceSet / kotlin / "com/example" / "ProjectArchitecture".ktFile()
        }
    }
    // The entry holds the one `val` and nothing else: a `fun` declared here, such as a group
    // or a role written as an extension on `DeclarationContainerScope`, fails the test.
    "Must not declare a group or a role in the entry file".ktFileContent {
        `package`("com.example")

        `import`("com.example.**")       // the group functions it calls
        `import`("me.tbsten.katachi.**") // architecture { } itself

        required(`val`, "projectArchitecture").type("Architecture")
    }
}
