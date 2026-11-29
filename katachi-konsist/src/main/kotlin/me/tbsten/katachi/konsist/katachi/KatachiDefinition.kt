package me.tbsten.katachi.konsist.katachi

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.konsist.katachi.internal.KatachiDefinitionConfigImpl
import me.tbsten.katachi.konsist.katachi.internal.KatachiDefinitionRoleConfigImpl
import me.tbsten.katachi.konsist.katachi.internal.architectureDefinitionEntry
import me.tbsten.katachi.konsist.katachi.internal.architectureTest
import me.tbsten.katachi.konsist.katachi.internal.checkDirectory
import me.tbsten.katachi.konsist.katachi.internal.checkFileName
import me.tbsten.katachi.konsist.katachi.internal.checkPackage
import me.tbsten.katachi.konsist.katachi.internal.groupDefinition
import me.tbsten.katachi.konsist.katachi.internal.roleDefinition

/**
 * Declares the group that keeps the architecture test module itself in the recommended shape.
 *
 * The group, `KatachiDefinition` unless [name] says otherwise, holds four roles: the entry file
 * with `val projectArchitecture`, the `<Name>Group.kt` files, the `<Name>Role.kt` files and the
 * test that asserts the definition.
 * What each file may hold is written with `ktFileContent { }`, so a role declared in the
 * entry, or a group function in a role file, is reported like any other violation.
 *
 * Every value has the recommended one as its default, and each role takes a lambda to change
 * it: its name, its file name, its `diffWeight`, whether it is declared at all, and the lines its
 * `ktFileContent { }` allows. See [KatachiDefinitionRoleConfig].
 *
 * ## Example 1: the recommended shape
 * ```kt
 * @file:OptIn(ExperimentalKatachiApi::class)
 *
 * package com.example
 *
 * import me.tbsten.katachi.dsl.Architecture
 * import me.tbsten.katachi.dsl.architecture
 * import me.tbsten.katachi.konsist.katachi.katachiDefinition
 *
 * val projectArchitecture: Architecture = architecture {
 *   katachiDefinition(rootPackage = "com.example")
 *   apiGroup()
 *   domainGroup()
 * }
 * ```
 *
 * ## Example 2: allow another import in group files, and cover a support file
 * ```kt
 * katachiDefinition(
 *   rootPackage = "com.example",
 *   group = { content { `import`("com.example.shared.**") } },
 * ) {
 *   "DefinitionSupport".role {
 *     layout { "architecture-test" / testSourceSet / kotlin / "com/example" / "Support".ktFile() }
 *   }
 * }
 * ```
 *
 * @param rootPackage the package of the architecture test module's source files, such as `com.example`.
 * @param moduleDir the directory of that module, relative to the project root.
 * @param name the name of the group that holds the four roles. Their qualified names start with it.
 * @param entry the role of the file that holds `val projectArchitecture`.
 * @param group the role of the `<Name>Group.kt` files.
 * @param role the role of the `<Name>Role.kt` files.
 * @param architectureTest the role of the test that asserts the definition.
 * @param additional written inside the group, after the four roles: roles of
 *   your own for the other files of the module, such as shared support. [KatachiDefinitionConfig] is
 *   a context parameter of it.
 * @throws KatachiInvalidDefinitionArgumentException when [rootPackage], [moduleDir] or a
 *   `fileName` is not the shape its place in the layout needs. Every such argument is listed in
 *   one exception, not only the first.
 * @throws me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException when a name in [additional]
 *   is one of the four roles' names.
 * @see KatachiDefinitionRoleConfig
 * @see KatachiDefinitionRoles to declare one of the four roles on its own, inside a group of your own.
 */
@ExperimentalKatachiApi
public fun DeclarationContainerScope.katachiDefinition(
    rootPackage: String,
    moduleDir: String = "architecture-test",
    name: String = "KatachiDefinition",
    entry: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    group: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    role: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    architectureTest: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    additional: context(KatachiDefinitionConfig) GroupScope.() -> Unit = {},
) {
    val declaredAt = DeclarationSite.capture()
    val roles = listOf(
        "entry" to KatachiDefinitionRoleConfigImpl("ArchitectureDefinitionEntry", "ProjectArchitecture", DEFINITION_DIFF_WEIGHT).apply(entry),
        "group" to KatachiDefinitionRoleConfigImpl("GroupDefinition", "*Group", DEFINITION_DIFF_WEIGHT).apply(group),
        "role" to KatachiDefinitionRoleConfigImpl("RoleDefinition", "*Role", DEFINITION_DIFF_WEIGHT).apply(role),
        "architectureTest" to KatachiDefinitionRoleConfigImpl("ArchitectureTest", "*Test", diffWeight = null).apply(architectureTest),
    )
    val directory = moduleDir.removeSuffix("/")
    // Every argument is checked before the first problem is thrown, so one run reports them all.
    val problems = buildList {
        checkPackage("rootPackage", rootPackage)
        checkDirectory("moduleDir", directory)
        for ((argument, config) in roles) checkFileName("$argument.fileName", config.fileName)
    }
    if (problems.isNotEmpty()) throw KatachiInvalidDefinitionArgumentException(problems, declaredAt)
    val config = KatachiDefinitionConfigImpl(
        rootPackage = rootPackage,
        moduleDir = directory,
        name = name,
        entry = roles[0].second,
        group = roles[1].second,
        role = roles[2].second,
        architectureTest = roles[3].second,
    )
    name.group {
        title = "Architecture definition"
        summary = "How the files that declare the architecture are laid out"
        architectureDefinitionEntry(config.rootPackage, config.moduleDir, config.entry)
        groupDefinition(config.rootPackage, config.moduleDir, config.group)
        roleDefinition(config.rootPackage, config.moduleDir, config.role)
        architectureTest(config.rootPackage, config.moduleDir, config.architectureTest)
        context(config) { additional() }
    }
}

/** A change to the definition changes what every check and page says, so katachiDiff puts the definition files at the top. */
internal const val DEFINITION_DIFF_WEIGHT: Double = 10.0
