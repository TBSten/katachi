plugins {
    `java-gradle-plugin`
    id("buildsrc.convention.katachi-publish")
}

group = "me.tbsten.katachi"
version = libs.versions.katachi.get()

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks.named<JavaCompile>("compileJava") {
    options.release.set(8)
    options.compilerArgs.addAll(listOf("-Xlint:all,-options", "-Werror"))
    options.encoding = "UTF-8"
}

tasks.named<JavaCompile>("compileTestJava") {
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    options.encoding = "UTF-8"
}

tasks.withType<Javadoc>().configureEach {
    val docletOptions = options
    if (docletOptions is StandardJavadocDocletOptions) {
        docletOptions.addStringOption("Xdoclint:all,-missing", "-quiet")
    }
}

gradlePlugin {
    plugins {
        register("katachi") {
            id = "me.tbsten.katachi"
            implementationClass = "me.tbsten.katachi.gradle.KatachiPlugin"
            displayName = "katachi"
            description = "Registers one task per katachi processor (katachiDocs, " +
                    "katachiTemplate, ...), each running it on the architecture definition's " +
                    "own test runtime classpath."
        }
    }
}

val testKitGradleVersionCeiling: Provider<String> =
    providers.fileContents(
        rootProject.layout.projectDirectory.file("gradle/wrapper/gradle-wrapper.properties"),
    )
        .asText
        .map { properties ->
            Regex("""gradle-([\w.-]+)-bin\.zip""").find(properties)
                ?.groupValues
                ?.get(1)
                ?: error(
                    "Could not find `distributionUrl=...gradle-<version>-bin.zip` in " +
                            "gradle/wrapper/gradle-wrapper.properties. " +
                            "katachi.testkit.gradleVersions' upper bound is derived from it and " +
                            "refuses to silently fall back to a stale version.",
                )
        }

tasks.test {
    useJUnitPlatform()

    testLogging {
        events("failed", "passed", "skipped")
    }

    systemProperty(
        "katachi.testkit.gradleVersions",
        providers.systemProperty("katachi.testkit.gradleVersions")
            .orElse(testKitGradleVersionCeiling.map { ceiling -> "8.0,$ceiling" })
            .get(),
    )

    val newerJava = 21
    val newerJavaHome = javaToolchains
        .launcherFor { languageVersion.set(JavaLanguageVersion.of(newerJava)) }
        .map { launcher -> launcher.metadata.installationPath.asFile.absolutePath }
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf(
                "-Dkatachi.testkit.newerJava=$newerJava",
                "-Dkatachi.testkit.newerJavaHome=${newerJavaHome.get()}",
            )
        },
    )
}

dependencies {
    testImplementation(platform(libs.junitBom))
    testImplementation(libs.junitJupiter)
    testImplementation(libs.junitJupiterParams)
    testRuntimeOnly(libs.junitPlatformLauncher)
}
