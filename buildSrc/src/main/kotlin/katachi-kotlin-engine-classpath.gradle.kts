// Hands `:katachi-kotlin-engine` to the JVMs this module starts as a system property rather than as a dependency:
// its jars carry the same `org.jetbrains.kotlin.*` classes as the compiler Konsist brings, so they stay off every
// classpath of the module and `:katachi-kotlin` loads them in a class loader of their own.
package buildsrc.convention

val kotlinEngine = configurations.dependencyScope("kotlinEngine")

val kotlinEngineClasspath = configurations.resolvable("kotlinEngineClasspath") {
    extendsFrom(kotlinEngine.get())
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
    }
}

dependencies {
    kotlinEngine.name(project(":katachi-kotlin-engine"))
}

class KotlinEngineClasspath(@get:Classpath val files: FileCollection) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-Dkatachi.kotlin.engine.classpath=${files.asPath}")
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(KotlinEngineClasspath(kotlinEngineClasspath.get()))
}

tasks.withType<JavaExec>().configureEach {
    jvmArgumentProviders.add(KotlinEngineClasspath(kotlinEngineClasspath.get()))
}
