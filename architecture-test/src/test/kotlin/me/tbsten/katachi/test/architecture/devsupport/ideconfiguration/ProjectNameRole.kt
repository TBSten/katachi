package me.tbsten.katachi.test.architecture.devsupport.ideconfiguration

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.projectName() = "ProjectName".role {
    title = "IDE のプロジェクト名"
    summary = "IDE に表示するプロジェクト名"
    example(".idea/.name", "IDE 上の名前をフォルダ名でなく katachi にする")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        ".idea" / ".name".file()
    }
}
