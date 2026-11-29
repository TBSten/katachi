package me.tbsten.katachi.konsist.katachi.internal

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionRoleConfig

internal fun DeclarationContainerScope.roleDefinition(
    rootPackage: String,
    moduleDir: String,
    role: KatachiDefinitionRoleConfig,
) {
    if (!role.enabled) return
    role.name.role {
        title = "Role definition"
        summary = "One `<Name>Role.kt` per role: the extension function that declares it, and the private parts only it uses"
        description = """
            A role is an extension function on `DeclarationContainerScope`, named after the file without
            `Role` (`DslRole.kt` declares `dsl()`). What only that role needs stays `private` in the
            same file. The function carries no modifier such as `inline`: katachi captures the
            declaration site from the stack, and an inlined frame would point at a line nobody wrote.
        """.trimIndent()
        // A change to the definition changes what every check and page says, so katachiDiff puts it at the top of the heat.
        diffWeight = 10.0
        layout {
            val source = moduleDir / testSourceSet / kotlin / rootPackage.replace('.', '/')
            // Any depth, and also beside the entry for a role no group calls.
            source / "**" / role.fileName.ktFile()
            // The skeleton goes into the directory of the group named by `--arg group=`.
            if ('*' in role.fileName) {
                source / capture("group") / role.fileName.replace("*", capture("name")).ktFile().template {
                    val name = captureValue("name")
                    val group = captureValue("group")
                    val function = name.lowerFirst()
                    """
                        package ${rootPackage}.$group

                        import me.tbsten.katachi.dsl.DeclarationContainerScope

                        // TODO: call $function() from the group this role belongs to.
                        /** TODO: say what a file of the $name role is. */
                        fun DeclarationContainerScope.$function() = "$name".role {
                          title = "$name"
                          summary = "TODO: what a file of this role is"
                          // TODO: declare where its files live.
                          layout { }
                        }
                    """.trimIndent() + "\n"
                }
            }
        }
        if (role.recommendedContent || role.content != null) {
            ktFileContent {
                if (role.recommendedContent) {
                    fileAnnotation("OptIn")
                    fileAnnotation("Suppress")
                    `package`(matchingDirectory)
                    `import`("**")
                    required(`fun`, "DeclarationContainerScope", fileName.removeSuffix("Role").lowerFirst())()
                    allow(private, anythingElse)
                }
                role.content?.invoke(this)
            }
        }
        role.additional(this)
    }
}
