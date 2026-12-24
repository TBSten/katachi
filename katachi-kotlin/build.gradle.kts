plugins {
    id("buildsrc.convention.katachi-kotlin-library")
    id("buildsrc.convention.katachi-kotlin-engine-classpath")
}

kotlin {
    compilerOptions {
        optIn.add("me.tbsten.katachi.InternalKatachiApi")
    }
}

dependencies {
    api(project(":katachi"))

    testImplementation(testFixtures(project(":katachi")))
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
}
