plugins {
    id("org.jetbrains.dokka")
}

val API_DOCS_SUMMARY = "Declare your Android/KMP project architecture in a Kotlin DSL, and get both a " +
        "test and documentation out of the same definition."

dokka {
    moduleName.set(rootProject.name)

    dokkaPublications.named("html") {
        outputDirectory.set(layout.projectDirectory.dir("docs/public/api-docs"))
    }

    pluginsConfiguration {
        registerBinding(
            buildsrc.convention.KatachiDokkaPluginParameters::class,
            buildsrc.convention.KatachiDokkaPluginParameters::class,
        )
        register<buildsrc.convention.KatachiDokkaPluginParameters>("katachi") {
            baseUrl.set(providers.gradleProperty("katachi.apiDocsBaseUrl"))
            projectSummary.set(API_DOCS_SUMMARY)
        }
    }
}

dependencies {
    dokka(project(":katachi"))
    dokka(project(":katachi-konsist"))
    dokka(project(":katachi-konture"))
    dokka(project(":katachi-json"))
    dokka(project(":katachi-yaml"))
    dokka(project(":katachi-xml"))
    dokka(project(":katachi-markdown"))
    dokka(project(":katachi-script"))
    dokka(project(":katachi-gradle-plugin"))

    dokkaHtmlPlugin(project(":tool:dokka"))
}

tasks.register("generateApiDocs") {
    group = "documentation"
    description = "Aggregates the :katachi, :katachi-konsist, :katachi-konture, :katachi-json, :katachi-yaml, :katachi-xml, :katachi-markdown and :katachi-script Dokka HTML into " +
            "docs/public/api-docs/ for the docs site's API reference page."
    dependsOn("dokkaGenerateHtml")
    finalizedBy("addApiDocsHead", "verifyApiDocs")
}

// Dokka's template has no place for them, and the pages' real URL is only known here.
tasks.register("addApiDocsHead") {
    group = "documentation"
    description = "Adds a description and a canonical link to the <head> of every page of docs/public/api-docs/."
    mustRunAfter("dokkaGenerateHtml")
    val apiDocs = layout.projectDirectory.dir("docs/public/api-docs").asFile
    val baseUrl = providers.gradleProperty("katachi.apiDocsBaseUrl")
    val summary = API_DOCS_SUMMARY
    doLast {
        buildsrc.convention.ApiDocsHead.apply(apiDocs, baseUrl.get(), summary)
    }
}

tasks.register("verifyApiDocs") {
    group = "verification"
    description = "Checks that docs/public/api-docs/ has the Featured node in its sidebar, the " +
            "Featured sections, the llms files and the Markdown pages, and that their links lead somewhere."
    mustRunAfter("dokkaGenerateHtml", "addApiDocsHead")
    val apiDocs = layout.projectDirectory.dir("docs/public/api-docs").asFile
    val modules = listOf("katachi", "katachi-konsist", "katachi-konture", "katachi-json", "katachi-yaml", "katachi-xml", "katachi-markdown", "katachi-script")
    val baseUrl = providers.gradleProperty("katachi.apiDocsBaseUrl").map { it.removeSuffix("/") + "/" }.orNull
    doLast {
        val problems = mutableListOf<String>()
        fun file(path: String): File? {
            val file = File(apiDocs, path)
            if (file.isFile) return file
            problems += "$path is missing"
            return null
        }

        fun checkLink(from: File, link: String) {
            val target = link.substringBefore('#')
            val file = when {
                baseUrl != null && target.startsWith(baseUrl) -> File(apiDocs, target.removePrefix(baseUrl))
                Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(target) -> return
                else -> File(from.parentFile, target)
            }
            if (!file.normalize().isFile) problems += "${from.relativeTo(apiDocs)} links to $link, which does not exist"
        }

        fun llmsFeaturedCount(path: String): Int {
            val text = File(apiDocs, path).takeIf { it.isFile }?.readText() ?: return 0
            return text.substringAfter("\n## Featured\n", "").substringBefore("\n## ")
                .lines().count { it.startsWith("- [") }
        }

        file("llms.txt")
        modules.forEach { module ->
            file("$module/llms.txt")
            file("$module/llms-full.txt")
        }

        val navigation = file("navigation.html")?.readText().orEmpty()
        val tocLink = Regex("""<a href="([^"]*)" class="toc--link">(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        modules.forEach { module ->
            val start = navigation.indexOf("""id="$module-nav-submenu-0"""")
            val stop = navigation.indexOf("""id="$module-nav-submenu-1"""", startIndex = start.coerceAtLeast(0))
            if (start < 0 || stop < 0) {
                problems += "navigation.html has no Featured node under $module"
                return@forEach
            }
            val links = tocLink.findAll(navigation.substring(start, stop)).map { match ->
                match.groupValues[1] to match.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
            }.toList()
            if (links.firstOrNull()?.second != "⭐️ Featured") {
                problems += "navigation.html does not have ⭐️ Featured first under $module, but ${links.firstOrNull()?.second}"
                return@forEach
            }
            val entries = links.drop(1)
            val expected = llmsFeaturedCount("$module/llms.txt")
            if (entries.isEmpty() || entries.size != expected) {
                problems += "navigation.html lists ${entries.size} featured declarations under $module, but " +
                        "$module/llms.txt lists $expected"
            }
        }
        modules.forEach { module ->
            val partLink = Regex(
                """id="$module-nav-submenu[-\d]*"[^>]*data-nesting-level="(\d+)">\s*<div class="toc--row">\s*""" +
                        """(?:<button[^>]*></button>)?\s*<a href="$module/([^/"]+)/index\.html" class="toc--link">""",
            )
            val packages = partLink.findAll(navigation).map { it.groupValues[1].toInt() to it.groupValues[2] }.toList()
            if (packages.isEmpty()) {
                problems += "navigation.html has no package node under $module"
                return@forEach
            }
            val topLevel = packages.filter { (level, _) -> level == 1 }.map { it.second }
            topLevel.forEach { parent ->
                val flat = topLevel.filter { it.startsWith("$parent.") }
                if (flat.isNotEmpty()) {
                    problems += "navigation.html lists $flat next to $parent under $module instead of inside it: " +
                            "the packages are not nested"
                }
            }
        }
        tocLink.findAll(navigation).map { it.groupValues[1] }.distinct()
            .forEach { checkLink(File(apiDocs, "navigation.html"), it) }
        val tableRow = Regex("""class="table-row""")
        val href = Regex("""<a href="([^"]*)"""")
        fun featuredSection(path: String, before: String): String? {
            val html = File(apiDocs, path).takeIf { it.isFile }?.readText() ?: return null
            val start = html.indexOf(">⭐️ Featured<")
            val stop = html.indexOf(before)
            if (start < 0 || stop < start) {
                problems += "$path has no Featured section above \"$before\""
                return null
            }
            val section = html.substring(start, stop)
            href.findAll(section).forEach { checkLink(File(apiDocs, path), it.groupValues[1]) }
            return section
        }
        featuredSection("index.html", before = "All modules:")?.let { section ->
            val rows = tableRow.findAll(section).count()
            val expected = modules.sumOf { llmsFeaturedCount("$it/llms.txt") }
            if (rows != expected) problems += "index.html lists $rows featured declarations, but the modules' llms.txt list $expected"
        }
        modules.forEach { featuredSection("$it/index.html", before = ">Packages<") }

        apiDocs.walkTopDown().filter { it.isFile && it.extension == "html" && it.name != "navigation.html" }
            .forEach { html ->
                if (!File(html.path + ".md").isFile) problems += "${html.relativeTo(apiDocs)} has no Markdown version"
                val head = html.readText().substringBefore("</head>")
                if ("<meta name=\"description\"" !in head) problems += "${html.relativeTo(apiDocs)} has no description"
                if ("rel=\"canonical\"" !in head) problems += "${html.relativeTo(apiDocs)} has no canonical link"
                if ("--root--.html" in html.readText()) {
                    problems += "${html.relativeTo(apiDocs)} links to --root--.html: a KDoc [name] of a constructor parameter " +
                            "(write [name][Type.name] or `name`)"
                }
                if (html.name == "index.html" && html.parentFile != apiDocs) {
                    listOf("llms.txt", "llms-full.txt").filterNot { File(html.parentFile, it).isFile }.forEach {
                        problems += "${html.parentFile.relativeTo(apiDocs)}/ has no $it"
                    }
                }
            }

        val markdownLink = Regex("""\]\(([^)\s]+)\)""")
        val bareItem = Regex("""^- \[[^\]]*\]\([^)\s]+\)$""", RegexOption.MULTILINE)
        var bareItems = 0
        apiDocs.walkTopDown()
            .filter { it.isFile && (it.name in setOf("llms.txt", "llms-full.txt") || it.name.endsWith(".html.md")) }
            .forEach { file ->
                val text = file.readText()
                if ("katachi-dokka-path:" in text || "<katachi-dokka-link" in text) problems += "${
                    file.relativeTo(
                        apiDocs
                    )
                } still has a link the aggregating run should have finished"
                markdownLink.findAll(text).forEach { checkLink(file, it.groupValues[1]) }
                if (file.name == "llms.txt" || file.name.endsWith(".md")) bareItems += bareItem.findAll(text).count()
            }
        if (bareItems > 0) {
            logger.warn(
                "verifyApiDocs: $bareItems list item(s) in the llms.txt files and Markdown pages have no " +
                        "summary. Add a KDoc, or an @llm line, to the declarations they link to.",
            )
        }
        apiDocs.walkTopDown().filter { it.name == "katachi-dokka-fragment.json" }.forEach {
            problems += "${it.relativeTo(apiDocs)} was left in the output"
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "docs/public/api-docs/ is not what :tool:dokka should have made of it:\n" +
                        problems.distinct().joinToString("\n") { "  - $it" } +
                        "\nRun ./gradlew :tool:dokka:check to see which part of the plugin broke.",
            )
        }
    }
}

data class SampleTemplateRun(
    val args: List<String>,
    val generatedFiles: List<String>,
)

data class SampleTemplate(
    val runs: List<SampleTemplateRun>,
    val verifyTasks: List<String>,
)

data class SampleBaseline(
    val testTask: String,
    val testClass: String,
    val heldBack: Int,
    val ledger: String = "katachi-baseline.json",
)

data class SampleBuild(
    val name: String,
    val defaultTasks: List<String>,
    val needsAndroidSdk: Boolean,
    val template: SampleTemplate? = null,
    val baseline: SampleBaseline? = null,
    val sarifReport: String? = null,
    val definitionJsonDir: String? = null,
)

val sampleBuilds = listOf(
    SampleBuild(
        "jvm",
        listOf(
            "check",
            "katachiLayout",
            "katachiRoleNames",
            "--arg",
            "prefix=Domain",
            "katachiDocs",
            "--arg",
            "mode=check",
            ":architecture-test:katachiInternalDefinitionJson",
        ),
        needsAndroidSdk = false,
        template = SampleTemplate(
            runs = listOf(
                SampleTemplateRun(
                    args = listOf("template=Domain.Service", "name=KatachiSmoke"),
                    generatedFiles = listOf("src/main/kotlin/com/example/service/KatachiSmokeService.kt"),
                ),
                SampleTemplateRun(
                    args = listOf("template=Controller", "resource=smoke"),
                    generatedFiles = listOf(
                        "src/main/kotlin/com/example/controller/smoke/SmokeController.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Api.Endpoint", "resource=setsmoke"),
                    generatedFiles = listOf(
                        "src/main/kotlin/com/example/controller/setsmoke/SetsmokeController.kt",
                        "src/main/kotlin/com/example/service/SetsmokeService.kt",
                    ),
                ),
            ),
            verifyTasks = listOf(
                ":architecture-test:test",
                "--tests",
                "com.example.ProjectArchitectureTest",
                ":compileKotlin",
            ),
        ),
        baseline = SampleBaseline(":architecture-test:test", "com.example.ProjectArchitectureTest", heldBack = 3),
        sarifReport = "architecture-test/build/reports/katachi/katachi.sarif",
        definitionJsonDir = "architecture-test/build/katachi/internalDefinitionJson",
    ),
    SampleBuild(
        "android",
        listOf(
            "check",
            "katachiLayout",
            "katachiDocs",
            "--arg",
            "mode=check",
            ":architecture-test:katachiInternalDefinitionJson",
        ),
        needsAndroidSdk = true,
        template = SampleTemplate(
            runs = listOf(
                SampleTemplateRun(
                    args = listOf("template=Component", "name=AppKatachiSmoke"),
                    generatedFiles = listOf("ui/src/main/kotlin/com/example/sample/ui/component/AppKatachiSmoke.kt"),
                ),
                SampleTemplateRun(
                    args = listOf(
                        "template=Feature.FeatureComponent",
                        "feature=home",
                        "name=HomeKatachiSmoke",
                    ),
                    generatedFiles = listOf(
                        "feature/home/src/main/kotlin/com/example/sample/feature/home/component/HomeKatachiSmoke.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf(
                        "template=Feature.FeatureComponent",
                        "feature=settings",
                        "name=SettingsKatachiSmoke",
                        "withPreview=false",
                    ),
                    generatedFiles = listOf(
                        "feature/settings/src/main/kotlin/com/example/sample/feature/settings/component/" +
                                "SettingsKatachiSmoke.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Feature.FeatureTest.home", "name=KatachiSmoke"),
                    generatedFiles = listOf(
                        "feature/home/src/test/kotlin/com/example/sample/feature/home/HomeKatachiSmokeTest.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Feature.FeatureTest.settings", "name=KatachiSmoke"),
                    generatedFiles = listOf(
                        "feature/settings/src/test/kotlin/com/example/sample/feature/settings/" +
                                "SettingsKatachiSmokeTest.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Feature.NewFeature", "feature=setsmoke"),
                    generatedFiles = listOf(
                        "feature/setsmoke/src/main/kotlin/com/example/sample/feature/setsmoke/SetsmokeRoute.kt",
                        "feature/setsmoke/src/main/kotlin/com/example/sample/feature/setsmoke/SetsmokeScreen.kt",
                        "feature/setsmoke/src/main/kotlin/com/example/sample/feature/setsmoke/SetsmokeViewModel.kt",
                        "feature/setsmoke/src/main/kotlin/com/example/sample/feature/setsmoke/component/" +
                                "SetsmokeHeader.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf(
                        "template=Data.RepositoryInterface.user,Data.RepositoryImplementation.user",
                        "name=KatachiSmoke",
                    ),
                    generatedFiles = listOf(
                        "data/src/main/kotlin/com/example/sample/data/user/UserKatachiSmokeRepository.kt",
                        "data/src/main/kotlin/com/example/sample/data/user/UserKatachiSmokeRepositoryImpl.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Testing.Fake", "repository=UserKatachiSmokeRepository"),
                    generatedFiles = listOf(
                        "testing/src/main/kotlin/com/example/sample/testing/FakeUserKatachiSmokeRepository.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Data.NewRepository", "name=SetSmoke"),
                    generatedFiles = listOf(
                        "data/src/main/kotlin/com/example/sample/data/user/UserSetSmokeRepository.kt",
                        "data/src/main/kotlin/com/example/sample/data/user/UserSetSmokeRepositoryImpl.kt",
                        "testing/src/main/kotlin/com/example/sample/testing/FakeUserSetSmokeRepository.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=RoleDefinition", "name=KatachiSmoke", "group=ui"),
                    generatedFiles = listOf(
                        "architecture-test/src/test/kotlin/com/example/sample/ui/KatachiSmokeRole.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=GroupDefinition", "name=KatachiSmoke", "dir=katachismoke"),
                    generatedFiles = listOf(
                        "architecture-test/src/test/kotlin/com/example/sample/katachismoke/KatachiSmokeGroup.kt",
                    ),
                ),
            ),
            verifyTasks = listOf(
                ":architecture-test:test",
                "--tests",
                "com.example.sample.ProjectArchitectureTest",
                ":ui:compileDebugKotlin",
                ":data:compileDebugKotlin",
                ":testing:compileDebugKotlin",
                ":feature:home:testDebugUnitTest",
                ":feature:settings:testDebugUnitTest",
            ),
        ),
        baseline = SampleBaseline(
            ":architecture-test:test",
            "com.example.sample.ProjectArchitectureTest",
            heldBack = 2
        ),
        sarifReport = "architecture-test/build/reports/katachi/katachi.sarif",
        definitionJsonDir = "architecture-test/build/katachi/internalDefinitionJson",
    ),
    SampleBuild(
        "kmp",
        listOf(
            ":architecture-test:test",
            ":app:android:testDebugUnitTest",
            ":architecture-test:katachiLayout",
            ":architecture-test:katachiDocs",
            "--arg",
            "mode=check",
            ":architecture-test:katachiInternalDefinitionJson",
        ),
        needsAndroidSdk = true,
        template = SampleTemplate(
            runs = listOf(
                SampleTemplateRun(
                    args = listOf(
                        "template=Data.RepositoryInterface,Data.RepositoryImplementation",
                        "name=KatachiSmoke",
                    ),
                    generatedFiles = listOf(
                        "data/src/commonMain/kotlin/com/example/kmp/data/user/KatachiSmokeRepository.kt",
                        "data/src/commonMain/kotlin/com/example/kmp/data/user/KatachiSmokeRepositoryImpl.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf(
                        "template=Feature.FeatureComponent",
                        "feature=home",
                        "name=HomeKatachiSmoke",
                    ),
                    generatedFiles = listOf(
                        "feature/home/src/commonMain/kotlin/com/example/kmp/feature/home/component/HomeKatachiSmoke.kt",
                    ),
                ),
                SampleTemplateRun(
                    args = listOf("template=Data.NewRepository", "name=SetSmoke"),
                    generatedFiles = listOf(
                        "data/src/commonMain/kotlin/com/example/kmp/data/user/SetSmokeRepository.kt",
                        "data/src/commonMain/kotlin/com/example/kmp/data/user/SetSmokeRepositoryImpl.kt",
                    ),
                ),
            ),
            verifyTasks = listOf(
                ":architecture-test:test",
                "--tests",
                "com.example.kmp.ProjectArchitectureTest",
                ":data:compileAndroidMain",
                ":feature:home:compileAndroidMain",
            ),
        ),
        baseline = SampleBaseline(":architecture-test:test", "com.example.kmp.ProjectArchitectureTest", heldBack = 1),
        sarifReport = "architecture-test/build/reports/katachi/katachi.sarif",
        definitionJsonDir = "architecture-test/build/katachi/internalDefinitionJson",
    ),
    SampleBuild(
        "custom-processor",
        listOf(
            "check",
            "katachiRoleFileCount",
            "katachiRoleTable",
            "--arg",
            "groups=Core,Testing",
            "--arg",
            "sortBy=Declaration",
            "katachiRoleDocCoverage",
            "katachiDocs",
            "--arg",
            "mode=check",
        ),
        needsAndroidSdk = false,
    ),
)

fun sampleTasksOf(sample: SampleBuild): List<String> =
    providers.gradleProperty("katachi.sample.${sample.name}.task")
        .orElse(providers.gradleProperty("katachi.sample.task"))
        .orNull
        ?.split(" ")
        ?.filter { it.isNotBlank() }
        ?.takeIf { it.isNotEmpty() }
        ?: sample.defaultTasks

private val gradlewCommand: List<String> =
    if (providers.systemProperty("os.name").get().lowercase().startsWith("windows")) {
        listOf("cmd", "/c", "gradlew.bat")
    } else {
        listOf("./gradlew")
    }

private val androidSdkFromEnvironment: String? =
    providers.environmentVariable("ANDROID_HOME")
        .orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
        .orNull
        ?.takeIf { it.isNotBlank() }

private val wellKnownAndroidSdkDirs: List<File> =
    providers.systemProperty("user.home").get().let { home ->
        listOf(
            File(home, "Library/Android/sdk"), // macOS / Android Studio
            File(home, "Android/Sdk"), // Linux / Android Studio
        )
    }

val checkSamples = tasks.register("checkSamples") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs every standalone sample build under sample/ through its own wrapper. " +
            "sample/android and sample/kmp need an Android SDK: set ANDROID_HOME (or ANDROID_SDK_ROOT), " +
            "or write sdk.dir into sample/<name>/local.properties."
}

val registeredSamples = mutableListOf<TaskProvider<out Task>>()
fun Task.runsAfterRootBuilds() {
    mustRunAfter(":katachi:check", ":katachi:build", ":katachi:jar", ":katachi:test")
    mustRunAfter(
        ":katachi-konsist:check",
        ":katachi-konsist:build",
        ":katachi-konsist:jar",
        ":katachi-konsist:test",
    )
    mustRunAfter(
        ":katachi-konture:check",
        ":katachi-konture:build",
        ":katachi-konture:jar",
        ":katachi-konture:test",
    )


    mustRunAfter(
        ":katachi-json:check",
        ":katachi-json:build",
        ":katachi-json:jar",
        ":katachi-json:test",
    )

    mustRunAfter(
        ":katachi-yaml:check",
        ":katachi-yaml:build",
        ":katachi-yaml:jar",
        ":katachi-yaml:test",
    )

    mustRunAfter(
        ":katachi-xml:check",
        ":katachi-xml:build",
        ":katachi-xml:jar",
        ":katachi-xml:test",
    )

    mustRunAfter(
        ":katachi-markdown:check",
        ":katachi-markdown:build",
        ":katachi-markdown:jar",
        ":katachi-markdown:test",
    )

    mustRunAfter(
        ":katachi-script:check",
        ":katachi-script:build",
        ":katachi-script:jar",
        ":katachi-script:test",
    )

    mustRunAfter(
        ":katachi-gradle-plugin:check",
        ":katachi-gradle-plugin:build",
        ":katachi-gradle-plugin:jar",
        ":katachi-gradle-plugin:test",
    )

    mustRunAfter(":architecture-test:test")
}

fun Exec.runSampleWrapper(sample: SampleBuild, sampleDir: File, tasks: List<String>) {
    workingDir = sampleDir
    commandLine(gradlewCommand + tasks + listOf("--console=plain"))

    if (sample.needsAndroidSdk &&
        androidSdkFromEnvironment == null &&
        !File(sampleDir, "local.properties").exists()
    ) {
        wellKnownAndroidSdkDirs.firstOrNull { it.isDirectory }
            ?.let { environment("ANDROID_HOME", it.absolutePath) }
    }
    runsAfterRootBuilds()
}

fun registerSampleBaselineTasks(
    sample: SampleBuild,
    baseline: SampleBaseline,
    suffix: String,
    sampleDir: File,
    sdkNote: String,
): List<TaskProvider<out Task>> {
    val sampleName = sample.name
    val ledger = File(sampleDir, baseline.ledger)
    val ledgerName = baseline.ledger
    val testSegments = baseline.testTask.removePrefix(":").split(":")
    val report = File(
        sampleDir,
        (testSegments.dropLast(1) + listOf(
            "build",
            "test-results",
            testSegments.last(),
            "TEST-${baseline.testClass}.xml"
        ))
            .joinToString("/"),
    )
    val testRun = listOf(baseline.testTask, "--tests", baseline.testClass)
    val updatedLine = "${baseline.heldBack} violation${if (baseline.heldBack == 1) "" else "s"} recorded in"
    val heldBackLine = "held back ${baseline.heldBack} violation${if (baseline.heldBack == 1) "" else "s"}."
    val stateDir = layout.buildDirectory.dir("sample-baseline").get().asFile
    val backup = File(stateDir, "$sampleName.$ledgerName")
    val probePath = "katachi-stale-probe/NotInTheProject.kt"
    val layoutCheckLine = "\"me.tbsten.katachi.check.LayoutCheck\": ["

    val heldBackTaskPredecessors = registeredSamples.toList()
    val heldBackTask = tasks.register<Exec>("checkSample${suffix}BaselineHeldBack") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Runs `${testRun.joinToString(" ")}` in sample/$sampleName and requires it to pass " +
                "while holding back ${baseline.heldBack} violation(s) with $ledgerName.$sdkNote"
        runSampleWrapper(sample, sampleDir, testRun)
        mustRunAfter(heldBackTaskPredecessors)
        doFirst { report.delete() }
        doLast {
            val text = report.takeIf { it.isFile }?.readText()
                ?: throw GradleException("The test left no report at ${report.path}.")
            if (heldBackLine !in text) {
                throw GradleException(
                    "sample/$sampleName passed, but its report at ${report.path} does not say " +
                            "\"$heldBackLine\". Either the definition " +
                            "no longer reads $ledgerName, or the violations left in on purpose changed: " +
                            "keep heldBack in the root build.gradle.kts in step with the ledger.",
                )
            }
        }
    }
    registeredSamples += heldBackTask

    val upToDateTaskPredecessors = registeredSamples.toList()
    val upToDateTask = tasks.register<Exec>("checkSample${suffix}BaselineUpToDate") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Runs `${testRun.joinToString(" ")} -Dkatachi.baseline.update=true` in " +
                "sample/$sampleName without the CI variable, and requires $ledgerName to come out " +
                "exactly as it was.$sdkNote"
        runSampleWrapper(sample, sampleDir, testRun + "-Dkatachi.baseline.update=true")
        environment.remove("CI")
        mustRunAfter(upToDateTaskPredecessors)
        val before = File(stateDir, "$sampleName.before.$ledgerName")
        doFirst {
            val committed = ledger.takeIf { it.isFile }
                ?: throw GradleException("sample/$sampleName has no ${ledger.path} to compare the update with.")
            before.parentFile.mkdirs()
            committed.copyTo(before, overwrite = true)
            report.delete()
        }
        doLast {
            val expected = before.readText()
            val actual = ledger.readText()
            before.delete()
            if (updatedLine !in report.takeIf { it.isFile }?.readText().orEmpty()) {
                throw GradleException(
                    "sample/$sampleName passed, but its report at ${report.path} does not say " +
                            "\"$updatedLine\": -Dkatachi.baseline.update=true did not reach the test.",
                )
            }
            if (actual != expected) {
                val removed = expected.lines() - actual.lines().toSet()
                val added = actual.lines() - expected.lines().toSet()
                throw GradleException(
                    "Updating the baseline of sample/$sampleName changed ${ledger.path}, so the " +
                            "committed ledger does not match the project (or the update is not " +
                            "deterministic):\n" +
                            (removed.map { "  - $it" } + added.map { "  + $it" }).joinToString("\n") +
                            "\nThe updated ledger was left in place: review it with git diff, and " +
                            "commit it or fix the violation instead.",
                )
            }
        }
    }
    registeredSamples += upToDateTask

    val restoreTask = tasks.register("restoreSample${suffix}Baseline") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Puts back the $ledgerName of sample/$sampleName that " +
                "checkSample${suffix}BaselineStale added an entry to, and nothing else."
        onlyIf("checkSample${suffix}BaselineStale changed the ledger") { backup.isFile }
        doLast {
            backup.copyTo(ledger, overwrite = true)
            backup.delete()
        }
    }

    val staleTaskPredecessors = registeredSamples.toList()
    val staleTask = tasks.register<Exec>("checkSample${suffix}BaselineStale") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Adds an entry for a file sample/$sampleName does not have to its $ledgerName, " +
                "requires `${testRun.joinToString(" ")}` to fail with [StaleBaselineEntry] about it, " +
                "and puts the ledger back.$sdkNote"
        runSampleWrapper(sample, sampleDir, testRun)
        isIgnoreExitValue = true
        mustRunAfter(staleTaskPredecessors)
        finalizedBy(restoreTask)
        doFirst {
            if (backup.exists()) {
                throw GradleException(
                    "${backup.path} is left over from an interrupted run, so ${ledger.path} may " +
                            "still hold the probe entry. Copy it back over the ledger by hand, " +
                            "delete it, and run again.",
                )
            }
            val original = ledger.readText()
            val lines = original.lines()
            val at = lines.indexOfFirst { it.trim() == layoutCheckLine }
            if (at < 0) {
                throw GradleException("${ledger.path} has no line $layoutCheckLine to add the probe entry after.")
            }
            backup.parentFile.mkdirs()
            ledger.copyTo(backup, overwrite = true)
            val probe = "      {\"rule\": \"UnexpectedFile\", \"path\": \"$probePath\"},"
            ledger.writeText((lines.take(at + 1) + probe + lines.drop(at + 1)).joinToString("\n"))
            report.delete()
        }
        doLast {
            val exitValue = (this as Exec).executionResult.get().exitValue
            val text = report.takeIf { it.isFile }?.readText().orEmpty()
            if (exitValue == 0 || "[StaleBaselineEntry]" !in text || probePath !in text) {
                throw GradleException(
                    "sample/$sampleName was expected to fail with [StaleBaselineEntry] about " +
                            "$probePath, an entry for a file it does not have, but " +
                            (if (exitValue == 0) "the test passed." else "its report at ${report.path} does not say so."),
                )
            }
        }
    }
    restoreTask.configure { mustRunAfter(staleTask) }
    registeredSamples += listOf(staleTask, restoreTask)

    return listOf(heldBackTask, upToDateTask, staleTask)
}

sampleBuilds.forEach { sample ->
    val suffix = sample.name.split("-").joinToString("") { part ->
        part.replaceFirstChar { it.uppercaseChar() }
    }
    val sampleTasks = sampleTasksOf(sample)
    val sampleDir = layout.projectDirectory.dir("sample/${sample.name}").asFile
    val predecessors = registeredSamples.toList()
    val sdkNote = if (sample.needsAndroidSdk) {
        " Needs an Android SDK: set ANDROID_HOME (or ANDROID_SDK_ROOT)," +
                " or write sdk.dir into sample/${sample.name}/local.properties."
    } else {
        ""
    }
    val template = sample.template
    val sampleName = sample.name

    val buildTaskName = if (template == null) "checkSample$suffix" else "checkSample${suffix}Build"
    val sarifReport = sample.sarifReport?.let { File(sampleDir, it) }
    val definitionJsonDir = sample.definitionJsonDir?.let { File(sampleDir, it) }
    val buildTask = tasks.register<Exec>(buildTaskName) {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Runs `${sampleTasks.joinToString(" ")}` in the standalone sample build " +
                "sample/${sample.name}." +
                (if (sarifReport == null) "" else " Requires it to leave a SARIF 2.1.0 report at ${sample.sarifReport}.") +
                (if (definitionJsonDir == null) "" else " Requires it to leave definition.json and an empty " +
                        "definition-errors.json in ${sample.definitionJsonDir}.") +
                sdkNote
        runSampleWrapper(sample, sampleDir, sampleTasks)
        mustRunAfter(predecessors)
        if (definitionJsonDir != null) {
            // Deleted first, so files an earlier run left behind cannot pass for this one.
            doFirst { definitionJsonDir.deleteRecursively() }
            doLast {
                val definition = File(definitionJsonDir, "definition.json")
                val errors = File(definitionJsonDir, "definition-errors.json")
                if (!definition.isFile || !errors.isFile) {
                    throw GradleException(
                        "sample/$sampleName passed, but katachiInternalDefinitionJson left no " +
                                "${definition.name} and ${errors.name} in ${definitionJsonDir.path}. " +
                                "Either the task is gone from the sample's default tasks in the root " +
                                "build.gradle.kts, or the Gradle plugin no longer registers it.",
                    )
                }
                // The shape katachi writes: two-space indentation, one key per line, an empty array as `[]`.
                if (errors.readLines().none { it.trim() == "\"errors\": []" }) {
                    throw GradleException(
                        "sample/$sampleName passed, but ${errors.path} reports mistakes in its " +
                                "definition (or is not the file katachi writes):\n${errors.readText()}" +
                                "\nThe IDE plugin would show them: fix the definition.",
                    )
                }
            }
        }
        if (sarifReport != null) {
            // Deleted first, so a file an earlier run left behind cannot pass for this one.
            doFirst { sarifReport.delete() }
            doLast {
                val text = sarifReport.takeIf { it.isFile }?.readText()
                    ?: throw GradleException(
                        "sample/$sampleName passed, but left no SARIF report at ${sarifReport.path}. " +
                                "Either `report { sarif = true }` is gone from its architecture-test/build.gradle.kts, " +
                                "or the Gradle plugin no longer hands -Dkatachi.report.sarif to the test JVM.",
                    )
                val missing =
                    listOf("\"version\": \"2.1.0\"", "\"results\": [", "\"%SRCROOT%\"").filterNot { it in text }
                val errors =
                    text.lines().count { it.trim() == "\"level\": \"error\"," || it.trim() == "\"level\": \"error\"" }
                if (missing.isNotEmpty() || errors > 0) {
                    throw GradleException(
                        "sample/$sampleName passed and wrote ${sarifReport.path}, but the file is not the SARIF " +
                                "katachi is expected to write:" +
                                missing.joinToString("") { "\n  missing $it" } +
                                (if (errors == 0) "" else "\n  $errors result(s) at level \"error\" in a run that passed " +
                                        "(a violation the baseline held back must not be written)") +
                                "\nRead the file, and fix katachi's SARIF output or this check.",
                    )
                }
            }
        }
    }
    registeredSamples += buildTask

    if (template == null) {
        checkSamples.configure { dependsOn(buildTask) }
        return@forEach
    }

    val generatedFiles = template.runs.flatMap { run -> run.generatedFiles.map { File(sampleDir, it) } }
    val marker = layout.buildDirectory.file("sample-template/${sample.name}.generated").get().asFile
    val createdDirectories = layout.buildDirectory.file("sample-template/${sample.name}.created-directories")
        .get().asFile

    val deleteTask = tasks.register<Delete>("deleteSample${suffix}Template") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Deletes the files generateSample${suffix}Template wrote into " +
                "sample/${sample.name}, and the directories it created for them once they are empty."
        onlyIf("generateSample${suffix}Template started generating") { marker.isFile }
        delete(generatedFiles + marker)
        doLast {
            if (createdDirectories.isFile) {
                createdDirectories.readLines().filter { it.isNotBlank() }.map(::File)
                    .sortedByDescending { it.path.length }
                    .forEach { if (it.isDirectory && it.list().isNullOrEmpty()) it.delete() }
                createdDirectories.delete()
            }
        }
    }

    val prepareTask = tasks.register("prepareSample${suffix}Template") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Refuses to start generateSample${suffix}Template when any file it would " +
                "write is already in sample/${sample.name}, and marks the start for the clean-up."
        mustRunAfter(buildTask)
        finalizedBy(deleteTask)
        doFirst {
            marker.delete()
            val leftovers = generatedFiles.filter { it.exists() }
            if (leftovers.isNotEmpty()) {
                throw GradleException(
                    "The template run would write over files that are already there, and the " +
                            "clean-up after it would then delete them:\n" +
                            leftovers.joinToString("\n") { "  ${it.path}" } +
                            "\nIf they are left over from an earlier interrupted run, delete them " +
                            "by hand and run again.",
                )
            }
            marker.parentFile.mkdirs()
            marker.writeText(generatedFiles.joinToString("\n", postfix = "\n") { it.path })
            val missingDirectories = generatedFiles
                .flatMap { file -> generateSequence(file.parentFile) { it.parentFile }.takeWhile { it != sampleDir } }
                .distinct()
                .filterNot { it.exists() }
            createdDirectories.writeText(missingDirectories.joinToString("") { "${it.path}\n" })
        }
    }

    val runTasks = template.runs.mapIndexed { index, run ->
        val generateArgs = listOf(":architecture-test:katachiTemplate") +
                run.args.flatMap { listOf("--arg", it) }
        tasks.register<Exec>("generateSample${suffix}Template${index + 1}") {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Runs `${generateArgs.joinToString(" ")}` in sample/${sample.name}. " +
                    "deleteSample${suffix}Template always follows it.$sdkNote"
            runSampleWrapper(sample, sampleDir, generateArgs)
            dependsOn(prepareTask)
            finalizedBy(deleteTask)
        }
    }
    runTasks.zipWithNext { previous, next -> next.configure { mustRunAfter(previous) } }

    val generateTask = tasks.register("generateSample${suffix}Template") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Runs every template of sample/${sample.name} in turn " +
                "(${runTasks.joinToString(", ") { it.name }}). " +
                "deleteSample${suffix}Template always follows it."
        dependsOn(runTasks)
    }

    val checkTemplateTask = tasks.register<Exec>("checkSample${suffix}Template") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Runs `${template.verifyTasks.joinToString(" ")}` in sample/${sample.name} " +
                "while the files generateSample${suffix}Template wrote are still there.$sdkNote"
        runSampleWrapper(sample, sampleDir, template.verifyTasks)
        dependsOn(generateTask)
        doFirst {
            val missing = generatedFiles.filterNot { it.isFile }
            if (missing.isNotEmpty()) {
                throw GradleException(
                    "The template run did not write these files, so the list in the root " +
                            "build.gradle.kts no longer matches the template of sample/$sampleName:\n" +
                            missing.joinToString("\n") { "  ${it.path}" } +
                            "\nFix the list, or the clean-up will leave generated files behind.",
                )
            }
        }
    }
    deleteTask.configure { mustRunAfter(runTasks, checkTemplateTask) }
    registeredSamples += listOf(prepareTask) + runTasks + listOf(generateTask, checkTemplateTask, deleteTask)

    val baselineTasks = sample.baseline?.let { registerSampleBaselineTasks(sample, it, suffix, sampleDir, sdkNote) }
        .orEmpty()

    val task = tasks.register("checkSample$suffix") {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        description = "Runs checkSample${suffix}Build, then generates the files of its templates " +
                "in sample/${sample.name}, checks the sample with them in place and deletes them" +
                (if (baselineTasks.isEmpty()) "." else ", then checks its baseline.")
        dependsOn(listOf(buildTask, checkTemplateTask) + baselineTasks)
    }
    checkSamples.configure { dependsOn(task) }
}

tasks.register<Exec>("checkIdePlugin") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs `buildPlugin test verifyPreview` in the standalone build katachi-intellij-plugin " +
            "(`test` runs `uiTest` too). Needs a JDK 21 for its toolchain; verifyPreview renders the merge base " +
            "with origin/main in a git worktree to compare with."
    workingDir = layout.projectDirectory.dir("katachi-intellij-plugin").asFile
    commandLine(gradlewCommand + listOf("buildPlugin", "test", "verifyPreview", "--console=plain"))
}
