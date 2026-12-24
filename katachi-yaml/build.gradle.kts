plugins {
    id("buildsrc.convention.katachi-kotlin-library")
    id("buildsrc.convention.katachi-publish")
}

dependencies {
    api(project(":katachi"))
    // yamlFileSchema takes the same JSON Schema values as jsonFileSchema, and checks with the same validator.
    api(project(":katachi-json"))
    implementation(libs.snakeyamlEngineKmp)
    // The type of a compiled schema is in the signatures of the katachi-json functions it calls.
    implementation(libs.optimumJsonSchemaValidator)

    testImplementation(testFixtures(project(":katachi")))
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
}
