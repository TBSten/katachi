package me.tbsten.katachi.test.architecture.library.core.api

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.KATACHI_MAIN_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.exceptions() = "Exceptions".role {
    title = "例外の基底"
    summary = "定義の誤りなどを表す、katachi の例外の基底クラス"
    description = """
        katachi が投げる例外の基底クラスを置く場所です。定義そのものが間違っているときの誤りを、1 つの型でまとめて catch できるようにします。
        `Katachi*Exception` という名前の abstract class で、メッセージと原因を受け取る形にそろえます。
    """.trimIndent()

    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CoreDsl, ScopeOfImpactComponent.CoreCheck)
    layout {
        "katachi" {
            mainSourceSet / kotlin / KATACHI_MAIN_PACKAGE / "Exceptions".ktFile()
        }
    }

    exceptionsFileContent()
}

private fun RoleScope.exceptionsFileContent() = ktFileContent {
    `package`(matchingDirectory)

    allow(abstract, `class`, "Katachi*Exception")
        .primaryConstructor(
            "message: String",
            "cause: Throwable? = null",
        ).superclass("*Exception")
}
