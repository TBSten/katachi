plugins {
    id("buildsrc.convention.katachi-kotlin-library")
    id("buildsrc.convention.katachi-publish")
    // Tests only: the specs that read one source with Konsist and with the Analysis API engine, in one JVM.
    id("buildsrc.convention.katachi-kotlin-engine-classpath")
}

dependencies {
    api(project(":katachi"))
    api(libs.konsist)

    testImplementation(testFixtures(project(":katachi")))
    testImplementation(project(":katachi-kotlin"))
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
}

tasks.test {
    listOf("katachi.pbt.seed", "katachi.pbt.scale").forEach { key ->
        providers.gradleProperty(key).orNull?.let { systemProperty(key, it) }
    }
    providers.systemProperty("katachi.golden.update").orNull?.let { systemProperty("katachi.golden.update", it) }
    if ((providers.gradleProperty("katachi.pbt.scale").orNull?.toDoubleOrNull() ?: 1.0) > 1.0) maxHeapSize = "4g"
}
