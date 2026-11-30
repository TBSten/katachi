package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.pascalCase

/** Two feature modules and one core module, all found by their build file. */
val moduleDiscoveryFailureDefinition = architectureOf {
    gradle(requireWrapper = false)
    "app".group {
        "Screen".role {
            layout {
                "feature" / capture("feature") / mainSourceSet / kotlin /
                    "${capture("feature").pascalCase}Screen".ktFile()
            }
        }
        "Core".role { layout { "core/*" { } } }
    }
}

val tree = repositoryOf {
    "settings.gradle.kts"()
    "build.gradle.kts"()
    "feature" {
        "cart" { "build.gradle.kts"(); "src/main/kotlin" { "CartScreen.kt"() } }
        "home" { "build.gradle.kts"(); "src/main/kotlin" { "HomeScreen.kt"() } }
    }
    "core" { "data" { "build.gradle.kts"() } }
}

/**
 * The same project with one directory named by a role, holding no build file.
 *
 * A plain directory key never asks the search for anything, so the walk keeps looking into
 * `feature/home` however the search went, and the search asks about every directory whether
 * or not it turns out to be a module. With nothing inside for `gradle()` to declare, a
 * failed search is the only violation of the run.
 */
val namedDefinition = architectureOf {
    gradle(requireWrapper = false)
    "app".group { "Home".role { layout { "feature/home" { } } } }
}

val namedTree = repositoryOf {
    "settings.gradle.kts"()
    "build.gradle.kts"()
    "feature" { "home" { } }
}

val homeSettingsFile = "/repo/feature/home/settings.gradle.kts"
