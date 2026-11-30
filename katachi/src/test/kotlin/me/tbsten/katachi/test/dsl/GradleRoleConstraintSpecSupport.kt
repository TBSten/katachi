package me.tbsten.katachi.test.dsl

import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FakeFileSystemScope

/** A Kotlin DSL build with two modules below the root project, the same tree `GradleGroupSpec` uses. */
fun gradleRoleConstraintKotlinDslBuild(block: FakeFileSystemScope.() -> Unit = {}) = repositoryOf {
    "settings.gradle.kts"()
    "build.gradle.kts"()
    "gradle.properties"()
    "gradlew"()
    "gradlew.bat"()
    "gradle" {
        "libs.versions.toml"()
        "wrapper" {
            "gradle-wrapper.jar"()
            "gradle-wrapper.properties"()
        }
    }
    "app" { "build.gradle.kts"() }
    "core" { "data" { "build.gradle.kts"() } }
    block()
}
