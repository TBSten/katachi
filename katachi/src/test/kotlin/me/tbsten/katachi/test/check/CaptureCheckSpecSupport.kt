package me.tbsten.katachi.test.check

import me.tbsten.katachi.test.dsl.files.FakeFileSystem

/** A tree with a feature module that holds a file of the role, a file of no role and a missing directory's sibling. */
internal fun featureTree(): FakeFileSystem = repositoryOf {
    "feature" {
        "home" {
            "build.gradle.kts"()
            "src" { "HomeViewModel.kt"(); "Stray.txt"() }
        }
        "settings" {
            "build.gradle.kts"()
            "src" { "SettingsViewModel.kt"(); "OtherViewModel.kt"() }
            "extra" { "Note.kt"() }
        }
    }
    "docs" {
        "home" { "HomeViewModel.kt"(); "README.md"() }
        "deep" { "nested" { "X.kt"() } }
    }
}

/**
 * A tree whose `feature/<module>/pkg/<package>/` levels agree for `home` and disagree for the
 * `settings` package inside the `home` module, with file names that follow and do not follow the
 * feature name.
 */
internal fun boundTree(): FakeFileSystem = repositoryOf {
    "feature" {
        "home" {
            "pkg" {
                "home" { "HomeScreen.kt"(); "ProfileScreen.kt"() }
                "settings" { "HomeScreen.kt"() }
            }
        }
        "my-page" { "pkg" { "my-page" { "MyPageScreen.kt"() } } }
    }
}
