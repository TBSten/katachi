package me.tbsten.katachi.script.internal

import kotlin.io.path.isRegularFile

private fun yesNo(b: Boolean): String = if (b) "yes" else "no"

/** "What will be created": the plan `scaffold` prints before writing, and the warnings about what stays as it is. */
internal fun ScriptContext.printScaffoldPlan(s: ScaffoldSetup) {
    say(Messages.Scaffold.whatWillCreated)
    note(Messages.ScaffoldPlan.packageName(s.pkg))
    when (s.katachi.source) {
        VersionSource.CLI -> note(Messages.ScaffoldPlan.versionKatachiCommand(s.katachi.version))
        VersionSource.LATEST -> note(Messages.ScaffoldPlan.latestReleaseGithub(s.katachi.version))
        VersionSource.EXPLICIT -> note(Messages.ScaffoldPlan.versionGiven(s.katachi.version))
    }
    note("Kotlin:       ${s.kotlin.version}")
    note("JVM toolchain: ${pick(s.toolchain.source)}")
    note("konsist:      ${yesNo(s.konsist)}")
    val tf = s.testFramework
    if (tf.name == "kotest") {
        note(Messages.ScaffoldPlan.testFrameworkKotest(kotestSpecClass(tf.kotestStyle), tf.requested.source))
    } else {
        note(Messages.ScaffoldPlan.testFramework(tf.name, tf.requested.source))
    }
    printDependencyPlan(s.deps)
    val module = s.module
    when (module.source) {
        ModuleDirSource.ARG -> note(Messages.ScaffoldPlan.moduleModuleDir(fileUri(module.dir), module.gradlePath))
        ModuleDirSource.CHECKLIST -> note(Messages.ScaffoldPlan.moduleMetaModuledirRecorded(fileUri(module.dir), module.gradlePath))
        ModuleDirSource.DEFAULT -> note(Messages.ScaffoldPlan.moduleDefault(fileUri(module.dir), module.gradlePath))
    }
    note(Messages.ScaffoldPlan.sources(fileUri(s.srcDir)))
    note(Messages.ScaffoldPlan.ignoreBuild(s.buildDirIgnored, "${fileUri(module.dir)}/.gitignore"))
    // A link to a root build file that is not there and will not be written points nowhere.
    if (s.rootNeedsPlugin || s.root.resolve(s.rootBuild.name).isRegularFile()) {
        note(Messages.ScaffoldPlan.addRoot(yesNo(s.rootNeedsPlugin), fileUri(s.rootBuild.name)))
    } else {
        note(Messages.ScaffoldPlan.addRootNoRootBuildFile)
    }
    if (s.placement == KotlinPlacement.MODULE) {
        note(Messages.ScaffoldPlan.subprojectDeclaresKotlinPlugin(module.gradlePath, s.kotlinPlugin))
    }
    note(Messages.ScaffoldPlan.addInclude(yesNo(s.settingsNeedsInclude), fileUri(s.settings.name)))
    note(Messages.ScaffoldPlan.addPluginmanagement(yesNo(s.settingsNeedsPluginRepos), s.missingReposText.takeIf { s.settingsNeedsPluginRepos }))
    if (s.mavenLocal) note(Messages.ScaffoldPlan.developers)

    s.deps.plan.keptVersion?.let { warn(Messages.Scaffold.catalogKeepsKatachiVersion(fileUri(CATALOG_FILE), it.alias, it.existing, s.katachi.version)) }
    val oldTests = otherGeneratedTests(s.root, module.dir, s.srcDir)
    if (oldTests.isNotEmpty()) warn(Messages.Scaffold.otherPackageTestsRemain(oldTests.joinToString("\n    ") { fileUri(it) }))
}

private fun ScriptContext.printDependencyPlan(deps: DependencyChoice) {
    if (deps.catalog) {
        note(Messages.ScaffoldPlan.dependenciesCatalogAppended(deps.style.source, fileUri(CATALOG_FILE)))
        if (deps.plan.added) {
            deps.plan.additions().forEach { out("                $it") }
        } else {
            note(Messages.ScaffoldPlan.nothingAppendEveryEntry)
        }
    } else {
        note(Messages.ScaffoldPlan.dependenciesLiteral(deps.style.source))
        deps.note?.let { note("              ${pick(it)}") }
    }
}
