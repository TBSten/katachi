package me.tbsten.katachi.script.internal

import kotlin.io.path.exists
import kotlin.io.path.isDirectory

private val PACKAGE_NAME = Regex("^[a-z][a-zA-Z0-9_]*(\\.[a-z][a-zA-Z0-9_]*)*$")

// A hard keyword cannot be written as a package segment, and the generated files do not escape them.
private val KOTLIN_HARD_KEYWORDS = setOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is", "null",
    "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "typeof", "val", "var", "when", "while",
)

/**
 * `scaffold --package <pkg> ...`: creates the verification module (build.gradle.kts, ProjectArchitecture.kt,
 * the test) and wires it into settings, the root build file and the catalog. Runs in the Gradle
 * root. The kit's `cmd_scaffold`.
 */
internal fun ScriptContext.runScaffold(args: List<String>): Int {
    val parsed = parseArgs(commandSpec("scaffold"), args)
    parsed.positionals.firstOrNull()?.let { dieUsage(Messages.Scaffold.unknownOption(it)) }
    val pkg = parsed.value("--package") ?: dieUsage(Messages.Scaffold.packageRequiredExamplePackage)
    if (!PACKAGE_NAME.matches(pkg)) dieUsage(Messages.Scaffold.packageNotValidPackage(pkg))
    pkg.split('.').firstOrNull { it in KOTLIN_HARD_KEYWORDS }?.let { dieUsage(Messages.Scaffold.packageHasKotlinKeyword(pkg, it)) }
    val konsist = !parsed.has("--no-konsist")
    val depsArg = parsed.value("--deps")

    val root = cwd
    val settings = requireGradleRoot(root)
    val rootBuild = rootBuildFile(root, settings)

    val module = resolveModuleDir(parsed.value("--module-dir"))
    if (module.source == ModuleDirSource.ARG && module.recorded.isNotEmpty() && module.recorded != module.dir) {
        note(Messages.Scaffold.moduleDirDiffersWhat(module.dir, module.recorded))
    }
    val srcDir = "${module.dir}/src/test/kotlin/${pkg.replace('.', '/')}/test/architecture"
    firstNonDirectory(root, srcDir)?.let { die(Messages.Scaffold.moduleDirBlockedByFile(fileUri(it), fileUri(module.dir))) }
    listOf("${module.dir}/build.gradle.kts", "${module.dir}/.gitignore", "$srcDir/ProjectArchitecture.kt", "$srcDir/ProjectArchitectureTest.kt")
        .firstOrNull { root.resolve(it).isDirectory() }
        ?.let { die(Messages.Scaffold.fileBlockedByDirectory(fileUri(it), fileUri(module.dir))) }
    checkGradleJdk(root)
    val toolchain = detectJvmToolchain(root, module.dir)

    val katachi = resolveKatachiVersion(parsed.value("--katachi")?.removePrefix("v") ?: "")
    val mavenLocal = mavenLocalEnabled()
    val kotlin = resolveKotlinVersion(root, parsed.value("--kotlin"))

    if (root.resolve(module.dir).exists() && !parsed.has("--force")) {
        die(Messages.Scaffold.alreadyExistsAddForce(fileUri(module.dir)))
    }

    val placement = kotlinPluginPlacement(root, root.resolve(rootBuild.name), module.dir)
    val testFramework = resolveTestFramework(root, module.dir, parsed.value("--test-framework"))
    val deps = resolveDependencyStyle(root, settings, depsArg, katachi.version, konsist, testFramework.name)

    // Already included? Matches both "architecture-test" and ":architecture-test".
    val includePattern = Regex(
        "^\\s*include[\\s(]+[^)]*[\"']:?${Regex.escape(module.gradlePath.removePrefix(":"))}[\"']",
    )
    val setup = ScaffoldSetup(
        pkg = pkg,
        root = root,
        settings = settings,
        rootBuild = rootBuild,
        module = module,
        srcDir = srcDir,
        toolchain = toolchain,
        katachi = katachi,
        kotlin = kotlin,
        mavenLocal = mavenLocal,
        konsist = konsist,
        testFramework = testFramework,
        deps = deps,
        placement = placement,
        kotlinPlugin = kotlinPluginLine(root, placement, kotlin.version, deps.catalog),
        kotestVersion = if (testFramework.name == "kotest") kotestVersionLiteral(root) else KOTEST_VERSION,
        settingsNeedsInclude = root.resolve(settings.name).editLines().map(::stripLineCommentNaive).none { includePattern.containsMatchIn(it) },
        // katachi's Gradle plugin is on Maven Central; pluginManagement needs mavenCentral() to resolve it.
        pluginReposMissing = pluginRepositoriesMissing(root, settings, mavenLocal),
        // Without it, a project that ignores only the root's /build sees the module's build/ as Unexpected files on the first test.
        buildDirIgnored = pathIsIgnored(root, "${module.dir}/build"),
    )

    printScaffoldPlan(setup)
    if (parsed.has("--dry-run")) {
        say("")
        say(Messages.ScaffoldPlan.nothingWrittenDryRun)
        return 0
    }
    writeScaffold(setup)
    return 0
}
