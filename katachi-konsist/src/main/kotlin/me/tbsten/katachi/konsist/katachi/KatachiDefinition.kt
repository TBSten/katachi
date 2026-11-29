package me.tbsten.katachi.konsist.katachi

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.GroupScope
import me.tbsten.katachi.konsist.katachi.internal.KatachiDefinitionConfigImpl
import me.tbsten.katachi.konsist.katachi.internal.KatachiDefinitionRoleConfigImpl
import me.tbsten.katachi.konsist.katachi.internal.architectureDefinitionEntry
import me.tbsten.katachi.konsist.katachi.internal.architectureTest
import me.tbsten.katachi.konsist.katachi.internal.groupDefinition
import me.tbsten.katachi.konsist.katachi.internal.roleDefinition

/**
 * Declares the group that keeps the architecture test module itself in the recommended shape.
 *
 * `KatachiDefinition` holds four roles: the entry file with `val projectArchitecture`, the
 * `<Name>Group.kt` files, the `<Name>Role.kt` files and the test that asserts the definition.
 * What each file may hold is written with `ktFileContent { }`, so a role declared in the
 * entry, or a group function in a role file, is reported like any other violation.
 *
 * Every value has the recommended one as its default, and each role takes a lambda to change
 * it: its name, its file name, whether it is declared at all, and the lines its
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
 * @param entry the role of the file that holds `val projectArchitecture`.
 * @param group the role of the `<Name>Group.kt` files.
 * @param role the role of the `<Name>Role.kt` files.
 * @param architectureTest the role of the test that asserts the definition.
 * @param additional written inside the `KatachiDefinition` group, after the four roles: roles of
 *   your own for the other files of the module, such as shared support. [KatachiDefinitionConfig] is
 *   a context parameter of it.
 * @throws KatachiInvalidDefinitionArgumentException when [rootPackage], [moduleDir] or a
 *   `fileName` is not the shape its place in the layout needs. Every such argument is listed in
 *   one exception, not only the first.
 * @throws me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException when a name in [additional]
 *   is one of the four roles' names.
 * @see KatachiDefinitionRoleConfig
 */
@ExperimentalKatachiApi
public fun DeclarationContainerScope.katachiDefinition(
    rootPackage: String,
    moduleDir: String = "architecture-test",
    entry: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    group: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    role: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    architectureTest: KatachiDefinitionRoleConfig.Scope.() -> Unit = {},
    additional: context(KatachiDefinitionConfig) GroupScope.() -> Unit = {},
) {
    val declaredAt = DeclarationSite.capture()
    val roles = listOf(
        "entry" to KatachiDefinitionRoleConfigImpl("ArchitectureDefinitionEntry", "ProjectArchitecture").apply(entry),
        "group" to KatachiDefinitionRoleConfigImpl("GroupDefinition", "*Group").apply(group),
        "role" to KatachiDefinitionRoleConfigImpl("RoleDefinition", "*Role").apply(role),
        "architectureTest" to KatachiDefinitionRoleConfigImpl("ArchitectureTest", "*Test").apply(architectureTest),
    )
    val directory = moduleDir.removeSuffix("/")
    // Every argument is checked before the first problem is thrown, so one run reports them all.
    val problems = buildList {
        check("rootPackage", rootPackage, PACKAGE, "a package name such as com.example")
        check("moduleDir", directory, DIRECTORY, "a relative directory such as architecture-test")
        for ((argument, config) in roles) {
            check("$argument.fileName", config.fileName, FILE_NAME, "a file name without .kt, such as *Group")
        }
    }
    if (problems.isNotEmpty()) throw KatachiInvalidDefinitionArgumentException(problems, declaredAt)
    val config = KatachiDefinitionConfigImpl(
        rootPackage = rootPackage,
        moduleDir = directory,
        entry = roles[0].second,
        group = roles[1].second,
        role = roles[2].second,
        architectureTest = roles[3].second,
    )
    "KatachiDefinition".group {
        title = "Architecture definition"
        summary = "How the files that declare the architecture are laid out"
        architectureDefinitionEntry(config)
        groupDefinition(config)
        roleDefinition(config)
        architectureTest(config)
        context(config) { additional() }
    }
}

private val PACKAGE = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")
private val DIRECTORY = Regex("[^/\\\\*\\s][^\\\\*\\s]*")
private val FILE_NAME = Regex("[A-Za-z0-9_*]+")

private fun MutableList<KatachiInvalidDefinitionArgumentException.Problem>.check(
    argument: String,
    value: String,
    shape: Regex,
    expected: String,
) {
    if (!shape.matches(value) || ".." in value) add(KatachiInvalidDefinitionArgumentException.Problem(argument, value, expected))
}
