dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "katachi"

include(":katachi")

include(":katachi-konsist")
include(":katachi-konture")
include(":katachi-kotlin")
include(":katachi-kotlin-engine")
include(":katachi-gradle-plugin")
include(":katachi-script")

include(":architecture-test")
include(":benchmark")
include(":tool:dokka")
