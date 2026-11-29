@file:OptIn(ExperimentalKatachiApi::class)

package com.example.sample.testing

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.katachi.katachiDefinition

fun DeclarationContainerScope.groupDefinition() =
    katachiDefinition.group(rootPackage = "com.example.sample", name = "GroupDefinition", content = groupHelpers) {
        title = "Group definition"
        summary = "<group>/<Name>Group.kt, one group of the definition, which lists its roles by calling their functions"
        description = """
            One group of the definition per file, in `<group>/<Name>Group.kt`, and the file name
            says which group it is. The directory is the group's name as written in
            `"Ui".group { }` with its first letter in lower case (`ui/UiGroup.kt`), and a group
            inside a group sits in a directory inside it. A group says what it is made of by
            calling the role functions in order, and the roles it calls sit beside it in that
            directory. A file that is not a `*Group.kt` or `*Role.kt` in there, such as a shared
            helper, becomes an `[UnexpectedFile]`.

            `:architecture-test` is a plain `kotlin("jvm")` module that belongs to no layer of the
            app. It is not an Android module because katachi is a JVM library and the definition can
            take the same shape whatever the project type. Its package cannot be derived from the
            module path (applied as is it would become `com/example/sample/architectureTest`), so
            the roles of this module write `com/example/sample` directly.

            Not called from anywhere on its own: add the call to `ProjectArchitecture.kt` once the
            group says something.
        """.trimIndent()
        example("ui/UiGroup.kt", "The declaration of the Ui group")
        // A new group, as a skeleton to fill in.
        //   ./gradlew :architecture-test:katachiTemplate \
        //       --arg template=Testing.GroupDefinition --arg name=Domain --arg dir=domain
    }

// A helper that only the roles of one group read sits in that group's file (`featureSources` and
// `FeatureModule` in `feature/FeatureGroup.kt`, `DataDomain` in `data/DataGroup.kt`), so the recommended
// rules of a group file are widened by just that.
private val groupHelpers: KtFileContentScope.() -> Unit = {
    allow(internal, `fun`, "*")
    allow(enum, `class`, "*") {
        allow(entry, "*")
        allow(`val`, "*")
    }
}
