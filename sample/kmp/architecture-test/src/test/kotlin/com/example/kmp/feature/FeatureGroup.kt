package com.example.kmp.feature

import com.example.kmp.feature.featureComponent
import com.example.kmp.feature.route
import com.example.kmp.feature.screen
import com.example.kmp.feature.screenPreview
import com.example.kmp.feature.viewModel
import com.example.kmp.forbiddenContents
import com.example.kmp.ui.uiGroup
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.featureGroup() = "Feature".group {
    title = "Feature"
    summary = "One module per screen. :feature:<name> always holds a Screen / ViewModel / Route"
    description = """
        A layer of modules that grows by one per screen. There are `:feature:home` and
        `:feature:settings`; adding a screen means adding a module.

        Screen / ViewModel / Route are collected here because each of them exists for a single
        screen. Each file is named after the module: `:feature:home` has `HomeScreen.kt` /
        `HomeViewModel.kt` / `HomeRoute.kt`, and the check holds them to it, so a
        `ProfileScreen.kt` in `:feature:home` is reported.

        It is separate from the Ui group because the two grow differently. A feature is a place
        where modules are expected to multiply, and one declaration of the directory `feature/*`
        covers any number of them. Adding something to `:ui` or `:navigation`, on the
        other hand, is a design decision. Merging them into one group would erase that difference
        from the generated documentation.

        A screen's `@Preview` functions (ScreenPreview) sit in the same module as the screen they
        draw.

        Only the screen parts (FeatureComponent) grow in number inside a single feature, and they
        can be generated from a template. The module directory and its package directory are
        both named `feature`, so `--arg feature=home` picks the module to generate into.

        Every role in this group is `commonMain`. There is no `androidMain` / `iosMain` around the
        screens. Platform differences stay inside ExpectDeclaration and ActualImplementation of the Data group.
    """.trimIndent()
    forbiddenContents = """
        - Parts used by several screens. Those are Component in `:ui`
        - Fetching data. It lives in `:data`, and a feature reads it through an interface
        - Dependencies on other features. Screens do not connect directly; they go through
          `Destination` in `:navigation`
    """.trimIndent()

    screen()
    viewModel()
    route()
    featureComponent()
    screenPreview()
}
