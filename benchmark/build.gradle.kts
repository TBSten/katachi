plugins {
    id("buildsrc.convention.kotlin-jvm")
    alias(libs.plugins.jmh)
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "me.tbsten.katachi.ExperimentalKatachiApi",
            "me.tbsten.katachi.InternalKatachiApi",
        )
    }
}

dependencies {
    jmhImplementation(project(":katachi"))
    jmhImplementation(project(":katachi-konsist"))
    jmhImplementation(project(":katachi-konture"))
    jmhImplementation(project(":katachi-json"))
    jmhImplementation(project(":katachi-yaml"))
    jmhImplementation(project(":katachi-xml"))
    jmhImplementation(project(":katachi-markdown"))
    jmhImplementation(testFixtures(project(":katachi")))
}

val realProject: SourceSet = sourceSets.create("realProject")

dependencies {
    "realProjectImplementation"(project(":katachi"))
    "realProjectImplementation"(project(":katachi-konsist"))
}

// ./gradlew :benchmark:measureRealProject \
//     -PrealProject.name=nowinandroid -PrealProject.dir=/path/to/nowinandroid
val measureRealProject = tasks.register<JavaExec>("measureRealProject") {
    group = "benchmark"
    description = "Measures validate() on a real project checked out at -PrealProject.dir."
    classpath = realProject.runtimeClasspath
    mainClass = "me.tbsten.katachi.benchmark.realproject.RealProjectMainKt"
    maxHeapSize = "2g"
    val name = providers.gradleProperty("realProject.name").getOrElse("nowinandroid")
    val output = providers.gradleProperty("realProject.output")
        .getOrElse(layout.buildDirectory.file("results/real-project/$name.json").get().asFile.path)
    args(
        listOfNotNull(
            "--name=$name",
            providers.gradleProperty("realProject.dir").orNull?.let { "--dir=$it" },
            "--output=$output",
            providers.gradleProperty("realProject.warmups").orNull?.let { "--warmups=$it" },
            providers.gradleProperty("realProject.iterations").orNull?.let { "--iterations=$it" },
        ),
    )
}

val quick = providers.gradleProperty("jmh.quick").map { it.toBoolean() }.getOrElse(false)
val includesPattern = providers.gradleProperty("jmh.includes").orNull

jmh {
    jmhVersion = libs.versions.jmh
    profilers.add("gc")
    resultFormat = "JSON"
    resultsFile = layout.buildDirectory.file("results/jmh/results.json")
    failOnError = true
    if (quick) {
        fork = 1
        warmupIterations = 1
        iterations = 1
        warmup = "1s"
        timeOnIteration = "1s"
    }
    if (includesPattern != null) {
        includes.add(includesPattern)
    }
}
