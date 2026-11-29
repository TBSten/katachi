package me.tbsten.katachi.konsist.katachi

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.katachi.internal.KatachiDefinitionRoleConfigImpl
import me.tbsten.katachi.konsist.katachi.internal.architectureDefinitionEntry
import me.tbsten.katachi.konsist.katachi.internal.architectureTest
import me.tbsten.katachi.konsist.katachi.internal.checkDirectory
import me.tbsten.katachi.konsist.katachi.internal.checkFileName
import me.tbsten.katachi.konsist.katachi.internal.checkPackage
import me.tbsten.katachi.konsist.katachi.internal.groupDefinition
import me.tbsten.katachi.konsist.katachi.internal.roleDefinition

/**
 * The four roles of [katachiDefinition], to declare one of them on its own.
 *
 * `katachiDefinition(...)` declares the whole `KatachiDefinition` group. A project that wants only
 * one of its roles, such as the rules of `<Name>Role.kt`, declares it here instead, in whichever
 * group it likes. Each role is declared where it is called, so its qualified name is the one of
 * that group.
 *
 * The role options are arguments with the recommended values as defaults, and the trailing
 * lambda is written inside the role, after its recommended description and layout.
 *
 * ## Example 1: borrow only the rules of role files, in a group of your own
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
 *   "Meta".group {
 *     katachiDefinition.role(rootPackage = "com.example")
 *     // The rest of the module is laid out by roles of your own.
 *     "Definition".role {
 *       layout { "architecture-test" / testSourceSet / kotlin / "com/example" / "**" / "*".ktFile() }
 *     }
 *   }
 * }
 * ```
 *
 * ## Example 2: change the options of one role and add to it
 * ```kt
 * katachiDefinition.group(
 *   rootPackage = "com.example",
 *   fileName = "*Section",
 *   content = { `import`("com.example.shared.**") },
 * ) {
 *   description = "A section of the definition: one per directory."
 * }
 * ```
 *
 * @see katachiDefinition
 */
@ExperimentalKatachiApi
public class KatachiDefinitionRoles internal constructor(private val scope: DeclarationContainerScope) {
    /**
     * Declares the role of the file that holds `val projectArchitecture` -- the
     * `ArchitectureDefinitionEntry` role of [katachiDefinition].
     *
     * @param rootPackage the package of the architecture test module's source files, such as `com.example`.
     * @param moduleDir the directory of that module, relative to the project root.
     * @param name the role name.
     * @param fileName the file, without `.kt`. The property it declares is named after it.
     * @param diffWeight the role's `diffWeight`, or `null` to write none.
     * @param recommendedContent whether the recommended `ktFileContent { }` is written. [content] is added to it.
     * @param content lines added to the role's `ktFileContent { }`.
     * @param block written inside the role, after its recommended description and layout.
     * @throws KatachiInvalidDefinitionArgumentException when [rootPackage], [moduleDir] or
     *   [fileName] is not the shape its place in the layout needs. All of them are listed at once.
     */
    public fun entry(
        rootPackage: String,
        moduleDir: String = "architecture-test",
        name: String = "ArchitectureDefinitionEntry",
        fileName: String = "ProjectArchitecture",
        diffWeight: Double? = 10.0,
        recommendedContent: Boolean = true,
        content: (KtFileContentScope.() -> Unit)? = null,
        block: RoleScope.() -> Unit = {},
    ): Unit = declare(rootPackage, moduleDir, name, fileName, diffWeight, recommendedContent, content, block) { root, dir, config ->
        scope.architectureDefinitionEntry(root, dir, config)
    }

    /**
     * Declares the role of the `<Name>Group.kt` files -- the `GroupDefinition` role of [katachiDefinition].
     *
     * @param rootPackage the package of the architecture test module's source files, such as `com.example`.
     * @param moduleDir the directory of that module, relative to the project root.
     * @param name the role name.
     * @param fileName the files, without `.kt`: `*Group` covers `DomainGroup.kt`. The function a file declares is named after it.
     * @param diffWeight the role's `diffWeight`, or `null` to write none.
     * @param recommendedContent whether the recommended `ktFileContent { }` is written. [content] is added to it.
     * @param content lines added to the role's `ktFileContent { }`.
     * @param block written inside the role, after its recommended description and layout.
     * @throws KatachiInvalidDefinitionArgumentException when [rootPackage], [moduleDir] or
     *   [fileName] is not the shape its place in the layout needs. All of them are listed at once.
     */
    public fun group(
        rootPackage: String,
        moduleDir: String = "architecture-test",
        name: String = "GroupDefinition",
        fileName: String = "*Group",
        diffWeight: Double? = 10.0,
        recommendedContent: Boolean = true,
        content: (KtFileContentScope.() -> Unit)? = null,
        block: RoleScope.() -> Unit = {},
    ): Unit = declare(rootPackage, moduleDir, name, fileName, diffWeight, recommendedContent, content, block) { root, dir, config ->
        scope.groupDefinition(root, dir, config)
    }

    /**
     * Declares the role of the `<Name>Role.kt` files -- the `RoleDefinition` role of [katachiDefinition].
     *
     * @param rootPackage the package of the architecture test module's source files, such as `com.example`.
     * @param moduleDir the directory of that module, relative to the project root.
     * @param name the role name.
     * @param fileName the files, without `.kt`: `*Role` covers `UseCaseRole.kt`. The function a file declares is named after it.
     * @param diffWeight the role's `diffWeight`, or `null` to write none.
     * @param recommendedContent whether the recommended `ktFileContent { }` is written. [content] is added to it.
     * @param content lines added to the role's `ktFileContent { }`.
     * @param block written inside the role, after its recommended description and layout.
     * @throws KatachiInvalidDefinitionArgumentException when [rootPackage], [moduleDir] or
     *   [fileName] is not the shape its place in the layout needs. All of them are listed at once.
     */
    public fun role(
        rootPackage: String,
        moduleDir: String = "architecture-test",
        name: String = "RoleDefinition",
        fileName: String = "*Role",
        diffWeight: Double? = 10.0,
        recommendedContent: Boolean = true,
        content: (KtFileContentScope.() -> Unit)? = null,
        block: RoleScope.() -> Unit = {},
    ): Unit = declare(rootPackage, moduleDir, name, fileName, diffWeight, recommendedContent, content, block) { root, dir, config ->
        scope.roleDefinition(root, dir, config)
    }

    /**
     * Declares the role of the test that asserts the definition -- the `ArchitectureTest` role of [katachiDefinition].
     *
     * @param rootPackage the package of the architecture test module's source files, such as `com.example`.
     * @param moduleDir the directory of that module, relative to the project root.
     * @param name the role name.
     * @param fileName the files, without `.kt`, such as `*Test`.
     * @param diffWeight the role's `diffWeight`, or `null` to write none.
     * @param recommendedContent whether the recommended `ktFileContent { }` is written. [content] is added to it.
     * @param content lines added to the role's `ktFileContent { }`.
     * @param block written inside the role, after its recommended description and layout.
     * @throws KatachiInvalidDefinitionArgumentException when [rootPackage], [moduleDir] or
     *   [fileName] is not the shape its place in the layout needs. All of them are listed at once.
     */
    public fun architectureTest(
        rootPackage: String,
        moduleDir: String = "architecture-test",
        name: String = "ArchitectureTest",
        fileName: String = "*Test",
        diffWeight: Double? = null,
        recommendedContent: Boolean = true,
        content: (KtFileContentScope.() -> Unit)? = null,
        block: RoleScope.() -> Unit = {},
    ): Unit = declare(rootPackage, moduleDir, name, fileName, diffWeight, recommendedContent, content, block) { root, dir, config ->
        scope.architectureTest(root, dir, config)
    }

    private inline fun declare(
        rootPackage: String,
        moduleDir: String,
        name: String,
        fileName: String,
        diffWeight: Double?,
        recommendedContent: Boolean,
        noinline content: (KtFileContentScope.() -> Unit)?,
        noinline block: RoleScope.() -> Unit,
        declareRole: (rootPackage: String, moduleDir: String, config: KatachiDefinitionRoleConfig) -> Unit,
    ) {
        val declaredAt = DeclarationSite.capture()
        val directory = moduleDir.removeSuffix("/")
        val problems = buildList {
            checkPackage("rootPackage", rootPackage)
            checkDirectory("moduleDir", directory)
            checkFileName("fileName", fileName)
        }
        if (problems.isNotEmpty()) throw KatachiInvalidDefinitionArgumentException(problems, declaredAt)
        val config = KatachiDefinitionRoleConfigImpl(name, fileName, diffWeight).apply {
            this.recommendedContent = recommendedContent
            if (content != null) content(content)
            additional(block)
        }
        declareRole(rootPackage, directory, config)
    }
}

/**
 * The roles of [katachiDefinition] one by one, for a project that borrows some of them rather
 * than declaring the whole `KatachiDefinition` group. See [KatachiDefinitionRoles].
 *
 * ## Example 1: the rules of group files only
 * ```kt
 * architecture {
 *   "Meta".group {
 *     katachiDefinition.group(rootPackage = "com.example") {
 *       summary = "One group per directory"
 *     }
 *   }
 * }
 * ```
 */
@ExperimentalKatachiApi
public val DeclarationContainerScope.katachiDefinition: KatachiDefinitionRoles
    get() = KatachiDefinitionRoles(this)
