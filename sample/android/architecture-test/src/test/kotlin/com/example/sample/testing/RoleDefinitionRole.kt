@file:OptIn(ExperimentalKatachiApi::class)

package com.example.sample.testing

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.roleDefinition() = "RoleDefinition".role {
    title = "Role definition"
    summary = "<group>/<Name>Role.kt, one role of the definition, with where its files live"
    description = """
        One role of the definition per file, in `<group>/<Name>Role.kt`, and the file name says
        which role it is. The directory is the one of the group that calls the role
        (`feature/ScreenRole.kt`, because `featureGroup()` calls `screen()`). A role that no
        group calls sits next to `ProjectArchitecture.kt`. A file that is not a `*Group.kt` or
        `*Role.kt` in a group directory, such as a shared helper, becomes an `[UnexpectedFile]`.

        `:architecture-test` is a plain `kotlin("jvm")` module that belongs to no layer of the
        app. It is not an Android module because katachi is a JVM library and the definition can
        take the same shape whatever the project type. Its package cannot be derived from the
        module path (applied as is it would become `com/example/sample/architectureTest`), so
        the roles of this module write `com/example/sample` directly.

        Not called from anywhere on its own: add the call to the group this role belongs to
        once it says something.
    """.trimIndent()
    example("feature/ScreenRole.kt", "The declaration of the Screen role")
    // A new role, as a skeleton to fill in.
    //   ./gradlew :architecture-test:katachiTemplate \
    //       --arg template=Testing.RoleDefinition --arg name=UseCase --arg group=feature
    // A change to the definition changes what every check and page says, so katachiDiff
    // puts it at the top of the heat.
    diffWeight = 10.0
    layout {
        "architecture-test" {
            testSourceSet / kotlin / "com/example/sample" {
                // Any depth, and also beside the entry for a role no group calls.
                "**" / "*Role".ktFile()
                // The skeleton goes into the directory of the group named by `--arg group=`.
                capture("group") {
                    "${capture("name")}Role".ktFile()
                        .template {
                            val name = captureValue("name")
                            val group = captureValue("group")
                            val function = name.replaceFirstChar { it.lowercaseChar() }
                            """
                                package com.example.sample.$group

                                import me.tbsten.katachi.dsl.DeclarationContainerScope
                                import me.tbsten.katachi.dsl.summary
                                import me.tbsten.katachi.dsl.title

                                // TODO: call $function() from the group this role belongs to.
                                /** TODO: say what a file of the $name role is. */
                                fun DeclarationContainerScope.$function() = "$name".role {
                                    title = "$name"
                                    summary = "TODO: what a file of this role is"
                                    // TODO: declare where its files live.
                                    layout { }
                                }
                            """.trimIndent() + "\n"
                        }
                }
            }
        }
    }
}
