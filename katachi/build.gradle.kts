plugins {
    id("buildsrc.convention.kotlin-jvm")
    id("buildsrc.convention.warnings-as-errors")
    id("buildsrc.convention.katachi-kotlin-library")
    id("buildsrc.convention.katachi-publish")
    alias(libs.plugins.kotlinPluginSerialization)

    `java-test-fixtures`
}

group = "me.tbsten.katachi"
version = libs.versions.katachi.get()

kotlin {
    explicitApi()

    compilerOptions {
        optIn.add("me.tbsten.katachi.InternalKatachiApi")
        optIn.add("me.tbsten.katachi.ExperimentalKatachiApi")
        optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
    }
}

dependencies {
    api(libs.kotlinxSerializationCore)

    compileOnly(libs.jetbrainsAnnotations)

    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
    testImplementation(libs.jsonSchemaValidator)
    testImplementation(libs.jimfs)
}

tasks.processResources {
    val katachiVersion = version.toString()
    inputs.property("katachiVersion", katachiVersion)
    filesMatching("META-INF/katachi/version.properties") {
        expand("katachiVersion" to katachiVersion)
    }
}

tasks.test {
    listOf("kotest.tags", "kotest.tags.include", "kotest.tags.exclude").forEach { key ->
        providers.systemProperty(key).orNull?.let { systemProperty(key, it) }
    }
    providers.systemProperty("katachi.golden.update").orNull?.let { systemProperty("katachi.golden.update", it) }
    listOf("katachi.pbt.seed", "katachi.pbt.scale").forEach { key ->
        providers.gradleProperty(key).orNull?.let { systemProperty(key, it) }
    }
}

val testFixturesVariants = setOf(
    "testFixturesApiElements",
    "testFixturesRuntimeElements",
    "testFixturesSourcesElements",
)
afterEvaluate {
    components.named("java", AdhocComponentWithVariants::class.java) {
        configurations.matching { it.name in testFixturesVariants }.forEach { variant ->
            withVariantsFromConfiguration(variant) { skip() }
        }
    }
}

dokka {
    dokkaSourceSets.matching { it.name == "testFixtures" }.configureEach {
        suppress.set(true)
    }
}
