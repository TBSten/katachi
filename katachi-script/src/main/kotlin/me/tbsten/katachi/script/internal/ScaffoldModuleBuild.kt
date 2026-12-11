package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

internal class ModuleBuild(
    val version: String,
    val konsist: Boolean,
    val contextFlag: Boolean,
    val pkg: String,
    val kotlinPlugin: String,
    val toolchain: Int?,
    val catalog: Boolean,
    val testFramework: String,
    val kotestVersion: String,
    val plan: CatalogPlan,
)

/**
 * `<module>/build.gradle.kts`. The only comment is the kotlinPluginNote, which follows the language
 * since it stays in the user's repository (KATACHI-357). No repositories { }: a project with
 * FAIL_ON_PROJECT_REPOS (Android) fails on them.
 * The kit's `write_module_build`.
 */
internal fun ScriptContext.writeModuleBuild(file: Path, b: ModuleBuild) {
    val toolchainBlock = b.toolchain?.let { "    jvmToolchain($it)\n\n" } ?: ""
    val kotlinBlock = when {
        b.contextFlag -> "kotlin {\n$toolchainBlock    compilerOptions.freeCompilerArgs.add(\"-Xcontext-parameters\")\n}\n\n"
        b.toolchain != null -> "kotlin {\n    jvmToolchain(${b.toolchain})\n}\n\n"
        // Nothing to write: without jvmToolchain it compiles with the JDK running Gradle.
        else -> ""
    }
    val p = b.plan
    val pluginLine: String
    val katachiLine: String
    var konsistLine: String
    val bomLine: String
    val engineLine: String
    val launcherLine: String
    if (b.catalog) {
        pluginLine = "    alias(${p.plugin})"
        katachiLine = "    testImplementation(${p.katachi})"
        konsistLine = "    testImplementation(${p.konsist})"
        bomLine = "    testImplementation(platform(${p.junitBom}))"
        engineLine = if (b.testFramework == "kotest") "    testImplementation(${p.kotest})" else "    testImplementation(${p.junitJupiter})"
        launcherLine = "    testRuntimeOnly(${p.junitLauncher})"
    } else {
        pluginLine = "    id(\"$KATACHI_PLUGIN_ID\") version \"${b.version}\""
        katachiLine = "    testImplementation(\"me.tbsten.katachi:katachi:${b.version}\")"
        konsistLine = "    testImplementation(\"me.tbsten.katachi:katachi-konsist:${b.version}\")"
        bomLine = "    testImplementation(platform(\"org.junit:junit-bom:$JUNIT_VERSION\"))"
        engineLine = if (b.testFramework == "kotest") "    testImplementation(\"io.kotest:kotest-runner-junit5:${b.kotestVersion}\")" else "    testImplementation(\"org.junit.jupiter:junit-jupiter\")"
        launcherLine = "    testRuntimeOnly(\"org.junit.platform:junit-platform-launcher\")"
    }
    if (!b.konsist) konsistLine = ""
    // kotlin("jvm") stays version-less even with the catalog; say why, so nobody turns it into an alias that fails.
    val kotlinPluginNote = if (b.catalog && b.kotlinPlugin == "kotlin(\"jvm\")") {
        pick(Messages.ScaffoldBuildFile.kotlinPluginNote)
    } else {
        ""
    }
    file.parent.createDirectories()
    file.writeText(
        """
        |plugins {
        |$kotlinPluginNote    ${b.kotlinPlugin}
        |$pluginLine
        |}
        |
        |${kotlinBlock}katachi {
        |    architecture = "${b.pkg}.test.architecture.projectArchitecture"
        |}
        |
        |tasks.test {
        |    outputs.upToDateWhen { false }
        |    outputs.cacheIf { false }
        |
        |    useJUnitPlatform()
        |    testLogging {
        |        events("passed", "failed", "skipped")
        |        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        |        showStandardStreams = true
        |    }
        |}
        |
        |dependencies {
        |$katachiLine
        |$konsistLine
        |$bomLine
        |$engineLine
        |$launcherLine
        |}
        |
        """.trimMargin(),
    )
}
