import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("buildsrc.convention.kotlin-jvm")
    id("buildsrc.convention.warnings-as-errors")
}

kotlin {
    coreLibrariesVersion = "2.0.21"
    compilerOptions {
        apiVersion.set(KotlinVersion.KOTLIN_2_0)
        freeCompilerArgs.add("-Xsuppress-version-warnings")
    }
}

val allModulesPagePlugin: Configuration = configurations.create("allModulesPagePlugin") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    compileOnly(libs.dokkaCore)
    compileOnly(libs.dokkaBase)
    compileOnly(libs.dokkaTemplating)
    compileOnly(libs.dokkaKotlinxHtml)

    testImplementation(libs.dokkaCore)
    testImplementation(libs.dokkaBase)
    testImplementation(libs.dokkaTemplating)
    testImplementation(libs.dokkaTestApi)
    testImplementation(libs.dokkaBaseTestUtils)
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
    testRuntimeOnly(libs.dokkaAnalysisKotlinSymbols)

    add(allModulesPagePlugin.name, libs.dokkaAllModulesPage)
}

abstract class PluginsClasspathArgument : CommandLineArgumentProvider {
    @get:Classpath
    abstract val classpath: ConfigurableFileCollection

    override fun asArguments(): Iterable<String> =
        listOf("-Dkatachi.dokka.allModulesPagePlugin=${classpath.files.joinToString(File.pathSeparator)}")
}

tasks.test {
    jvmArgumentProviders += objects.newInstance<PluginsClasspathArgument>().apply {
        classpath.from(allModulesPagePlugin)
    }
    maxHeapSize = "2g"
}
