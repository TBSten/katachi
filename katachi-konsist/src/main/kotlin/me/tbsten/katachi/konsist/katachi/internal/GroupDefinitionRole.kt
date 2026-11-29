package me.tbsten.katachi.konsist.katachi.internal

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionRoleConfig

internal fun DeclarationContainerScope.groupDefinition(
    rootPackage: String,
    moduleDir: String,
    group: KatachiDefinitionRoleConfig,
) {
    if (!group.enabled) return
    group.name.role {
        title = "Group definition"
        summary = "One `<Name>Group.kt` per group, in the directory named after the group, listing the roles it is made of"
        description = """
            A group is an extension function on `DeclarationContainerScope` that calls the role
            functions, so a role moves into another group by moving its file. The function is named
            after the file (`DomainGroup.kt` declares `domainGroup()`) and is the only function in it.
            A property such as a document section the group fills in may sit beside it.
        """.trimIndent()
        // A change to the definition changes what every check and page says, so katachiDiff puts it at the top of the heat.
        diffWeight = 10.0
        layout {
            val source = moduleDir / testSourceSet / kotlin / rootPackage.replace('.', '/')
            // Any depth: `ui/UiGroup.kt`, and `app/api/ApiGroup.kt` for a group inside a group.
            source / "**" / group.fileName.ktFile()
            // The skeleton goes to the top level of `dir`: the group's directory, which is its name in lower case.
            if ('*' in group.fileName) {
                source / capture("dir") / group.fileName.replace("*", capture("name")).ktFile().template {
                    val name = captureValue("name")
                    val dir = captureValue("dir")
                    val function = name.lowerFirst()
                    """
                        package ${rootPackage}.$dir

                        import me.tbsten.katachi.dsl.DeclarationContainerScope

                        // TODO: call ${function}Group() from the entry file.
                        /** TODO: say what the roles of the $name group have in common. */
                        fun DeclarationContainerScope.${function}Group() = "$name".group {
                          title = "$name"
                          summary = "TODO: what the roles of this group have in common"
                        }
                    """.trimIndent() + "\n"
                }
            }
        }
        if (group.recommendedContent || group.content != null) {
            ktFileContent {
                if (group.recommendedContent) {
                    fileAnnotation("OptIn")
                    fileAnnotation("Suppress")
                    `package`(matchingDirectory)
                    `import`("**")
                    required(`fun`, "DeclarationContainerScope", fileName.lowerFirst())()
                    // A document section a group fills in (`val TestPolicy = documentSection(...)`) is a property of
                    // the group file; anything else public, such as a second group, is reported.
                    allow(`val` or `var`, "*")
                    allow(private, anythingElse)
                }
                group.content?.invoke(this)
            }
        }
        group.additional(this)
    }
}
