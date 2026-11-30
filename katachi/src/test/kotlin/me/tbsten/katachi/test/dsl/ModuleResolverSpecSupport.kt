package me.tbsten.katachi.test.dsl

import me.tbsten.katachi.check.internal.moduleIndex
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.internal.ModuleIndex
import me.tbsten.katachi.dsl.internal.ModulePattern
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

/**
 * A build shaped like the KMP sample: nested modules, a `feature/` that grows, a
 * directory Gradle knows nothing about (`app/ios`), and an included build.
 */
internal fun sampleTree() = fakeFileSystem(workingDirectory = "/repo") {
    "/repo" {
        "settings.gradle.kts"()
        "build.gradle.kts"()
        "gradlew"()
        ".git" { "HEAD"() }
        "app" {
            "android" { "build.gradle.kts"(); "src/commonMain" { "App.kt"() } }
            "ios" { "iosApp" { "Info.plist"() } }
        }
        "core" {
            "data" {
                "build.gradle.kts"()
                "remoteApi" { "build.gradle.kts"() }
            }
        }
        "feature" {
            "home" { "build.gradle.kts"() }
            "settings" { "build.gradle"() }
            "debug-menu" { "build.gradle.kts"() }
        }
        "buildLogic" {
            "settings.gradle.kts"()
            "convention" { "build.gradle.kts"() }
        }
        "docs" { "README.md"() }
    }
}

internal val root = FsPath.of("/repo")

internal fun index(): ModuleIndex = moduleIndex(sampleTree(), root)

internal fun expand(key: String) = index().expand(ModulePattern.compile(key, DeclarationSite.Unknown))
