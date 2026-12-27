package me.tbsten.katachi.script.internal

import kotlin.io.path.createDirectories
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** What `scaffold` wrote, and the edits it left for the user to make by hand (null when it made them). */
private class ScaffoldWritten(
    val architectureKept: Boolean,
    val gitignoreWritten: Boolean,
    val rootPluginManual: String?,
    val settingsIncludeManual: String?,
    val settingsManual: String?,
    val dependencyMavenLocal: DependencyMavenLocal?,
)

/** Writes the module's files and the edits to the catalog, settings and the root build file, then reports them. */
internal fun ScriptContext.writeScaffold(s: ScaffoldSetup) {
    val src = s.root.resolve(s.srcDir)
    src.createDirectories()
    // The catalog first: the accessors build.gradle.kts uses come from what is added here.
    if (s.deps.catalog) writeCatalogEntries(s.root, s.deps.plan)
    writeModuleBuild(
        s.root.resolve(s.module.dir).resolve("build.gradle.kts"),
        ModuleBuild(
            s.katachi.version, s.konsist, s.kotlin.contextFlag, s.pkg, s.kotlinPlugin, s.toolchain.n,
            s.deps.catalog, s.testFramework.name, s.kotestVersion, s.deps.plan,
        ),
    )
    // **Never overwritten, not even with --force**: it holds the architecture { } people and agents wrote.
    val architectureKt = src.resolve("ProjectArchitecture.kt")
    val architectureKept = architectureKt.isRegularFile() && architectureKt.fileSize() > 0
    if (architectureKept) {
        note(Messages.ScaffoldPlan.keptAlreadyThere(fileUri(architectureKt)))
    } else {
        architectureKt.writeText("package ${s.pkg}.test.architecture\n\nimport me.tbsten.katachi.dsl.architecture\n\nval projectArchitecture = architecture {\n}\n")
    }
    writeTestKt(src.resolve("ProjectArchitectureTest.kt"), s.pkg, s.konsist, s.testFramework.name, s.testFramework.kotestStyle)
    val written = ScaffoldWritten(
        architectureKept = architectureKept,
        gitignoreWritten = !s.buildDirIgnored && addBuildToGitignore(s.root.resolve(s.module.dir).resolve(".gitignore")),
        rootPluginManual = if (s.rootNeedsPlugin) addRootPlugin(s.root, s.rootBuild, s.kotlin.version) else null,
        settingsIncludeManual = if (s.settingsNeedsInclude) addSettingsInclude(s.root, s.settings, s.module.gradlePath) else null,
        settingsManual = if (s.settingsNeedsPluginRepos) addPluginRepositories(s.root, s.settings, s.pluginReposMissing) else null,
        dependencyMavenLocal = if (s.mavenLocal) addDependencyMavenLocal(s.root, s.settings) else null,
    )
    reportCreated(s, written)
    reportManualEdits(s, written)
    say("")
    say(Messages.ScaffoldGradleEdits.nextTestArchitectureEmpty(s.module.gradlePath))
}

private fun ScriptContext.reportCreated(s: ScaffoldSetup, w: ScaffoldWritten) {
    val src = s.root.resolve(s.srcDir)
    say("")
    say(Messages.ScaffoldPlan.created)
    val rootBuildUri = fileUri(s.rootBuild.name)
    val settingsUri = fileUri(s.settings.name)
    say(fileUri("${s.module.dir}/build.gradle.kts"))
    if (!w.architectureKept) say(fileUri(src.resolve("ProjectArchitecture.kt")))
    say(fileUri(src.resolve("ProjectArchitectureTest.kt")))
    if (w.gitignoreWritten) say(Messages.ScaffoldGradleEdits.addedBuild(fileUri("${s.module.dir}/.gitignore")))
    if (s.deps.catalog) {
        if (s.deps.plan.added) {
            say(Messages.ScaffoldGradleEdits.appendedFollowing(fileUri(CATALOG_FILE)))
            s.deps.plan.additions().forEach { out("    $it") }
        } else {
            say(Messages.ScaffoldGradleEdits.nothingAppendedEveryEntry(fileUri(CATALOG_FILE)))
        }
    }
    if (s.rootNeedsPlugin && w.rootPluginManual == null) say(Messages.ScaffoldGradleEdits.addedKotlinJvmPlugin(rootBuildUri))
    if (s.settingsNeedsInclude && w.settingsIncludeManual == null) say(Messages.ScaffoldGradleEdits.addedInclude(settingsUri))
    if (s.settingsNeedsPluginRepos && w.settingsManual == null) {
        say(Messages.ScaffoldGradleEdits.addedRepositoriesPluginmanagement(settingsUri, s.missingReposText))
    }
    if (w.dependencyMavenLocal == DependencyMavenLocal.ADDED) {
        say(Messages.ScaffoldGradleEdits.addedMavenlocalRepositoriesDependencyresolutionmanagement(settingsUri))
    }
    say("========================================================")
}

/** The edits `scaffold` could not make itself, with the lines to add by hand. */
private fun ScriptContext.reportManualEdits(s: ScaffoldSetup, w: ScaffoldWritten) {
    val rootBuildUri = fileUri(s.rootBuild.name)
    val settingsUri = fileUri(s.settings.name)
    val fails = Messages.ScaffoldGradleEdits.testFailsUntilAdded(s.module.gradlePath)
    w.settingsManual?.let {
        warn(Messages.ScaffoldGradleEdits.couldNotReadShape(settingsUri))
        sayManualLines(Messages.ScaffoldGradleEdits.addFollowingPluginmanagementRepositories(settingsUri), it)
        say(Messages.ScaffoldGradleEdits.katachiSGradlePlugin(fails))
    }
    w.settingsIncludeManual?.let {
        warn(Messages.ScaffoldGradleEdits.couldNotFindWhere(settingsUri))
        sayManualLines(Messages.ScaffoldGradleEdits.addFollowingLineAfter(settingsUri), it)
        say(fails)
    }
    if (w.dependencyMavenLocal == DependencyMavenLocal.MANUAL) {
        warn(Messages.ScaffoldGradleEdits.hasNoDependencyresolutionmanagementRepositories(settingsUri))
        say(Messages.ScaffoldGradleEdits.addMavenlocalHandRepositories(s.module.gradlePath))
    }
    if (noRepositoriesForDependencies(s)) {
        warn(Messages.ScaffoldGradleEdits.noRepositoriesForDependencies(s.module.gradlePath, "${s.module.dir}/build.gradle.kts"))
    }
    w.rootPluginManual?.let {
        warn(Messages.ScaffoldGradleEdits.hasBuildscriptBlockNot(rootBuildUri))
        sayManualLines(Messages.ScaffoldGradleEdits.addFollowingLineInside(rootBuildUri), it)
        say(fails)
    }
}

/** [heading], then [lines] between blank lines, then a blank line for what follows. */
private fun ScriptContext.sayManualLines(heading: Msg, lines: String) {
    say("")
    say(heading)
    say("")
    say(lines)
    say("")
}

/**
 * True when nothing says where `architecture-test` resolves dependencies from: the settings file has no
 * dependencyResolutionManagement { } and the module's own build file has no repositories { }. The first
 * `./gradlew :architecture-test:test` then stops with "no repositories are defined".
 */
private fun ScriptContext.noRepositoriesForDependencies(s: ScaffoldSetup): Boolean {
    val settingsText = runCatching { s.root.resolve(s.settings.name).readText() }.getOrDefault("")
    if (Regex("dependencyResolutionManagement").containsMatchIn(settingsText)) return false
    val moduleText = runCatching { s.root.resolve(s.module.dir).resolve("build.gradle.kts").readText() }.getOrDefault("")
    return !Regex("(?m)^\\s*repositories\\s*\\{").containsMatchIn(moduleText)
}
