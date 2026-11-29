package me.tbsten.katachi.konsist.katachi.internal

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionRoleConfig

internal fun DeclarationContainerScope.architectureTest(
    rootPackage: String,
    moduleDir: String,
    test: KatachiDefinitionRoleConfig,
) {
    if (!test.enabled) return
    test.name.role {
        title = "Architecture test"
        summary = "The test that checks the whole project against the definition"
        description = """
            The file name is `*Test.kt`. It calls `assert(FileConstraintCheck())` on the definition: with
            a bare `assert()`, the `ktFileContent { }` constraints of the roles are reported as
            `[UncheckedFileConstraint]` instead of being evaluated.
        """.trimIndent()
        test.diffWeight?.let { diffWeight = it }
        layout {
            moduleDir / testSourceSet / kotlin / rootPackage.replace('.', '/') / test.fileName.ktFile()
        }
        if (test.recommendedContent || test.content != null) {
            ktFileContent {
                if (test.recommendedContent) {
                    fileAnnotation("OptIn")
                    fileAnnotation("Suppress")
                    `package`(matchingDirectory)
                    `import`("**")
                    allow(anythingElse)
                }
                test.content?.invoke(this)
            }
        }
        test.additional(this)
    }
}
