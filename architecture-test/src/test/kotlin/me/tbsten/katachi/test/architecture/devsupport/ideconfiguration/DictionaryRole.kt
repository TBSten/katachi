package me.tbsten.katachi.test.architecture.devsupport.ideconfiguration

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.dictionary() = "Dictionary".role {
    title = "IDE の辞書"
    summary = "IntelliJ IDEA のスペルチェックに登録した語"
    example(".idea/dictionaries/project.xml", "この辞書に無い語を IDE が警告しないようにする")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        ".idea" / "dictionaries" / "project.xml".file()
    }
}
