@file:OptIn(ExperimentalKatachiApi::class)

package com.example.kmp.testing

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.groupDefinition() = "GroupDefinition".role {
    title = "Group definition"
    summary = "<group>/<Name>Group.kt, one group of the definition, which lists its roles by calling their functions"
    description = """
        One group of the definition per file, in `<group>/<Name>Group.kt`, and the file name
        says which group it is (the group `"App"` is in `app/AppGroup.kt`). The directory is the
        group's name as written in `"App".group { }` with its first letter in lower case, and a
        group inside a group sits in a directory inside it. A group says what it is made of by
        calling the role functions in order, and the roles it calls sit beside it in that
        directory. A file that is not a `*Group.kt` or `*Role.kt` in there, such as a shared
        helper, becomes an `[UnexpectedFile]`.

        The layout takes `*` for the name and `**` for the directories above it, so adding a group passes without touching the
        definition. The group still has to be called from `ProjectArchitecture.kt` to say
        anything.
    """.trimIndent()
    example("ui/UiGroup.kt", "The declaration of the Ui group")
    // A change to the definition changes what every check and page says, so katachiDiff
    // puts it at the top of the heat.
    diffWeight = 10.0
    layout {
        "architecture-test" {
            testSourceSet / kotlin / "com/example/kmp" / "**" / "*Group".ktFile()
        }
    }
}
