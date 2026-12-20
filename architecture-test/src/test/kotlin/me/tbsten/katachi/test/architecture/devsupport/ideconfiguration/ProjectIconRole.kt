package me.tbsten.katachi.test.architecture.devsupport.ideconfiguration

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.projectIcon() = "ProjectIcon".role {
    title = "IDE のプロジェクトアイコン"
    summary = "IntelliJ IDEA・Android Studio に表示するアイコン"
    example(".idea/icon.svg", "IDE のプロジェクト一覧でロゴを表示する")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        ".idea" / "icon*.svg".file()
    }
}
