plugins {
    id("buildsrc.convention.kotlin-jvm")
}

kotlin {
    explicitApi()

    compilerOptions {
        optIn.add("org.jetbrains.kotlin.analysis.api.KaExperimentalApi")
        optIn.add("me.tbsten.katachi.InternalKatachiApi")
    }
}

dependencies {
    // Compile only: at run time these classes come from the class loader that loaded the engine, never from the engine's own classpath.
    compileOnly(project(":katachi-kotlin"))
    implementation(libs.kotlinAnalysisApi)
}
