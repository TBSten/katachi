plugins {
    id("buildsrc.convention.kotlin-jvm")
    id("buildsrc.convention.warnings-as-errors")
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "me.tbsten.katachi.ExperimentalKatachiApi",
            // 利用者と同等の API のみを利用してサンプルとして有用にするために internal な実装の利用は許可しない
            // "me.tbsten.katachi.InternalKatachiApi",
        )
    }
}

tasks.test {
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }

    systemProperty(
        "katachi.snapshot.update",
        providers.systemProperty("katachi.snapshot.update").getOrElse("false"),
    )

    val sarifFile = layout.buildDirectory.file("reports/katachi/katachi.sarif")
    systemProperty("katachi.report.sarif", sarifFile.get().asFile.absolutePath)
    systemProperty(
        "katachi.report.sourceRoots",
        kotlin.sourceSets["test"].kotlin.srcDirs.joinToString(File.pathSeparator) { it.absolutePath },
    )
    outputs.file(sarifFile)
    doFirst {
        val report = sarifFile.get().asFile
        report.delete()
        report.parentFile?.listFiles { _, name -> Regex("katachi-\\d+\\.sarif").matches(name) }?.forEach { it.delete() }
    }
}

dependencies {
    testImplementation(project(":katachi"))
    testImplementation(project(":katachi-konsist"))
    testImplementation(libs.kotestRunnerJunit5)
    testImplementation(libs.kotestAssertionsCore)
    testImplementation(libs.kotlinxSerializationJson)
}

abstract class KatachiDiffTask : JavaExec() {
    @get:Input
    @get:Option(
        option = "arg",
        description = "Argument of DiffReport.Args as key=value, e.g. before=origin/main. Repeatable."
    )
    abstract val processorArgs: ListProperty<String>
}

tasks.register<KatachiDiffTask>("katachiDiff") {
    group = "katachi"
    description = "Runs katachi's DiffReport on this repository's own definition. Pass arguments with --arg key=value."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "me.tbsten.katachi.processor.internal.MainKt"
    workingDir = projectDir
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "--entry-point=me.tbsten.katachi.test.architecture.ProjectArchitectureEntryPoint",
                "--processor=diff",
            ) + processorArgs.get().map { "--arg=$it" }
        },
    )
    outputs.upToDateWhen { false }
}

tasks.register<KatachiDiffTask>("katachiAutoMerge") {
    group = "katachi"
    description =
        "Reads the diff report's JSON (run katachiDiff first) and writes whether the pull request needs a review. " +
            "Pass arguments with --arg key=value (diffJson, output, allow)."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "me.tbsten.katachi.processor.internal.MainKt"
    workingDir = projectDir
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "--entry-point=me.tbsten.katachi.test.architecture.ProjectArchitectureEntryPoint",
                "--processor=autoMerge",
            ) + processorArgs.get().map { "--arg=$it" }
        },
    )
    outputs.upToDateWhen { false }
}

tasks.register<JavaExec>("katachiInternalDefinitionJson") {
    description =
        "Internal: writes this repository's own definition as JSON for `katachi lint`. Not meant to be run by hand."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "me.tbsten.katachi.processor.internal.MainKt"
    workingDir = projectDir
    args(
        "--entry-point=me.tbsten.katachi.test.architecture.ProjectArchitectureEntryPoint",
        "--processor=internalDefinitionJson",
        "--definition-errors=build/katachi/internalDefinitionJson/definition-errors.json",
        "--arg=output=build/katachi/internalDefinitionJson/definition.json",
    )
    outputs.upToDateWhen { false }
}
