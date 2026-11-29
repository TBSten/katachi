import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.jetbrains.intellij.platform.settings") version "2.18.1"
}

rootProject.name = "katachi-intellij-plugin"

dependencyResolutionManagement {
    versionCatalogs {
        create("katachiLibs") { from(files("../gradle/libs.versions.toml")) }
    }
    repositories {
        mavenCentral()
        google()
        intellijPlatform {
            defaultRepositories()
        }
    }
}
