plugins {
    id("buildsrc.convention.katachi-kotlin-library")
    id("buildsrc.convention.katachi-publish")
}

dependencies {
    api(project(":katachi"))
    // The front matter of a Markdown file is YAML, read and checked with the YAML module's parser.
    implementation(project(":katachi-yaml"))
    implementation(libs.jetbrainsMarkdown)

    testImplementation(testFixtures(project(":katachi")))
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
}
