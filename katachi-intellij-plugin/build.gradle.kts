import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.FailureLevel
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    id("org.jetbrains.intellij.platform")
    idea
}

group = "me.tbsten.katachi.intellij"
version = katachiLibs.versions.katachiIntellij.get().let { base ->
    val timestampVersion = providers.gradleProperty("katachi.timestampVersion").orNull
    if (timestampVersion == null || timestampVersion == "false") base
    else "$base-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd_HHmm"))
}

kotlin {
    jvmToolchain(21)
    compilerOptions { allWarningsAsErrors.set(true) }
}

fun syncedSources(sourceSetName: String, vararg directories: String): TaskProvider<Sync> =
    tasks.register<Sync>("sync${sourceSetName.replaceFirstChar { it.uppercase() }}Sources") {
        description = "Copies ${directories.joinToString()} for the `$sourceSetName` source set to compile."
        directories.forEach { from(it) }
        into(layout.buildDirectory.dir("generated/sources/$sourceSetName/kotlin"))
    }

fun syncedResources(sourceSetName: String, directory: String): TaskProvider<Sync> =
    tasks.register<Sync>("sync${sourceSetName.replaceFirstChar { it.uppercase() }}Resources") {
        description = "Copies $directory for the `$sourceSetName` source set to read."
        from(directory)
        into(layout.buildDirectory.dir("generated/resources/$sourceSetName"))
    }
sourceSets {
    main { kotlin.srcDir("src/shared/kotlin") }
    test { kotlin.srcDir("src/sharedTest/kotlin") }
    create("preview") { kotlin.srcDir(syncedSources("preview", "src/shared/kotlin")) }
}
val previewImplementation: Configuration = configurations.getByName("previewImplementation")

dependencies {
    intellijPlatform {
        intellijIdea(libs.versions.intellijIdea.get())
        bundledPlugin("org.jetbrains.kotlin")
        bundledPlugin("com.intellij.gradle")
        bundledPlugin("com.intellij.mcpServer")
        bundledModule("intellij.platform.jewel.foundation")
        bundledModule("intellij.platform.jewel.ui")
        bundledModule("intellij.platform.jewel.ideLafBridge")
        bundledModule("intellij.libraries.compose.runtime.desktop")
        bundledModule("intellij.libraries.compose.foundation.desktop")
        bundledModule("intellij.libraries.skiko")
        testFramework(TestFrameworkType.Platform)
        testBundledPlugin("com.intellij.java")
    }
    testImplementation(libs.junit4)
    testImplementation(sourceSets["preview"].output)

    previewImplementation(compose.desktop.currentOs)
    "previewCompileOnly"(
        files(
            configurations.named("intellijPlatformClasspath")
                .map { platform -> platform.filter { it.name == "util-8.jar" } })
    )
    val jewelForIde = libs.versions.jewelForIde.get()
    previewImplementation("org.jetbrains.jewel:jewel-int-ui-standalone:${libs.versions.jewel.get()}-$jewelForIde")
    previewImplementation("com.jetbrains.intellij.platform:icons:$jewelForIde")
}

intellijPlatform {
    buildSearchableOptions = false
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "261"
            untilBuild = provider { null }
        }
    }
    pluginVerification {
        freeArgs = listOf("-mute", "TemplateWordInPluginId")
        ignoredProblemsFile = layout.projectDirectory.file("verifyPlugin-ignored-problems.txt")
        failureLevel = listOf(
            FailureLevel.COMPATIBILITY_PROBLEMS,
            FailureLevel.COMPATIBILITY_WARNINGS,
            FailureLevel.INVALID_PLUGIN,
            FailureLevel.PLUGIN_STRUCTURE_WARNINGS,
            FailureLevel.MISSING_DEPENDENCIES,
            FailureLevel.SCHEDULED_FOR_REMOVAL_API_USAGES,
            FailureLevel.INTERNAL_API_USAGES,
            FailureLevel.OVERRIDE_ONLY_API_USAGES,
            FailureLevel.NON_EXTENDABLE_API_USAGES,
        )
        ides {
            recommended()
            create(IntelliJPlatformType.AndroidStudio, "2026.1.4.8")
            create(IntelliJPlatformType.AndroidStudio, "2026.2.2.9")
        }
    }
}

abstract class CheckDeprecatedApiUsagesTask : DefaultTask() {
    @get:InputDirectory
    abstract val reportsDirectory: DirectoryProperty

    @get:InputFile
    abstract val allowedUsagesFile: RegularFileProperty

    @TaskAction
    fun check() {
        val reports = reportsDirectory.get().asFile
        val allowedFile = allowedUsagesFile.get().asFile
        val allowed = allowedFile.readLines().filter { it.isNotBlank() && !it.startsWith("//") }.map(::Regex)
        val usages =
            reports.walkTopDown().filter { it.isFile && it.name == "deprecated-usages.txt" }.flatMap { report ->
                val ide = report.relativeTo(reports).invariantSeparatorsPath.substringBefore('/')
                report.readLines().filter { it.isNotBlank() }.map { ide to it }
            }.toList()
        allowed.filter { pattern -> usages.none { (_, usage) -> pattern.matches(usage) } }.forEach { pattern ->
            logger.warn("No IDE reports the allowed deprecated usage ${pattern.pattern} any more: remove it from file://${allowedFile.absolutePath} ")
        }
        val unexpected = usages.filter { (_, usage) -> allowed.none { it.matches(usage) } }
        if (unexpected.isNotEmpty()) {
            throw GradleException(
                """
                |verifyPlugin reports ${unexpected.size} deprecated API usage(s) that file://${allowedFile.absolutePath} does not allow:
                |${unexpected.joinToString("\n") { (ide, usage) -> "  $ide: $usage" }}
                |Move to the API that replaces it. Only when every supported build (sinceBuild and up) needs the deprecated one, add a line to that file with the reason.
                """.trimMargin()
            )
        }
    }
}

val verifyPluginTask = tasks.named<VerifyPluginTask>("verifyPlugin")
val checkDeprecatedApiUsages = tasks.register<CheckDeprecatedApiUsagesTask>("checkDeprecatedApiUsages") {
    group = "verification"
    description =
        "Fails on the deprecated API usages verifyPlugin reports, except the ones verifyPlugin-allowed-deprecated-usages.txt lists."
    reportsDirectory = verifyPluginTask.flatMap { it.verificationReportsDirectory }
    allowedUsagesFile = layout.projectDirectory.file("verifyPlugin-allowed-deprecated-usages.txt")
}
verifyPluginTask.configure { finalizedBy(checkDeprecatedApiUsages) }

sourceSets {
    create("integrationTest") {
        compileClasspath += sourceSets.main.get().output
        runtimeClasspath += sourceSets.main.get().output
    }
}

configurations.getByName("integrationTestImplementation") { extendsFrom(configurations.testImplementation.get()) }
dependencies {
    intellijPlatform { testFramework(TestFrameworkType.Starter, configurationName = "integrationTestImplementation") }
    "integrationTestImplementation"(libs.junit.jupiter)
    "integrationTestRuntimeOnly"(libs.junit.platform.launcher)
    "integrationTestImplementation"(libs.kodein.di)
    "integrationTestImplementation"(libs.kotlinx.coroutines.core)
    "integrationTestRuntimeOnly"(libs.kotlin.stdlib.starter)
    "integrationTestCompileOnly"(compose.runtime)
}
intellijPlatformTesting.testIdeUi.register("integrationTest") {
    task {
        val integrationTestSourceSet = sourceSets.getByName("integrationTest")
        testClassesDirs = integrationTestSourceSet.output.classesDirs
        classpath = integrationTestSourceSet.runtimeClasspath
        useJUnitPlatform()
        systemProperty("katachi.smoke.sampleProject", rootDir.resolve("../sample/jvm").canonicalPath)
        systemProperty("katachi.smoke.ideHome", intellijPlatform.platformPath.toString())
        systemProperty("katachi.smoke.workDir", layout.buildDirectory.dir("integrationTest").get().asFile.path)
        systemProperty(
            "allure.results.directory",
            layout.buildDirectory.dir("integrationTest/allure-results").get().asFile.path
        )
    }
}

intellijPlatformTesting.testIdeUi.register("integrationTest263") {
    type = IntelliJPlatformType.IntellijIdea
    version = "263.7307.112"
    task {
        val integrationTestSourceSet = sourceSets.getByName("integrationTest")
        testClassesDirs = integrationTestSourceSet.output.classesDirs
        classpath = integrationTestSourceSet.runtimeClasspath
        useJUnitPlatform()
        systemProperty("katachi.smoke.sampleProject", rootDir.resolve("../sample/jvm").canonicalPath)
        systemProperty("katachi.smoke.workDir", layout.buildDirectory.dir("integrationTest263").get().asFile.path)
        systemProperty(
            "allure.results.directory",
            layout.buildDirectory.dir("integrationTest263/allure-results").get().asFile.path
        )
        // The 263 distribution this task resolved, not the build SDK's.
        val ideHome = this
        doFirst { systemProperty("katachi.smoke.ideHome", ideHome.platformPath.toString()) }
    }
}

intellijPlatformTesting.testIdeUi.register("integrationTestAndroidStudio") {
    val localAndroidStudio = providers.gradleProperty("katachi.androidStudio.localPath").orNull
    if (localAndroidStudio != null) {
        localPath.set(file(localAndroidStudio))
    } else {
        type = IntelliJPlatformType.AndroidStudio
        version = "2026.2.2.9"
    }
    task {
        val integrationTestSourceSet = sourceSets.getByName("integrationTest")
        testClassesDirs = integrationTestSourceSet.output.classesDirs
        classpath = integrationTestSourceSet.runtimeClasspath
        useJUnitPlatform()
        systemProperty("katachi.smoke.sampleProject", rootDir.resolve("../sample/jvm").canonicalPath)
        systemProperty(
            "katachi.smoke.workDir",
            layout.buildDirectory.dir("integrationTestAndroidStudio").get().asFile.path
        )
        systemProperty("katachi.smoke.ideProduct", "AndroidStudio")
        systemProperty(
            "allure.results.directory",
            layout.buildDirectory.dir("integrationTestAndroidStudio/allure-results").get().asFile.path
        )
        val ideHome = this
        doFirst {
            val home = ideHome.platformPath
            systemProperty(
                "katachi.smoke.ideHome",
                (if (home.fileName.toString().endsWith(".app")) home.resolve("Contents") else home).toString()
            )
        }
    }
}

sourceSets {
    create("uiTest") {
        kotlin.srcDir("src/uiTest/kotlin")
        kotlin.srcDir(syncedSources("uiTest", "src/shared/kotlin", "src/sharedTest/kotlin"))
        resources.srcDir(syncedResources("uiTest", "src/test/resources"))
    }
}
idea.module {
    generatedSourceDirs.add(layout.buildDirectory.dir("generated/sources/preview/kotlin").get().asFile)
    generatedSourceDirs.add(layout.buildDirectory.dir("generated/sources/uiTest/kotlin").get().asFile)
}
dependencies {
    "uiTestImplementation"(compose.desktop.currentOs)
    "uiTestImplementation"(libs.compose.ui.test.junit4)
    "uiTestImplementation"("org.jetbrains.jewel:jewel-int-ui-standalone:${libs.versions.jewel.get()}-${libs.versions.jewelForIde.get()}")
    "uiTestImplementation"("com.jetbrains.intellij.platform:icons:${libs.versions.jewelForIde.get()}")
    "uiTestImplementation"(libs.kotest.property)
    "uiTestImplementation"(libs.junit4)
    "uiTestImplementation"(
        files(
            configurations.named("intellijPlatformClasspath")
                .map { platform -> platform.filter { it.name == "util-8.jar" } })
    )
}
val uiTest = tasks.register<Test>("uiTest") {
    group = "verification"
    description = "Property-based and UI tests over the real Composables on standalone Compose."
    val uiTestSourceSet = sourceSets.getByName("uiTest")
    testClassesDirs = uiTestSourceSet.output.classesDirs
    classpath = uiTestSourceSet.runtimeClasspath
    jvmArgs("-Djava.awt.headless=true", "-Dskiko.renderApi=SOFTWARE")
    providers.gradleProperty("katachi.pbt.scale").orNull?.let { systemProperty("katachi.pbt.scale", it) }
    providers.gradleProperty("katachi.pbt.seed").orNull?.let { systemProperty("katachi.pbt.seed", it) }
    // Where a failing property writes its shrunk operation sequence and the PNG of the state it failed on.
    systemProperty("katachi.pbt.outDir", layout.buildDirectory.dir("uiTest-failures").get().asFile.path)
}
tasks.test { dependsOn(uiTest) }

tasks.test { systemProperty("idea.kotlin.plugin.use.k2", "true") }

val testProjectKotlinStdlib: Configuration by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies { testProjectKotlinStdlib("org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}") }

class TestProjectKotlinStdlibArgument(
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) val jars: FileCollection,
) : CommandLineArgumentProvider {
    override fun asArguments(): List<String> = listOf("-Dkatachi.test.kotlinStdlib=${jars.singleFile.absolutePath}")
}
tasks.test { jvmArgumentProviders.add(TestProjectKotlinStdlibArgument(testProjectKotlinStdlib)) }

tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.register<Test>("testK1") {
    group = "verification"
    description = "Runs the PSI-only authoring tests (completion, definition errors) under the K1 Kotlin plugin."
    val base = tasks.test.get()
    testClassesDirs = base.testClassesDirs
    classpath = base.classpath
    jvmArgumentProviders.addAll(base.jvmArgumentProviders)
    jvmArgs(base.jvmArgs)
    systemProperties(base.systemProperties)
    systemProperty("idea.kotlin.plugin.use.k2", "false")
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-Didea.kotlin.plugin.use.k2=false",
            "-Didea.kotlin.plugin.use.k1=true"
        )
    })
    systemProperty("katachi.test.expectK1", "true")
    dependsOn(tasks.named("prepareTestSandbox"))
    // TODO: the injection tests (*TemplateInjector*, *MultiTemplateInjection*, F-15) fail under K1 only where a `.kts` fragment
    //  makes K1's ScriptClassRootsUpdater log a workspace-model error (4 tests; confirmed in a real K1 run, once the K1 properties took effect). Not yet known whether that is only the test base or a red IDE
    //  error in a real K1 IDE (see the L-A A1 review in open-issues / L-V V2); then either narrow AnalysisTestBase.IGNORABLE_ERROR_PATTERNS
    //  (by category and class) and put F-15 back here, or fix the cause.
    filter {
        // A renamed class that leaves no test under a pattern would otherwise stay green with 0 tests.
        isFailOnNoMatchingTests = true
        includeTestsMatching("*Completion*")
        includeTestsMatching("*DefinitionError*")
        includeTestsMatching("*AutoPopup*")
    }
}

tasks.test {
    providers.systemProperty("katachi.gutter.golden.update").orNull?.let {
        systemProperty(
            "katachi.gutter.golden.update",
            it
        )
    }
}

fun registerPreviewTask(name: String, mode: String, desc: String) = tasks.register<JavaExec>(name) {
    group = "preview"
    description = desc
    mainClass.set("me.tbsten.katachi.intellij.preview.PreviewMainKt")
    classpath = sourceSets["preview"].runtimeClasspath
    jvmArgs("-Djava.awt.headless=true", "-Dskiko.renderApi=SOFTWARE")
    providers.gradleProperty("katachi.preview.noSystemFonts").orNull?.let {
        systemProperty(
            "katachi.preview.noSystemFonts",
            it
        )
    }
    providers.gradleProperty("katachi.preview.failOnChange").orNull?.let {
        systemProperty("katachi.preview.failOnChange", it)
    }
    args(mode)
}
registerPreviewTask(
    "renderPreview",
    "render",
    "Render preview PNGs and write the gallery (build/preview/index.html), without comparing them."
)

/**
 * Draws the preview PNGs of the base commit, to compare with: the golden of verifyPreview is not
 * committed, it is rendered on the same machine every time, so the OS and its fonts never differ.
 *
 * The base is `git merge-base HEAD <katachi.preview.base>` (default `origin/main`; `none` skips the
 * comparison). It is checked out in a git worktree under build/preview-base and its own
 * `renderPreview` is run there (`updatePreview` for a base from before that task existed); the
 * PNGs are kept per commit, so running verifyPreview again on the same base renders nothing.
 * When the base is HEAD and nothing is changed, there is nothing to compare and it draws nothing.
 */
abstract class RenderPreviewBase : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Internal abstract val repoDir: DirectoryProperty
    @get:Internal abstract val pluginDir: DirectoryProperty
    @get:Internal abstract val workDir: DirectoryProperty
    @get:Internal abstract val baseRef: Property<String>

    /** The directory verifyPreview compares with, or none when there is nothing to compare. */
    @get:Internal val baseDir: Provider<File> get() = workDir.file("base-dir.txt").map { it.asFile }
        .map { f -> f.takeIf { it.isFile }?.readText()?.trim().orEmpty() }
        .map { File(it) }

    init {
        // It reads git, which Gradle cannot see as an input.
        outputs.upToDateWhen { false }
    }

    private fun git(vararg args: String, dir: File = repoDir.get().asFile, ignoreExitValue: Boolean = false): Pair<Int, String> {
        val out = ByteArrayOutputStream()
        val result = exec.exec {
            workingDir = dir
            commandLine(listOf("git") + args)
            standardOutput = out
            isIgnoreExitValue = ignoreExitValue
        }
        return result.exitValue to out.toString().trim()
    }

    @TaskAction
    fun render() {
        val work = workDir.get().asFile.apply { mkdirs() }
        val pointer = File(work, "base-dir.txt").apply { delete() }
        val shaFile = File(work, "base-sha.txt").apply { delete() }
        val ref = baseRef.get()
        if (ref == "none") {
            logger.lifecycle("renderPreviewBase: katachi.preview.base=none, verifyPreview only runs the gates")
            return
        }
        val (found, base) = git("merge-base", "HEAD", ref, ignoreExitValue = true)
        if (found != 0) {
            throw GradleException(
                "renderPreviewBase: no merge base of HEAD and '$ref'. Fetch it (git fetch origin main), " +
                    "pass another with -Pkatachi.preview.base=<ref>, or skip the comparison with -Pkatachi.preview.base=none.",
            )
        }
        val head = git("rev-parse", "HEAD").second
        if (base == head && git("status", "--porcelain").second.isEmpty()) {
            logger.lifecycle("renderPreviewBase: the base is HEAD ($head) with nothing changed; nothing to compare")
            return
        }

        val pngs = File(work, "png/$base")
        if (!File(pngs, ".done").isFile) {
            renderInWorktree(base, File(work, "worktree"), pngs)
        } else {
            logger.lifecycle("renderPreviewBase: reusing the PNGs of $base")
        }
        pointer.writeText(pngs.absolutePath)
        shaFile.writeText(base)
    }

    private fun renderInWorktree(base: String, worktree: File, pngs: File) {
        logger.lifecycle("renderPreviewBase: rendering the base $base in $worktree")
        // A worktree left by an earlier run is reused (its build output makes the next render
        // incremental); one whose directory was cleaned away is pruned and added again.
        git("worktree", "prune")
        val reused = File(worktree, ".git").isFile &&
            git("checkout", "--detach", "--force", base, dir = worktree, ignoreExitValue = true).first == 0
        if (!reused) {
            worktree.deleteRecursively()
            git("worktree", "add", "--detach", "--force", worktree.absolutePath, base)
        }
        val basePlugin = File(worktree, "katachi-intellij-plugin")
        val task = if (File(basePlugin, "build.gradle.kts").readText().contains("\"renderPreview\"")) "renderPreview" else "updatePreview"
        val plugin = pluginDir.get().asFile
        exec.exec {
            workingDir = basePlugin
            val wrapper = if (System.getProperty("os.name").lowercase().startsWith("windows")) {
                listOf("cmd", "/c", "gradlew.bat")
            } else {
                listOf("./gradlew")
            }
            commandLine(
                wrapper + listOf(task, "--console=plain",
                // Shares the extracted IntelliJ Platform with this build instead of making a second one.
                "-Porg.jetbrains.intellij.platform.intellijPlatformCache=${File(plugin, ".intellijPlatform").absolutePath}"),
            )
        }
        pngs.deleteRecursively()
        pngs.mkdirs()
        File(basePlugin, "build/preview").listFiles { f -> f.isFile && f.name.endsWith(".png") }
            .orEmpty()
            .forEach { it.copyTo(File(pngs, it.name)) }
        File(pngs, ".done").writeText(base)
    }
}

val renderPreviewBase = tasks.register<RenderPreviewBase>("renderPreviewBase") {
    group = "preview"
    description = "Render the preview PNGs of the base commit (-Pkatachi.preview.base, default origin/main) in a git worktree."
    repoDir.set(layout.projectDirectory.dir(".."))
    pluginDir.set(layout.projectDirectory)
    workDir.set(layout.buildDirectory.dir("preview-base"))
    baseRef.set(providers.gradleProperty("katachi.preview.base").orElse("origin/main"))
}

registerPreviewTask(
    "verifyPreview",
    "verify",
    "Render preview PNGs and compare them with the base's (renderPreviewBase): list and report what differs."
).configure {
    dependsOn(renderPreviewBase)
    val baseDir = renderPreviewBase.flatMap { it.baseDir }
    doFirst {
        val dir = baseDir.get()
        if (dir.path.isNotEmpty()) systemProperty("katachi.preview.baseDir", dir.absolutePath)
    }
}
