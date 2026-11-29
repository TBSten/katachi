package com.example.kmp.ui

import com.example.kmp.feature.screen
import com.example.kmp.forbiddenContents
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.theme() = "Theme".role {
    title = "Theme"
    summary = "The theme package of the :ui module. The MaterialTheme setup and the design tokens for color and spacing"
    description = """
        A package that gathers the raw material of the app's look in one place. `AppTheme` is the
        app's only theme, and the entry point (`AppRoot`) and `PreviewRoot`, which every preview
        goes through, wrap their content in it. To keep the theme from splitting in two, do not
        write `MaterialTheme { }` directly anywhere else.

        `AppSpacing` sits next to `AppTheme` because Material 3 has no scheme for spacing.
        Colors can be distributed through `ColorScheme`, but there is no mechanism for spacing,
        so it is an `object` that components read directly. Tokens are added in this package.

        The theme is in Kotlin, not in Android's `res/values/themes.xml`, because this is KMP.
        iOS has no `res/`, so a look written in resource XML cannot be shared. Only what the
        Android build requires, such as the app name, stays in AndroidResource of `:app:android`.
    """.trimIndent()
    forbiddenContents = """
        - Colors and sizes used by only one screen. Those are constants inside that screen
        - `@Composable` components. They go in the `component` package
    """.trimIndent()
    example("AppTheme", "The theme of the whole app")
    example("AppSpacing", "The spacing tokens")
    layout {
        "ui" {
            "commonMain".sourceSet / kotlin / "com/example/kmp/ui" / "theme" / "*".ktFile()
        }
    }
}
