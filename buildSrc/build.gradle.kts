plugins {
    `kotlin-dsl`
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(libs.kotlinGradlePlugin)

    implementation(libs.vanniktechPublishPlugin)
    implementation(libs.dokkaPlugin)
}
