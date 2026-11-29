@file:OptIn(ExperimentalKatachiApi::class)

package com.example.sample.ui

import com.example.sample.allowedContents
import com.example.sample.feature.screen
import com.example.sample.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.component() = "Component".role {
    title = "Shared component"
    summary = "A part in the component package of the :ui module, used across features"
    description = """
        A Compose part called from several screens. Like `AppButton`, it is a thin layer over
        Material3, so that a change of shape or emphasis reaches every screen at once.

        How the look is chosen is expressed with types inside this package. `AppButton` takes an
        `emphasis: AppButtonEmphasis` and handles `Filled` versus `Outlined` internally. The aim
        of this role is that callers need not pick between Material3's `Button` and
        `OutlinedButton` themselves, so a part, the enum for it and its `@Preview` go in the
        same file.

        A `@Preview` is a `private` `@Composable` at the end of the same file as its part, with
        the body wrapped in `PreviewRoot { }` from the `preview` package of `:ui`, so the theme
        and background are decided in one place. It passes only state. `ktFileContent { }`
        checks the declarations of the file: the part named after it, its `private` previews and
        the type it picks its look with. "Is wrapped in `PreviewRoot`" is in a function's body,
        which `ktFileContent { }` does not read, so it is held by this description and by the
        template, which writes the preview wrapped from the start.

        File names are not restricted to `*.kt`, because parts are expected to multiply.

        Can be generated from a template. The whole file name is `capture("name")`, so `--arg
        template=Component --arg name=AppLabel` produces `AppLabel.kt` (starting with `App` is a
        convention of this role, not something the layout enforces).
    """.trimIndent()
    allowedContents = """
        Only what two or more features use, or are decided to use, belongs here. A part used by
        a single screen goes in that feature module.
    """.trimIndent()
    forbiddenContents = """
        - State held in the part. Pass values and callbacks (`text`, `onClick`) instead of
          keeping them with `remember`
        - Dependencies on `:data` or `:feature:*`. `:ui` knows neither the layers below nor the
          features beside it
        - Hard-coded colors or typography. Read them from `MaterialTheme` (see the Theme role)
    """.trimIndent()
    example("AppButton", "The app-wide button")
    // The whole file name is one capture: `component/` comes from the layout, and the name
    // passed to `--arg name=` becomes both the file name and the composable's own name. The
    // preview is wrapped in `PreviewRoot { }` from the start, as this role's description asks.
    //   ./gradlew :architecture-test:katachiTemplate --arg template=Component --arg name=AppLabel
    layout {
        "ui" {
            mainSourceSet / kotlin / "com/example/sample/ui" / "component" / capture("name").ktFile()
                .template {
                    val name = captureValue("name")
                    val previewText by stringParameter(default = name)

                    """
                        package com.example.sample.ui.component

                        import androidx.compose.material3.Text
                        import androidx.compose.runtime.Composable
                        import androidx.compose.ui.Modifier
                        import androidx.compose.ui.tooling.preview.Preview
                        import com.example.sample.ui.preview.PreviewRoot

                        /** Shared ${name.lowercase()}, called by feature modules instead of Material's own. */
                        @Composable
                        fun $name(
                            text: String,
                            modifier: Modifier = Modifier,
                        ) {
                            Text(text = text, modifier = modifier)
                        }

                        @Preview(showBackground = true)
                        @Composable
                        private fun ${name}Preview() = PreviewRoot {
                            $name(text = "$previewText")
                        }
                    """.trimIndent() + "\n"
                }
        }
    }
    // The part named after the file, its previews (private: nothing else calls them) and the type
    // it picks its look with (AppButton.kt -> AppButtonEmphasis). :ui imports neither :data nor
    // :feature:*, so those imports fail.
    ktFileContent {
        `package`("com.example.sample.ui.component")

        `import`("androidx.compose.**")
        `import`("com.example.sample.ui.**")

        required(annotated("Composable"), public, `fun`, fileName)
        allow(annotated("Preview"), private, `fun`, "*Preview")
        allow(public, enum, `class`, "$fileName*") { allow(entry, "*") } // entries only (Filled, Outlined), no other member
    }
}
