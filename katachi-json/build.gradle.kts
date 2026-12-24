plugins {
    id("buildsrc.convention.katachi-kotlin-library")
    id("buildsrc.convention.katachi-publish")
}

dependencies {
    api(project(":katachi"))
    api(libs.kotlinxSerializationJson)

    testImplementation(testFixtures(project(":katachi")))
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
}
